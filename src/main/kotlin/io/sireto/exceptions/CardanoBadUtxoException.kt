package io.sireto.exceptions

import io.sireto.artano.exceptions.BaseException
import org.springframework.http.HttpStatus

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
class CardanoBadUtxoException(
        _error: String = "Bad UTXO. If this address has any recent transaction yet to be verified in the network, please wait a while and try again later.",
        _desc: String? = null,
        _data: Any? = null
) : BaseException(HttpStatus.FAILED_DEPENDENCY, "CARDANO_CLI_BAD_UTXO", _error, _desc, _data)