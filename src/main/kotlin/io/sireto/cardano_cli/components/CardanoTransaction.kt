package io.sireto.cardano_cli.components

import io.sireto.cardano_cli.entities.Token
import io.sireto.cardano_cli.entities.TxOutput
import io.sireto.cardano_cli.entities.MultiReceiver
import io.sireto.cardano_cli.exceptions.BadParamsException
import io.sireto.cardano_cli.utils.MathUtils.truncDecimal
import java.math.BigDecimal

data class CardanoTransaction (
    var cli: String? = null,
    var era: String? = null,
    var network: String? = null,
    var mintAddress: String? = null,
    var policyScriptFiles: List<String> = listOf(),
    var policyId: String? = null,
    var tokenName: String? = null,
    var tokenAmount: BigDecimal = BigDecimal.ONE,
    var metadataFile: String? = null,
    var receiverAddress: String? = null,
    var tokenAddress: String? = null,
    var tokenInputs: List<TxOutput> = listOf(),
    var adaAddress: String? = null,
    var adaInputs: List<TxOutput> = listOf(),
    var lovelace: BigDecimal = BigDecimal.ZERO,
    var fee: BigDecimal = BigDecimal.ZERO,
    var protocolJsonPath: String? = null,
    var signingKeyFiles: List<String> = listOf()
){

    fun copy() = CardanoTransaction(cli, era, network)

    fun mintAddress(address: String) = apply { mintAddress = address }
    fun policyScriptFile(scriptFiles: List<String>) = apply { this.policyScriptFiles = scriptFiles }
    fun policyId(policyId: String) = apply { this.policyId = policyId }
    fun tokenName(name: String) = apply { this.tokenName = name }
    fun tokenAmount(amount: BigDecimal) = apply { this.tokenAmount = amount }
    fun metadataFile(metaFile: String) = apply { this.metadataFile = metaFile }
    fun receiverAddress(address: String?) = apply { this.receiverAddress = address }
    fun tokenAddress(address: String) = apply { this.tokenAddress = address }
    fun tokenInputs(utxos: List<TxOutput>) = apply { this.tokenInputs = utxos }
    fun adaAddress(address: String?) = apply { this.adaAddress = address }
    fun adaInputs(utxos: List<TxOutput>) = apply { this.adaInputs = utxos }
    fun lovelace(lovelace: BigDecimal) = apply { this.lovelace = lovelace }
    fun fee(fee: BigDecimal) = apply { this.fee = fee }
    fun protocolJsonPath(file: String) = apply { this.protocolJsonPath = file }
    fun signingKeyFiles(files:  List<String>) = apply { this.signingKeyFiles = files }

    fun getMinFee(txnFilePath: String, txOutCount: Int) : String{
        val inputs = adaInputs.size + tokenInputs.size
        val witness = signingKeyFiles.size
        return "$cli transaction calculate-min-fee " +
                "--tx-body-file $txnFilePath " +
                "--tx-in-count $inputs " +
                "--tx-out-count $txOutCount " +
                "--witness-count $witness " +
                "$network " +
                "--protocol-params-file $protocolJsonPath"
    }

    fun getAdaTransfer(txnFilePath: String, includeFee: Boolean = false):  String{
        // existing tokens
        val existingTokens = getTokenStrToAppendForTxn(adaInputs)
        // build command string
        val commandBuilder = StringBuilder("$cli transaction build-raw $era --fee $fee ")
        // total input in ada address
        var totalInputBalance = BigDecimal.ZERO
        for (input in adaInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalInputBalance += input.balance
        }
        // lovelace to transfer
        val lovelaceToTransfer = if(includeFee) lovelace - fee else lovelace
        val remainingReturn = if(includeFee) totalInputBalance - lovelace else totalInputBalance - lovelace - fee
        // tx out lovelace to transfer to receiver address
        commandBuilder.append("--tx-out $receiverAddress+$lovelaceToTransfer ")
        // tx out remaining lovelace plus token to ada address
        if(remainingReturn > BigDecimal.ZERO){
            commandBuilder.append("--tx-out $adaAddress+${remainingReturn}$existingTokens ")
        }
        // write txn to a separate file
        commandBuilder.append("--out-file $txnFilePath")
        return commandBuilder.toString()
    }

    fun getTokenMint(txnFilePath: String, includePolicy: Boolean): String{
        validateMintToken()
        // new token
        val newToken = "$tokenAmount ${policyId}.${tokenName}"
        // existing tokens
        val existingTokens = getTokenStrToAppendForTxn(tokenInputs).replace("\"", "")
        // output tokens including new and old tokens
        val outputTokens = StringBuilder("\"$newToken")
        if(existingTokens.isNotBlank()) outputTokens.append("$existingTokens\"")
        else outputTokens.append("\"")
        // build transaction str
        val commandBuilder = StringBuilder("$cli transaction build-raw $era --fee $fee ")
        // total txIn and lovelace at token address
        var inputBalance = BigDecimal.ZERO
        this.tokenInputs.forEach {
            commandBuilder.append("--tx-in ${it.hash}#${it.index} ")
            inputBalance += it.balance
        }
        // txout mint address with lovelace minus fee along with existing tokens plus new token
        commandBuilder.append("--tx-out ${mintAddress}+${inputBalance - fee}+$outputTokens ")
        // mint new token
        commandBuilder.append("--mint=\"$newToken\" ")
        // provide minting script
        if(includePolicy){
            policyScriptFiles.stream().map { commandBuilder.append("--minting-script-file $it ") }
        }
        // add meta file
        metadataFile?.run { commandBuilder.append("--metadata-json-file $this ") }
        // write txn in a separate file
        commandBuilder.append("--out-file $txnFilePath")
        return commandBuilder.toString()
    }

    fun getTokenTransfer(txnFilePath: String, transferWholeLovelaceWithFee: Boolean = false): String{
        validateTransferToken()
        // true additional lovelace is deducted from
        // separate address
        val hasSeparateAdaAddress = adaInputs.isNotEmpty() && !adaAddress.isNullOrBlank()
        // new token
        val token = Token(policyId = policyId!!, name = tokenName!!, amount = tokenAmount)
        // remaining token
        val tokenStr = getTokenStrToAppendForTxn(tokenInputs, token)
        // remaining ada
        val adaStr = getTokenStrToAppendForTxn(adaInputs)
        // build transaction string
        val commandBuilder = StringBuilder("$cli transaction build-raw $era --fee $fee ")
        // initial lovelace
        var totalBalanceOfTokenTxns = BigDecimal.ZERO
        var totalBalalnceOfAdaTxns = BigDecimal.ZERO
        //  tx in from token inputs
        for (input in tokenInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfTokenTxns += input.balance
        }
        // if separate address and inputs
        // are provided to transfer lovelace from there
        // along with token
        if(hasSeparateAdaAddress){
            for (input in adaInputs) {
                commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
                totalBalalnceOfAdaTxns += input.balance
            }
        }
        // calc lovelace to transfer
        val lovelaceToTransfer = if(transferWholeLovelaceWithFee) lovelace - fee else lovelace
        // tx out token plus lovelace to receiver
        commandBuilder.append("--tx-out $receiverAddress+${lovelaceToTransfer}+\"${tokenAmount} ${this.policyId}.${this.tokenName}\" ")
        // return all input balance to token minted address
        // if separate  ada address is provided
        // else deduct lovelace plus fee
        val remainingLovelaceInTokenAddress = if(hasSeparateAdaAddress) totalBalanceOfTokenTxns
            else totalBalanceOfTokenTxns - lovelace - fee
        // deduct lovelace plus fee
        val remainingLovelaceInAdaAddress = if(transferWholeLovelaceWithFee) totalBalalnceOfAdaTxns - lovelace
            else totalBalalnceOfAdaTxns - lovelace - fee
        // return ada and tokens remaining to token minted address
        if (remainingLovelaceInTokenAddress > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $tokenAddress+${remainingLovelaceInTokenAddress}$tokenStr ")
        // return ada remaining to ada address
        if (hasSeparateAdaAddress && remainingLovelaceInAdaAddress > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $adaAddress+${remainingLovelaceInAdaAddress}$adaStr ")
        // write transaction to a separate file
        commandBuilder.append("--out-file $txnFilePath")
        return commandBuilder.toString()
    }

    fun getMultiAdaTransfer(txnFilePath: String, deductFeeAddress: String?, receivers: List<MultiReceiver>): String{
        if(deductFeeAddress.isNullOrBlank()) throw BadParamsException("Address from which fee is to be deducted is missing.")
        val existingTokens = getTokenStrToAppendForTxn(adaInputs)
        val commandBuilder = StringBuilder("$cli transaction build-raw $era --fee $fee ")
        var totalInputBalance = BigDecimal.ZERO
        for (input in adaInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalInputBalance += input.balance
        }
        var remainingLovelace = totalInputBalance
        // to address received amount deducted by fee
        receivers.forEachIndexed { index, multiReceiver -> run {
            // deduct fee from the arta platform txOut only
            if(deductFeeAddress == multiReceiver.address){
                commandBuilder.append("--tx-out ${multiReceiver.address}+${(multiReceiver.ada - fee).truncDecimal()} ")
            }else{
                commandBuilder.append("--tx-out ${multiReceiver.address}+${multiReceiver.ada} ")
            }
            remainingLovelace  -= multiReceiver.ada
        }}
        if (remainingLovelace > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $adaAddress+$remainingLovelace$existingTokens ")
        commandBuilder.append("--out-file $txnFilePath")
        return commandBuilder.toString()
    }

    /*********************** validations ***************************/
    private fun validateMintToken(){
        if(tokenName.isNullOrBlank())
            throw BadParamsException("Token name is missing for minting NFT.")
        if(mintAddress.isNullOrBlank())
            throw BadParamsException("Minting address is missing.")
        if(metadataFile.isNullOrBlank())
            throw BadParamsException("Meta data file path is missing.")
    }

    private fun validateTransferToken(){
        if(tokenName.isNullOrBlank())
            throw BadParamsException("Token name is missing for minting NFT.")
        if(tokenAmount == BigDecimal.ZERO)
            throw BadParamsException("Amount for token $tokenName must be at least 1.")
        if(tokenAddress.equals(receiverAddress, true))
            throw BadParamsException("Token $tokenName can not be transferred to the token address itself.")
        if(receiverAddress.isNullOrBlank())
            throw BadParamsException("Receiver for token $tokenName is missing.")
    }

    /*********************** INTERNAL HELPERS ***************************/

    /**
     * Create part of command string to be used during NFT mint or NFT transfer commands.
     * @param outputs: UTXO inputs that are to beused
     * @param deducatable optional token that needs to be deducted in the transaction
     */
    private fun getTokenStrToAppendForTxn(outputs: List<TxOutput>, deducatable: Token? = null): String {
        val nftStrBuilder = java.lang.StringBuilder("+\"")
        var appendPlusSign = false
        var nftCount = 0
        var remainingDeducatable = deducatable?.amount ?: BigDecimal.ZERO
        for (output in outputs) {
            for (token in output.tokens) {
                var tokenAmntToAppend = token.amount
                if (deducatable != null) {
                    if (remainingDeducatable > BigDecimal.ZERO && token.name == deducatable.name && token.policyId == deducatable.policyId) {
                        if (remainingDeducatable >= token.amount) {
                            remainingDeducatable -= token.amount
                            tokenAmntToAppend = BigDecimal.ZERO
                        } else {
                            tokenAmntToAppend = token.amount - remainingDeducatable
                            remainingDeducatable = BigDecimal.ZERO
                        }
                    }
                }
                if (tokenAmntToAppend > BigDecimal.ZERO) {
                    nftStrBuilder.append("${if (appendPlusSign) " + " else ""}$tokenAmntToAppend ${token.policyId}.${token.name}")
                    appendPlusSign = true
                    nftCount++
                }
            }
        }
        return if (nftCount > 0) nftStrBuilder.append("\"").toString() else ""
    }
}