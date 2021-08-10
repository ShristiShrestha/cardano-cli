package io.sireto.cardano_cli.exceptions

import org.springframework.http.HttpStatus

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
class NftMintFailed(
        _error: String = "Failed to mint NFT.",
        _desc: String? = null,
        _data: Any? = null
) : BaseException(HttpStatus.BAD_REQUEST, "NFT_MINT_FAILED", _error, _desc, _data)