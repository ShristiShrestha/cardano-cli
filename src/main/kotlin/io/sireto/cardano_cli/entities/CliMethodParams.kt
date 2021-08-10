package io.sireto.cardano_cli.entities

import java.math.BigDecimal

data class TxResponse(
        val fee: BigDecimal, // txn fee incurred
        val txId: String // txn id generated
)

data class MultiReceiver(
        val address: String, // receiver address
        val ada: BigDecimal // lovelace to be received by the address
)

data class UpdateTxn(
    val adaInputs: List<TxOutput>? = null, // update CardanoTransaction ada inputs
    val tokenInputs: List<TxOutput>? = null // update CardanoTransaction token inputs
)

data class TxnFiles(
        val rawTxnFilePath: String, // txn file path without fee inclusion
        val rawTxnWithFeeFilePath: String, // txn file path with fee included
        val signedTxnFilePath: String, // txn file path after signing
        val protocolJsonFilePath: String // txn network protocol json file path
)

data class TokenMintParams(
        val mintAddress: String, // wallet address to mint
        val policyScriptFiles: List<String>, // witness policy scripts for minting
        val policyId: String, // generated policy id for token
        val tokenName: String, // token name
        val tokenAmount: BigDecimal = BigDecimal.ONE, // token amount to mint
        val signingKeyFiles: List<String>, // signing key files include token wallet address
        val txnDir: String, // txn directory for this txn storage
        val metadataFile: String? // token meta data json file path
)

//todo: add lovelace to accomodate AdaAndArtaTransferParams
data class TokenTransferParams(
        val tokenAddress: String, // token origin wallet address
        val receiverAddress: String, // token receiving wallet address
        val policyScriptFile: String, // token policy script
        val tokenName: String, // token name
        val tokenAmount: BigDecimal, // lovelace to transfer with token
        val signingKeyFiles: List<String>, // signing key files include token and ada wallet addresses
        val txnDir: String, // txn directory for this txn storage
        val adaAddress: String? =  null, // separate wallet address to pay for token lovelace
        var transferWholeLovelaceWithFee: Boolean = false // include fee in transferring lovelace, no return back to ada address
)

data class AdaTransferParams(
    val adaAddress: String, // sender address for lovelace
    val receiverAddress: String? = null, // if only single receiver
    val lovelace: BigDecimal, // if multi receivers, it amounts to total lovelace
    val signingKeyFile: String, // sender address signing file key
    val includeFee: Boolean, // in case of single receiver, should the lovelace amount to include fee
    val receivers: List<MultiReceiver>? =  null, // in case of multi receivers
)