package io.sireto.cardano_cli.service

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.sireto.cardano_cli.components.CardanoProperties
import io.sireto.cardano_cli.components.CardanoTransaction
import io.sireto.cardano_cli.exceptions.CardanoBadUtxoException
import io.sireto.cardano_cli.exceptions.CardanoCliException
import io.sireto.cardano_cli.utils.CliExecutor
import io.sireto.cardano_cli.utils.StringUtils
import io.sireto.cardano_cli.entities.*
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.File
import java.math.BigDecimal
import java.util.stream.Collectors
import javax.annotation.PostConstruct

private val txIdRegex = Regex("[0-9a-z]{64}")


interface CardanoCliService {
    fun getVersion(): String?
    fun getNodeTip(): NodeTip?
    fun getUtxo(address: String): Utxo
    fun generateKeyPairs(signingKeyFilePath: String, verifyingKeyFilePath: String): Boolean
    fun generateKeyPairsIfMissing(signingKeyFilePath: String, verifyingKeyFilePath: String): Boolean
    fun generateAddress(verifyingKeyFilePath: String, outputFilePath: String? = null): String
    fun generateKeyHash(keyFilePath: String): String
    fun extractNetworkProtocolParams(path: String): Boolean
    fun generatePolicyId(policyScriptPath: String): String?
    fun calculateMinTransferableLovelace(tempFolder: String): BigDecimal
    fun calculateMinFee(txnFilePath: String, txInCount: Int, txOutCount: Int, witnessCount: Int, protocolFilePath: String): BigDecimal
    fun txn(txn: CardanoTransaction): CardanoCliService
    fun getTxHash(file: String): String
    fun getTxnFee(): BigDecimal
    fun hasHigherVersionNo(): Boolean
    fun runMinFeeCli(opFilePath: String, txOutCount: Int): CardanoCliService
    fun buildTokenMintTxn(opFilePath: String, includePolicy: Boolean = true): CardanoCliService
    fun buildTokenTransferTxn(opFilePath: String, transferWholeLovelaceWithFee: Boolean = false): CardanoCliService
    fun buildAdaTransferTxn(opFilePath: String, includeFee: Boolean, receivers: List<MultiReceiver>?, deductFeeAddress: String?): CardanoCliService
    fun signTxn(unsignedTxnFile: String, outputFile: String): CardanoCliService
    fun submitTxn(txnFile: String)
    fun updateTxn(updateTxn: UpdateTxn): CardanoCliService
}

@Service
class CardanoCliServiceImpl(
    properties: CardanoProperties,
    val cliExecutor: CliExecutor
) : CardanoCliService {

    lateinit var wd: File
    private val logger = LoggerFactory.getLogger(CardanoCliServiceImpl::class.java)
    private var minLovelaceRequiredToTransfer: BigDecimal? = null
    private var minUtxoValue: BigDecimal = BigDecimal(1000000)
    private val ObjectMapper = jacksonObjectMapper()

    final var cardanoProperties: CardanoProperties = properties;
    private lateinit var cardanoTransaction: CardanoTransaction

    @PostConstruct
    fun postConstruct() {
        wd = File(cardanoProperties.workingDir)
        wd.mkdirs()
        logger.info("Cardano CLI version: ${getVersion()}")
    }

    /**
     * @param txn cardano transaction object
     * added to build
     */
    override fun txn(txn: CardanoTransaction) = apply { this.cardanoTransaction = txn }

    /**
     * @param updateTxn parameters to update
     * in cardano transaction
     */
    override fun updateTxn(updateTxn: UpdateTxn) = apply {
        updateTxn.adaInputs?.run { cardanoTransaction.adaInputs(this) }
        updateTxn.tokenInputs?.run { cardanoTransaction.tokenInputs(this) }
    }

    /*
    * get cli version
    * */
    override fun getVersion(): String? {
        val command = "${cardanoProperties.cardanoNode} --version"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (response.success) {
            return response.output?.split(" ")?.stream()?.filter { it.isNotBlank() }?.collect(Collectors.toList())?.get(1)
        }
        return null
    }

    /**
     * Get current node tip of the cardano node being used.
     * @return current node tip
     */
    override fun getNodeTip(): NodeTip? {
        val command = "${cardanoProperties.cardanoNode} query tip ${cardanoProperties.network}"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        return if (response.success) ObjectMapper.readValue(response.output, NodeTip::class.java) else null
    }

    override fun getUtxo(address: String): Utxo {
        var command = "${cardanoProperties.cardanoNode} query utxo --address $address ${cardanoProperties.network}"
        if (!hasHigherVersionNo())
            command += " ${cardanoProperties.era}"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (response.success) {
            return Utxo.parseCliOutput(address, response.output!!) ?: throw Exception()
        } else throw CardanoCliException(response.error)
    }

    override fun generateKeyPairs(signingKeyFilePath: String, verifyingKeyFilePath: String): Boolean {
        // create command and execute
        val command = "${cardanoProperties.cardanoNode} address key-gen --verification-key-file $verifyingKeyFilePath --signing-key-file $signingKeyFilePath"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (!response.success) return false
        return (
                response.output?.isBlank() ?: false &&
                        File(signingKeyFilePath).exists() &&
                        File(verifyingKeyFilePath).exists()
                )
    }

    override fun generateKeyPairsIfMissing(signingKeyFilePath: String, verifyingKeyFilePath: String): Boolean {
        var skeyFile = File(signingKeyFilePath)
        var vkeyFile = File(verifyingKeyFilePath)
        if (skeyFile.exists() && vkeyFile.exists()) {
            return true
        }
        if (!skeyFile.exists() && !vkeyFile.exists()) {
            if (!vkeyFile.isAbsolute()) {
                vkeyFile = File(wd, vkeyFile.path)
            }
            if (!skeyFile.isAbsolute()) {
                skeyFile = File(wd, skeyFile.path)
            }

            skeyFile.parentFile.mkdirs()
            vkeyFile.parentFile.mkdirs()
            return generateKeyPairs(signingKeyFilePath, verifyingKeyFilePath)

        }
        logger.error("KeyGeneration:  keyfile ${vkeyFile.path} ${if (vkeyFile.exists()) " exists" else " doesn't exist"} and ${skeyFile.path} ${if (vkeyFile.exists()) " exists" else " doesn't exist"}")
        return false;
    }


    override fun generateAddress(verifyingKeyFilePath: String, outputFilePath: String?): String {
        val command = "${cardanoProperties.cardanoNode} address build --payment-verification-key-file $verifyingKeyFilePath " +
                if (outputFilePath.isNullOrBlank()) "" else {
                    "--out-file $outputFilePath "
                } +
                cardanoProperties.network
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (response.success) {
            outputFilePath?.run {
                val addressFile = File(outputFilePath)
                if (!addressFile.exists()) throw CardanoCliException("Failed to generate address and create output file $outputFilePath")
                return addressFile.readText()
            }
            return response.output?.trim() ?: ""
        } else throw CardanoCliException(response.error)
    }

    override fun generateKeyHash(keyFilePath: String): String {
        val command = "${cardanoProperties.cardanoNode} address key-hash --payment-verification-key-file $keyFilePath"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (response.success && response.output?.isNotBlank() == true) return response.output.trim()
        else throw CardanoCliException(response.error)
    }

    override fun extractNetworkProtocolParams(path: String): Boolean {
        var command = "${cardanoProperties.cardanoNode} query protocol-parameters ${cardanoProperties.network} --out-file $path"
        if (!hasHigherVersionNo())
            command += " ${cardanoProperties.era}"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        return response.success
    }

    override fun generatePolicyId(policyScriptPath: String): String? {
        val command = "${cardanoProperties.cardanoNode} transaction policyid --script-file $policyScriptPath"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        return if (response.success) response.output?.trim() else throw CardanoCliException(response.error)
    }

    override fun runMinFeeCli(opFilePath: String,  txOutCount: Int) =  apply {
        val command = cardanoTransaction.getMinFee(opFilePath, txOutCount)
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        if (response.success && response.output?.isNotBlank() == true) {
            val fee = response.output.split(" ")[0].toBigDecimal()
            cardanoTransaction.fee(fee)
        } else throw CardanoCliException("Failed to calculate the minimum transaction fee required. ${response.error}") }

    override fun buildTokenMintTxn(opFilePath: String, includePolicy: Boolean) = apply {
        val command = cardanoTransaction.getTokenMint(opFilePath, includePolicy)
        val response = runCliOrScriptExecution(command, opFilePath)
            ?: throw CardanoCliException("Failed to create transaction file $opFilePath")
//        return response.success && response.output?.isBlank() == true
    }
    override fun buildTokenTransferTxn(opFilePath: String, tranferWholeLovelaceWithFee: Boolean) = apply {
        val command =  cardanoTransaction.getTokenTransfer(opFilePath, tranferWholeLovelaceWithFee)
        val response = runCliOrScriptExecution(command, opFilePath)
            ?: throw CardanoCliException("Failed to create transaction file $opFilePath to transfer token.")
        //        return response.success && response.output?.isBlank() == true
    }

    override fun buildAdaTransferTxn(opFilePath: String, includeFee: Boolean, receivers: List<MultiReceiver>?, deductFeeAddress: String?) = apply {
        val command = if(receivers.isNullOrEmpty()) cardanoTransaction.getAdaTransfer(opFilePath, includeFee)
            else cardanoTransaction.getMultiAdaTransfer(opFilePath, deductFeeAddress, receivers)
        runCliOrScriptExecution(command = command, opFilePath)
            ?: throw CardanoCliException("Failed to create transaction file $opFilePath to transfer lovelace.")
    }

    override fun getTxnFee() = cardanoTransaction.fee

    override fun hasHigherVersionNo() = (getCliVersionNo() ?: 1261L) >= 1261L

    override fun getTxHash(file: String): String {
        val txHash = cliExecutor.runCliCommand(arrayOf(cardanoProperties.cardanoNode, "transaction", "txid", "--tx-body-file", file), wd)
        if (!txHash.success) {
            throw CardanoCliException("Error calculating transactionHash")
        } else {
            if (txHash.output != null && txHash.output.trim().matches(txIdRegex)) {
                return txHash.output.trim()
            }
            throw CardanoCliException("Invalid txId returned by cardanoo-cli:" + txHash.output)

        }
    }

    override fun calculateMinFee(txnFilePath: String, txInCount: Int, txOutCount: Int, witnessCount: Int, protocolFilePath: String): BigDecimal {
        val command = "${cardanoProperties.cardanoNode} transaction calculate-min-fee " +
                "--tx-body-file $txnFilePath " +
                "--tx-in-count $txInCount " +
                "--tx-out-count $txOutCount " +
                "--witness-count $witnessCount " +
                "${cardanoProperties.network} " +
                "--protocol-params-file $protocolFilePath"
        val response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars())
        return if (response.success && response.output?.isNotBlank() == true) {
            response.output.split(" ")[0].toBigDecimal()
        } else throw CardanoCliException("Failed to calculate the minimum transaction fee required. ${response.error}")
    }

    /**
     * Sign the transaction file with the given signing keys and create new output file with signed txn
     */
    override fun signTxn(unsignedTxnFile: String, outputFile: String) = apply {
        var command = "${cardanoProperties.cardanoNode} transaction sign " +
                "${cardanoTransaction.signingKeyFiles.stream().map { "--signing-key-file $it " }.toArray().joinToString(" ")} " +
                "${cardanoProperties.network} " +
                "--tx-body-file $unsignedTxnFile"
        val scriptCmd = if (cardanoTransaction.policyScriptFiles.isNotEmpty() && !hasHigherVersionNo())
            cardanoTransaction.policyScriptFiles.stream().map { "--script-file $it" }.toArray().joinToString(" ") else ""
        val outFileCmd = "--out-file $outputFile"
        command = "$command $scriptCmd $outFileCmd"
        val response = runCliOrScriptExecution(command, outputFile)
                ?: throw CardanoCliException("Failed to create signed transaction file $outputFile")
//        return response.success && response.output?.isBlank() == true
    }

    /**
     * Submit the transaction to the network
     */
    override fun submitTxn(txnFile: String) {
        val command = "${cardanoProperties.cardanoNode} transaction submit --tx-file $txnFile ${cardanoProperties.network}"
        val response = cliExecutor.runAsScript(command, wd, getDefaultEnvVars())
        if (!response.success) {
            if (response.error?.contains("BadInputsUTxO", true) == true) throw CardanoBadUtxoException()
            throw CardanoCliException(_error = "Transaction submission failed.", _desc = response.error)
        }
    }

    // *************************** Internal helper methods  *************************** //

    private fun constructNftTransferTxnFile(inputs: List<TxOutput>, from: String, to: String, token: Token, lovelaceAmnt: BigDecimal, fee: BigDecimal, opFilePath: String,
                                            bidViewInputs: List<TxOutput>, bidViewAddress: String): Boolean {
        val nftStr = getNftStrToAppendForTxn(inputs, token)
        val bidStr = getNftStrToAppendForTxn(bidViewInputs)

        val commandBuilder = StringBuilder("${cardanoProperties.cardanoNode} transaction build-raw ${cardanoProperties.era} --fee $fee ")
        var totalBalanceOfInputTxns = BigDecimal.ZERO
        var totalBalalnceOfBidInputTxns = BigDecimal.ZERO
        for (input in inputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfInputTxns += input.balance
        }
        for (input in bidViewInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalalnceOfBidInputTxns += input.balance
        }
        commandBuilder.append("--tx-out $to+${lovelaceAmnt}+\"${token.amount} ${token.policyId}.${token.name}\" ")
        val remainingLovelaceInSender = totalBalanceOfInputTxns
        val remainingLovelaceInBid = totalBalalnceOfBidInputTxns - lovelaceAmnt - fee
        if (remainingLovelaceInSender > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $from+${remainingLovelaceInSender}$nftStr ")
        if (remainingLovelaceInBid > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $bidViewAddress+${remainingLovelaceInBid}$bidStr ")
        commandBuilder.append("--out-file $opFilePath")

        val response = runCliOrScriptExecution(commandBuilder.toString(), opFilePath)
                ?: throw CardanoCliException("Failed to create transaction file $opFilePath")

        return response.success && response.output?.isBlank() == true
    }

    /**
     * Calculate minimum ada that needs to be transferred in each transaction
     */
    override fun calculateMinTransferableLovelace(tempFolder: String): BigDecimal {
        if (minLovelaceRequiredToTransfer != null) return minLovelaceRequiredToTransfer!!
        val networkProtocol = "${tempFolder}/network-protocol.json"
        extractNetworkProtocolParams(networkProtocol)
        val protocolParams = StringUtils.jsonToMap(File(networkProtocol).readText())
        val minLovelaceTransferStr = protocolParams.getOrDefault("minUTxOValue", 1000000).toString()
        val decimalIndex = minLovelaceTransferStr.indexOf(".")
        var minLovelaceTransfer = BigDecimal(if (decimalIndex > 0) minLovelaceTransferStr.substring(0, decimalIndex) else minLovelaceTransferStr)
        minLovelaceTransfer += BigDecimal(1000000)
        minLovelaceRequiredToTransfer = minLovelaceTransfer
        return minLovelaceTransfer
    }

    /**
     * Create transaction file for transfering NFT
     */

    private fun constructNftAndArtaTransferTxnFile(
        inputs: List<TxOutput>, from: String, to: String, token: Token, lovelaceAmnt: BigDecimal, fee: BigDecimal, opFilePath: String,
        artaInputs: List<TxOutput>, fromArtaAddress: String, artaToken: Token,
        bidViewInputs: List<TxOutput>, bidViewAddress: String,
    ): Boolean {
        // remaining nft str from nft inputs/minted  nft address inputs
        val nftStr = getNftStrToAppendForTxn(inputs, token)
        // remaining arta str from arta inputs
        val artaTokenStr = getNftStrToAppendForTxn(artaInputs, artaToken)
        //remaining tokens str from bid view inputs
        val bidViewStr = getNftStrToAppendForTxn(bidViewInputs)
        val commandBuilder = StringBuilder("${cardanoProperties.cardanoNode} transaction build-raw ${cardanoProperties.era} --fee $fee ")
        // init total inputs
        var totalBalanceOfInputTxns = BigDecimal.ZERO
        var totalBalanceOfArtaInputTxns = BigDecimal.ZERO
        var totalBalanceOfBidViewInputTxns = BigDecimal.ZERO
        // input txns at fromAddress/minted nft address
        for (input in inputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfInputTxns += input.balance
        }
        // input txns at artaTokenAddress
        for (input in artaInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfArtaInputTxns += input.balance
        }
        // input txns at bid view address
        for (input in bidViewInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfBidViewInputTxns += input.balance
        }
        // txn out minted nft to toAddress -> minTransferrable lovelace with nft token,  txn out Arta token to toAddress -> minTransferrable lovelace with Arta token
        commandBuilder.append("--tx-out $to+${lovelaceAmnt}+\"${token.amount} ${token.policyId}.${token.name}\"+\"${artaToken.amount} ${artaToken.policyId}.${artaToken.name}\" ")
//        // txn out Arta token to toAddress -> minTransferrable lovelace with Arta token
//        commandBuilder.append("--tx-out $to+${lovelaceAmnt}+\"${artaToken.amount} ${artaToken.policyId}.${artaToken.name}\" ")
        val remainingLovelaceInSender = totalBalanceOfInputTxns
        val remainingLovelaceInArta = totalBalanceOfArtaInputTxns
        val remainingLovelaceInBidView = totalBalanceOfBidViewInputTxns - fee - lovelaceAmnt
        // transfer remaining lovelace back to sender
        if (remainingLovelaceInSender > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $from+${remainingLovelaceInSender}$nftStr ")
        // transfer remaining lovelace back to arta token address
        if (remainingLovelaceInArta > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $fromArtaAddress+${remainingLovelaceInArta}$artaTokenStr ")
        // transfer remaining lovelace back to bid view address
        if (remainingLovelaceInBidView > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $bidViewAddress+${remainingLovelaceInBidView}$bidViewStr ")
        commandBuilder.append("--out-file $opFilePath")

        val response = runCliOrScriptExecution(commandBuilder.toString(), opFilePath)
                ?: throw CardanoCliException("Failed to create transaction file $opFilePath")

        return response.success && response.output?.isBlank() == true
    }

    private fun constructArtaTransferTxnFile(inputs: List<TxOutput>, from: String, to: String, token: Token, lovelaceAmnt: BigDecimal, fee: BigDecimal, opFilePath: String): Boolean {
        val nftStr = getNftStrToAppendForTxn(inputs, token)

        val commandBuilder = StringBuilder("${cardanoProperties.cardanoNode} transaction build-raw ${cardanoProperties.era} --fee $fee ")
        var totalBalanceOfInputTxns = BigDecimal.ZERO
        for (input in inputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalBalanceOfInputTxns += input.balance
        }
        commandBuilder.append("--tx-out $to+${lovelaceAmnt}+\"${token.amount} ${token.policyId}.${token.name}\" ")
        val remainingLovelaceInSender = totalBalanceOfInputTxns - fee - lovelaceAmnt
        if (remainingLovelaceInSender > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $from+${remainingLovelaceInSender}$nftStr ")
        commandBuilder.append("--out-file $opFilePath")

        val response = runCliOrScriptExecution(commandBuilder.toString(), opFilePath)
                ?: throw CardanoCliException("Failed to create transaction file $opFilePath")

        return response.success && response.output?.isBlank() == true
    }

    // @param amount : already deducts lovelaceTokenTransfer amount
    private fun constructAdaAndArtaTxnFileUsingAmt(inputs: List<TxOutput>, from: String, to: String, amount: BigDecimal,
                                                   artaInputs: List<TxOutput>, artaFrom: String, artaToken: Token,
                                                   fee: BigDecimal, opFile: String): Boolean {
        //any token str at ada transfer address e.g. bid view from where refund is to be made
        val tokenStrForSender = getNftStrToAppendForTxn(inputs)
        // remaining arta token str
        val artaTokenStr = getNftStrToAppendForTxn(artaInputs, artaToken)
        val commandBuilder = StringBuilder("${cardanoProperties.cardanoNode} transaction build-raw ${cardanoProperties.era} --fee $fee ")
        //totals of input lovelace
        var totalInputBalance = BigDecimal.ZERO
        var totalArtaInputBalance = BigDecimal.ZERO
        // input txns at fromAddress
        for (input in inputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalInputBalance += input.balance
        }
        // input txns at artaTokenAddress
        for (input in artaInputs) {
            commandBuilder.append("--tx-in ${input.hash}#${input.index} ")
            totalArtaInputBalance += input.balance
        }
        // imp: no need to deduct ${lovelaceForTokenTransferAmnt} as it is deducted from amount  already
        // to address received amount deducted by fee
//        commandBuilder.append("--tx-out $to+${amount - fee} ")
        // txn out Arta token to toAddress -> minTransferrable lovelace with Arta token
        commandBuilder.append("--tx-out $to+${amount - fee}+\"${artaToken.amount} ${artaToken.policyId}.${artaToken.name}\" ")
        val remainingAtSender = totalInputBalance - amount
        val remainingAtArta = totalArtaInputBalance
        // return remaining at fromAddress/sender
        if (remainingAtSender > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $from+$remainingAtSender$tokenStrForSender ")
        // transfer remaining lovelace back to arta token address
        if (remainingAtArta > BigDecimal.ZERO)
            commandBuilder.append("--tx-out $artaFrom+${remainingAtArta}$artaTokenStr ")
        commandBuilder.append("--out-file $opFile")
        return runCliOrScriptExecution(command = commandBuilder.toString(), opFile)
                ?.run { this.success && this.output?.isNotBlank() == true } ?: false
    }

    /**
     * Create part of command string to be used during NFT mint or NFT transfer commands.
     * @param outputs: UTXO inputs that are to beused
     * @param deducatable optional token that needs to be deducted in the transaction
     */
    private fun getNftStrToAppendForTxn(outputs: List<TxOutput>, deducatable: Token? = null): String {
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


    // *************************** Helper utilities *************************** //

    private fun getCliVersionNo() = getVersion()?.replace(".", "")?.toLong()

    private fun getDefaultEnvVars() = mapOf(Pair("CARDANO_NODE_SOCKET_PATH", cardanoProperties.socketFile))

    fun runCliOrScriptExecution(command: String, opFilePath: String): CliExecutor.CliResponse? {
        var response = cliExecutor.runAsCliCommand(command, wd, getDefaultEnvVars(), true)
        if (!response.success || !File(opFilePath).exists()) {
            response = cliExecutor.runAsScript(command, wd, getDefaultEnvVars())
            return if (!File(opFilePath).exists()) null else response
        }
        return response
    }
}