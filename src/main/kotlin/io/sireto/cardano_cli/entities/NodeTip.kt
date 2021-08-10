package io.sireto.cardano_cli.entities

import io.swagger.annotations.ApiModel
import io.swagger.annotations.ApiModelProperty
import java.math.BigInteger

@ApiModel(value="Cardano node sync details")
data class NodeTip(
        @ApiModelProperty(value = "Epoch number")
        val epoch: BigInteger, // epoch id

        @ApiModelProperty(value = "Hash information")
        val hash: String, // hash info

        @ApiModelProperty(value = "Slot number")
        val slot: BigInteger, // slot number

        @ApiModelProperty(value = "Block identifier")
        val block: BigInteger, // block id

        @ApiModelProperty(value = "Era number")
        val era: String? // network era
)
