package io.sireto.artano.mintserver.dto.cardanocli

import io.sireto.artano.dto.cardanocli.Token
import java.math.BigDecimal

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
data class TxOutput(
        val hash: String,
        val index: String,
        val balance: BigDecimal,
        val tokens: List<Token>
)
