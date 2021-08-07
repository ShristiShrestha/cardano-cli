package io.sireto.entities

import io.sireto.artano.mintserver.dto.cardanocli.TxOutput
import java.math.BigDecimal

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 *
 * Internal DTO classes used to invoke various methods of Cardano CLI Service
 **/


data class TxResponse(
        val fee: BigDecimal,
        val txId: String
)

data class MultiReceiver(
        val address: String,
        val ada: BigDecimal
)

data class UpdateTxn(
        val adaInputs: List<TxOutput>? = null,
        val tokenInputs: List<TxOutput>? = null
)

data class TxnFiles(
        val rawTxnFilePath: String,
        val rawTxnWithFeeFilePath: String,
        val signedTxnFilePath: String,
        val protocolJsonFilePath: String
)

data class TokenMintParams(
        val mintAddress: String,
        val policyScriptFiles: List<String>,
        val policyId: String,
        val tokenName: String,
        val tokenAmount: BigDecimal = BigDecimal.ONE,
        val signingKeyFiles: List<String>,
        val txnDir: String,
        val metadataFile: String?
)

//todo: add lovelace to accomodate AdaAndArtaTransferParams
data class TokenTransferParams(
        val tokenAddress: String,
        val receiverAddress: String,
        val policyScriptFile: String,
        val tokenName: String,
        val tokenAmount: BigDecimal,
        val signingKeyFiles: List<String>,
        val txnDir: String,
        val adaAddress: String? =  null
)

data class AdaTransferParams(
        val adaAddress: String, // sender address for lovelace
        val receiverAddress: String? = null, // if only single receiver
        val lovelace: BigDecimal, // if multi receivers, it amounts to total lovelace
        val signingKeyFile: String, // sender address signing file key
        val includeFee: Boolean, // in case of single receiver, should the lovelace amount to include fee
        val receivers: List<MultiReceiver>? =  null, // in case of multi receivers
)