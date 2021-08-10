package io.sireto.cardano_cli.service

import io.sireto.cardano_cli.components.CardanoProperties
import io.sireto.cardano_cli.components.CardanoTransaction
import io.sireto.cardano_cli.components.PlatformProperties
import io.sireto.cardano_cli.entities.*
import io.sireto.cardano_cli.exceptions.BadParamsException
import io.sireto.cardano_cli.exceptions.CardanoCliException
import io.sireto.cardano_cli.exceptions.NftMintFailed
import io.sireto.cardano_cli.utils.FileUtils
import io.sireto.cardano_cli.utils.MathUtils.truncDecimal
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.io.File
import java.math.BigDecimal
import java.util.*

@Service
class ArtaCardanoCliService @Autowired constructor(
    private val adaTempFolder: String,
    private val platformProperties: PlatformProperties,
    private val cardanoProperties: CardanoProperties,
    private val cardanoCliService: CardanoCliService
)  {

    var initTxn = CardanoTransaction(
        cli = cardanoProperties.cardanoNode,
        era = cardanoProperties.era,
        network = cardanoProperties.network)

    fun mintToken(params: TokenMintParams): TxResponse {
        val hasHigherCliVersion = cardanoCliService.hasHigherVersionNo()
        validateMeta(params.metadataFile)
        val mintTxnFiles = getTxnFilePaths(params.txnDir, "txn_")
        cardanoCliService.extractNetworkProtocolParams(mintTxnFiles.protocolJsonFilePath)
        val mintAddressUtxo = cardanoCliService.getUtxo(params.mintAddress)
        var mintAddressInputs = mintAddressUtxo.txOutForTokenMint(BigDecimal.ZERO)
            ?: throw CardanoCliException("Insufficient balance to mint token ${params.tokenName}.")
        val transaction = initTxn
            .copy()
            .policyId(params.policyId)
            .policyScriptFile(params.policyScriptFiles)
            .mintAddress(params.mintAddress)
            .tokenInputs(mintAddressInputs)
            .tokenName(params.tokenName)
            .tokenAmount(params.tokenAmount)
            .metadataFile(params.metadataFile!!)
            .protocolJsonPath(mintTxnFiles.protocolJsonFilePath)
            .signingKeyFiles(params.signingKeyFiles)
        cardanoCliService
            .txn(transaction)
            .buildTokenMintTxn(mintTxnFiles.rawTxnFilePath, includePolicy = hasHigherCliVersion)
            .runMinFeeCli(mintTxnFiles.rawTxnFilePath, 1)
        val fee = cardanoCliService.getTxnFee()
        mintAddressInputs = mintAddressUtxo.txOutForTokenMint(fee) ?: throw CardanoCliException("Insufficient balance with fee $fee to mint ${params.tokenName}.")
        cardanoCliService
            .updateTxn(UpdateTxn(tokenInputs = mintAddressInputs))
            .buildTokenMintTxn(mintTxnFiles.rawTxnWithFeeFilePath, includePolicy = hasHigherCliVersion)
            .signTxn(mintTxnFiles.rawTxnWithFeeFilePath, mintTxnFiles.signedTxnFilePath)
            .submitTxn(mintTxnFiles.signedTxnFilePath)
        val txHash = cardanoCliService.getTxHash(mintTxnFiles.rawTxnWithFeeFilePath)
        return TxResponse(cardanoCliService.getTxnFee(), txHash)
    }

    fun transferToken(params: TokenTransferParams): TxResponse {
        val hasSeparateAdaAddress = !params.adaAddress.isNullOrBlank()
        // generate token policy id
        val policyId = cardanoCliService.generatePolicyId(params.policyScriptFile)
            ?: throw CardanoCliException("Failed to resolve policy ID")
        // get min lovelace required to transfer with token
        val minLovelaceTransfer = cardanoCliService.calculateMinTransferableLovelace(adaTempFolder)
        // get utxos and inputs for both token and ada paying addresses
        val tokenUtxo = cardanoCliService.getUtxo(params.tokenAddress)
        val adaUtxo = params.adaAddress?.run { cardanoCliService.getUtxo(this) } ?: throw CardanoCliException("Ada address UTXO is missing.")
        var transferrableLovelaceWithTokenAtAda = if(params.transferWholeLovelaceWithFee) adaUtxo.totalBalance else minLovelaceTransfer
        var tokenInputs = tokenUtxo.txOutForTokenTransfer(
            minBalanceRequired = if(hasSeparateAdaAddress) BigDecimal.ZERO else transferrableLovelaceWithTokenAtAda,
            tokenName = params.tokenName,
            tokenAmount = params.tokenAmount,
            policyId = policyId) ?: throw CardanoCliException("Address ${tokenUtxo.address} has insufficient either | i.e. ${params.tokenAmount} ${params.tokenName} tokens with policy id ${policyId}| or lovelace.")
        var adaInputs = if(hasSeparateAdaAddress) adaUtxo.txOutForAdaTransfer(transferrableLovelaceWithTokenAtAda)
            ?: throw CardanoCliException("Insufficient amount at ada address ${params.adaAddress} to transfer the token ${params.tokenName}.")
        else listOf()
        // generate txn file paths
        val transferTxnFiles = getTxnFilePaths(params.txnDir, "transfer_")
        // extract protocol parameters to the file
        cardanoCliService.extractNetworkProtocolParams(transferTxnFiles.protocolJsonFilePath)
        val transaction =  initTxn
            .copy()
            .policyId(policyId)
            .protocolJsonPath(transferTxnFiles.protocolJsonFilePath)
            .tokenName(params.tokenName)
            .tokenAddress(params.tokenAddress)
            .tokenAmount(params.tokenAmount)
            .adaAddress(params.adaAddress)
            .receiverAddress(params.receiverAddress)
            .lovelace(transferrableLovelaceWithTokenAtAda)
            .tokenInputs(tokenInputs)
            .adaInputs(adaInputs)
            .signingKeyFiles(params.signingKeyFiles)
        cardanoCliService
            .txn(transaction)
            .buildTokenTransferTxn(transferTxnFiles.rawTxnFilePath, params.transferWholeLovelaceWithFee)
            .runMinFeeCli(transferTxnFiles.rawTxnFilePath, 2)
        val fee = cardanoCliService.getTxnFee()
        transferrableLovelaceWithTokenAtAda = if(params.transferWholeLovelaceWithFee) transferrableLovelaceWithTokenAtAda else minLovelaceTransfer + fee
        tokenInputs = if(hasSeparateAdaAddress) tokenInputs else tokenUtxo.txOutForTokenTransfer(
            minBalanceRequired = transferrableLovelaceWithTokenAtAda,
            tokenName = params.tokenName,
            tokenAmount = params.tokenAmount,
            policyId = policyId) ?: throw CardanoCliException("Address ${tokenUtxo.address} has insufficient either | i.e. ${params.tokenAmount} ${params.tokenName} tokens with policy id ${policyId}| or lovelace including fee.")
        adaInputs = if(hasSeparateAdaAddress) adaUtxo.txOutForAdaTransfer(transferrableLovelaceWithTokenAtAda)
            ?: throw CardanoCliException("Insufficient lovelace including fee at ada address ${params.adaAddress} to transfer the token.") else listOf()
        cardanoCliService
            .updateTxn(UpdateTxn(tokenInputs = tokenInputs,  adaInputs = adaInputs))
            .buildTokenTransferTxn(transferTxnFiles.rawTxnWithFeeFilePath, params.transferWholeLovelaceWithFee)
            .signTxn(transferTxnFiles.rawTxnWithFeeFilePath, transferTxnFiles.signedTxnFilePath)
            .submitTxn(transferTxnFiles.signedTxnFilePath)
        val txHash = cardanoCliService.getTxHash(transferTxnFiles.rawTxnWithFeeFilePath)
        return TxResponse(cardanoCliService.getTxnFee(), txHash)
    }

    fun transferAda(params: AdaTransferParams): TxResponse {
        val hasMultiReceivers = !params.receivers.isNullOrEmpty()
        // truncate decimal digits
        val roundedLovelace = params.lovelace.truncDecimal()
        // ada utxo
        val adaUtxo = cardanoCliService.getUtxo(params.adaAddress)
        // check receiver(s) is/are provided
        if (params.receiverAddress.isNullOrBlank() && !hasMultiReceivers)
            throw BadParamsException("Either single or multiple receiver(s) parameter is missing.")
        // check if balance is available is in ada address
        if (adaUtxo.totalBalance < roundedLovelace) throw BadParamsException("Insufficient balance to transfer.")
        // check if minimum transferable lovelace is in ada adress
        if (roundedLovelace < cardanoCliService.calculateMinTransferableLovelace(adaTempFolder))
            throw BadParamsException("Transfer amount too small.")
        // create txn dir for ada  transfer
        val txnDir = "${cardanoProperties.workingDir}/temp-transfer-txns"
        File(txnDir).mkdirs()
        val transferTxnFiles = getTxnFilePaths(txnDir, "${UUID.randomUUID()}_")
        val transaction: CardanoTransaction?
        try {
            // extract network protocol to the file
            cardanoCliService.extractNetworkProtocolParams(transferTxnFiles.protocolJsonFilePath)
            // ada lovelace required to fetch inputs from ada address
            val adaLovelace = if(params.includeFee || hasMultiReceivers) roundedLovelace
            else roundedLovelace + cardanoCliService.calculateMinTransferableLovelace(adaTempFolder)
            var adaInputs = adaUtxo.txOutForAdaTransfer(adaLovelace) ?: throw CardanoCliException("Insufficient token or balance.")
            transaction = initTxn
                .copy()
                .protocolJsonPath(transferTxnFiles.protocolJsonFilePath)
                .adaAddress(params.adaAddress)
                .adaInputs(adaInputs)
                .lovelace(roundedLovelace)
                .receiverAddress(params.receiverAddress)
                .signingKeyFiles(listOf(params.signingKeyFile))
            cardanoCliService
                .txn(transaction)
                .buildAdaTransferTxn(transferTxnFiles.rawTxnFilePath, params.includeFee, params.receivers, platformProperties.postAuctionReceiver)
                .runMinFeeCli(transferTxnFiles.rawTxnFilePath, if(hasMultiReceivers) params.receivers?.size ?: 1 else 2)
            val fee = cardanoCliService.getTxnFee()
            // update ada inputs
            if(!params.includeFee && !hasMultiReceivers){
                adaInputs = adaUtxo.txOutForAdaTransfer(adaLovelace + fee)
                    ?: throw CardanoCliException("Insufficient balance to cover fee ($fee lovelace) and amount ($roundedLovelace). Ada transfer aborted.")
            }
            cardanoCliService
                .updateTxn(UpdateTxn(adaInputs = adaInputs))
                .buildAdaTransferTxn(transferTxnFiles.rawTxnFilePath, params.includeFee, params.receivers, platformProperties.postAuctionReceiver)
                .signTxn(transferTxnFiles.rawTxnFilePath, transferTxnFiles.signedTxnFilePath)
                .submitTxn(transferTxnFiles.signedTxnFilePath)
            val txHash = cardanoCliService.getTxHash(transferTxnFiles.rawTxnFilePath)
            return TxResponse(fee, txHash)
        }
        finally{
            // remove temporary txn files
            if(File(transferTxnFiles.protocolJsonFilePath).exists()) File(transferTxnFiles.protocolJsonFilePath).delete()
            if(File(transferTxnFiles.rawTxnFilePath).exists()) File(transferTxnFiles.rawTxnFilePath).delete()
            if(File(transferTxnFiles.signedTxnFilePath).exists()) File(transferTxnFiles.signedTxnFilePath).delete()
        }
    }


    /***********************get transaction files paths***************************/

    fun getTxnFilePaths(txnDir: String,  prefix: String): TxnFiles {
        val timestamp = Date().time.toString()
        val rawTxnFilePath = "${txnDir}/$prefix$timestamp-raw.txn"
        val rawTxnWithFeeFilePath = "${txnDir}/$prefix$timestamp-full.txn"
        val signedTxnFilePath = "${txnDir}/$prefix$timestamp-signed.txn"
        val protocolJsonFilePath = "${txnDir}/network-protocol.json"
        return TxnFiles(
            rawTxnFilePath = rawTxnFilePath,
            rawTxnWithFeeFilePath = rawTxnWithFeeFilePath,
            signedTxnFilePath = signedTxnFilePath,
            protocolJsonFilePath = protocolJsonFilePath
        )
    }

    /***********************validations***************************/

    /**
     * Make sure file exists
     * and MB size is not exceeded
     */
    fun validateMeta(path: String?){
        val maxMetadataByteSizeAllowed = 16 * 1024
        path?.run {
            val fileSize = FileUtils.getBytesSize(File(this))
            if (fileSize >= maxMetadataByteSizeAllowed) throw NftMintFailed("Max metadata file size is 16 KB")
        } ?: throw NftMintFailed("Failed to resolve metadata file. Please upload one.")
    }

}
