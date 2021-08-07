package io.sireto.entities

import io.sireto.artano.dto.cardanocli.Token
import io.sireto.artano.mintserver.dto.cardanocli.TxOutput
import io.swagger.annotations.ApiModel
import java.math.BigDecimal
import java.util.stream.Collectors

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
@ApiModel(value = "Utxo details")
data class Utxo(
        val address: String,
        val totalBalance: BigDecimal,
        val outputs: List<TxOutput>

        ){

    fun containsToken(tokenName: String, policyId: String): Boolean{
        outputs.forEach{
            if ( it.tokens.any { policyId.run { it.policyId == this } && it.name == tokenName } ) return true
        }
        return false
    }

    fun tokenMintHash(tokenName: String, policyId: String?) : String?{
        outputs.forEach {
            if (it.tokens.any { (policyId?.run { it.policyId == this } ?: true) && it.name.equals(tokenName) })
                return it.hash
        }
        return null
    }

    fun totalTokenPresent(tokenName: String, policyId: String) : Token {
        var totalTokenAmount = BigDecimal.ZERO
        outputs.forEach {
            it.tokens.filter { it.policyId.equals(policyId, true) && it.name.equals(tokenName,true) }
                    .forEach { totalTokenAmount += it.amount }
        }
        return Token(policyId = policyId, name = tokenName, amount = totalTokenAmount)
    }

    fun txOutForTokenMint(minBalanceRequired: BigDecimal = BigDecimal.ONE): List<TxOutput>?{
        var availableBalance = BigDecimal.ZERO
        val txOuts = mutableListOf<TxOutput>()
        outputs.forEach {
            // if the current output already has sufficient balance, return itself
            if (it.balance >= minBalanceRequired) return listOf(it)
            else{
                // else, record the amount collected from this putput, and add it to the return list
                txOuts.add(it)
                availableBalance += it.balance
                // if the collected amount is now sufficient, return the list
                if (availableBalance >= minBalanceRequired) return  txOuts
            }
        }
        return null
    }

    fun txOutForAdaTransfer(minBalanceRequired: BigDecimal) :List<TxOutput>?{
        // if there is a single output with sufficient balance, return it
        outputs.forEach {
            if (it.balance >= minBalanceRequired) return listOf(it)
        }
        // if there is no any single output with sufficient balance, combine and return
        return txOutForTokenTransfer(minBalanceRequired = minBalanceRequired, tokenName = "",policyId = "", tokenAmount = BigDecimal.ZERO)
    }

    fun txOutForTokenTransfer(minBalanceRequired: BigDecimal, tokenName: String, policyId: String, tokenAmount: BigDecimal): List<TxOutput>? {
        val outputsWithToken = mutableListOf<TxOutput>()
        val outputsWithJustBalance = mutableListOf<TxOutput>()

        var totalTokenInOutputsWithTokenList = BigDecimal.ZERO
        var totalBalanceInOutputsWithTokenList = BigDecimal.ZERO

        for (it in outputs){

            // get tokens in this output
            val tokens  = it.tokens.stream().filter { it.name == tokenName && it.policyId == policyId}.collect(Collectors.toList())

            if (tokens.isNotEmpty()){
                // if there is some token in this output, add output to the #outputsWithToken, record the total token collected and total balance collected
                outputsWithToken.add(it)
                tokens.forEach { totalTokenInOutputsWithTokenList += it.amount }
                totalBalanceInOutputsWithTokenList += it.balance
                // if the token collected and balance collected are enough, return the list
                if (totalTokenInOutputsWithTokenList >= tokenAmount && totalBalanceInOutputsWithTokenList >= minBalanceRequired) return outputsWithToken
            }else if (it.balance > BigDecimal.ZERO){
                outputsWithJustBalance.add(it)
            }

        }
        // if the token amount is not sufficient, just return null
        if (totalTokenInOutputsWithTokenList < tokenAmount) return null

        // now that the token amount is sufficient but only the amount is not sufficient, we add the outpus with just balances to make it enough
        var totalBalance = totalBalanceInOutputsWithTokenList
        for (it in outputsWithJustBalance){
            totalBalance += it.balance
            outputsWithToken.add(it)
            // if the balance after adding this output with balance is sufficient, then return the updated list
            if (totalBalance >= minBalanceRequired) return outputsWithToken
        }

        // token amount is sufficient but balance is insufficient, so return null
        return null
    }

    companion object{
        fun parseCliOutput(address: String, output: String): Utxo? {
            val outputLines = output.split("\n")
            if (outputLines.size < 3 || outputLines[2].isBlank())
                return Utxo(address = address, totalBalance = BigDecimal.ZERO, outputs = listOf())

            val txOutputs = mutableListOf<TxOutput>()

            for (i in 2 until outputLines.size-1){

                val txOutputLine = outputLines[i]
                val indexOfPlusSign = txOutputLine.indexOf("+")
                val lovelaceValueString = if (indexOfPlusSign > 0) txOutputLine.substring(0, indexOfPlusSign) else txOutputLine
                val lovelaceDetail = lovelaceValueString.split(" ").filter { it.isNotBlank() }
                if (lovelaceDetail.size < 3) continue

                // extract tx hash, ix, balance and tokens for this output line
                val hash = lovelaceDetail[0]
                val ix = lovelaceDetail[1]
                val balance = lovelaceDetail[2].toBigDecimal()
                val tokens = mutableListOf<Token>()

                if (indexOfPlusSign > 0){
                    val tokensDetailLine = txOutputLine.substring(indexOfPlusSign+1)
                    tokensDetailLine.split("+").map { it.trim() }.forEach {
                        // for each token detail, extract amount, policy id and name
                        val splitTokenAmtAndDetails = it.split(" ")
                        val splitPolicyAndTokenName = splitTokenAmtAndDetails[1].split(".")
                        val whitespaceIndex = it.indexOf(" ")
                        val dotIndex = it.indexOf(".")
                        if (whitespaceIndex > 0 && dotIndex > 0){
                            val tokenValue = Token(
                                amount = splitTokenAmtAndDetails[0].trim().toBigDecimal(),
                                policyId = splitPolicyAndTokenName[0],
                                name=splitPolicyAndTokenName[1]
                            )
                            tokens.add(tokenValue)
                        }
                    }
                }
                txOutputs.add( TxOutput(hash = hash, index = ix, balance = balance, tokens = tokens) )
            }

            var totalBalance = BigDecimal.ZERO
            txOutputs.forEach { totalBalance += it.balance }

            return Utxo(address = address, outputs = txOutputs, totalBalance = totalBalance)
        }
    }
}
