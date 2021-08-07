package io.sireto.artano.dto.cardanocli

import io.swagger.annotations.ApiModel
import io.swagger.annotations.ApiModelProperty
import java.math.BigDecimal

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
@ApiModel(value = "Token Details of the user.")
data class Token (
        @ApiModelProperty(value = "Policy Id", example="0b3905e3a32ce2c5c1863fae7e689008f0045f30260e31e0842494ea")
        val policyId: String,
        @ApiModelProperty(value = "Token name", example="Cat")
        val name: String,
        @ApiModelProperty(value = "Number of tokens available", example="1")
        val amount: BigDecimal
        )