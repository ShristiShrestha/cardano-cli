package io.sireto.cardano_cli.entities

import io.swagger.annotations.ApiModel
import io.swagger.annotations.ApiModelProperty
import java.math.BigDecimal

@ApiModel(value = "Transaction output")
data class TxOutput(
        @ApiModelProperty(value = "Tx hash")
        val hash: String,

        @ApiModelProperty(value = "Tx index")
        val index: String,

        @ApiModelProperty(value = "Tx total balance in lovelace")
        val balance: BigDecimal,

        @ApiModelProperty(value = "Tokens associated with the tx")
        val tokens: List<Token>
)
