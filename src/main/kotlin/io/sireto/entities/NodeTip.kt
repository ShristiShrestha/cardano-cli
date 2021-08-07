package io.sireto.artano.dto.cardanocli

import java.math.BigInteger

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
data class NodeTip(
        val epoch: BigInteger, // epoch id
        val hash: String, // hash info
        val slot: BigInteger, // slot number
        val block: BigInteger, // block id
        val era: String? // network era
)
