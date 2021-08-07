package io.sireto.exceptions

import io.sireto.artano.exceptions.BaseException
import org.springframework.http.HttpStatus

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
class CardanoCliException(
        _error: String = "There is an error with commands in Cardano CLI",
        _desc: String? = null,
        _data: Any? = null
) : BaseException(HttpStatus.FAILED_DEPENDENCY, "CARDANO_CLI_COMMAND_FAILED", _error, _desc, _data){
    constructor(_error: String?) : this(_error = _error ?: "There is an error with commands in Cardano CLI")
}