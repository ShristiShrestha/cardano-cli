package io.sireto.cardano_cli.exceptions

import org.springframework.http.HttpStatus

class CardanoBadUtxoException(
        _error: String = "Bad UTXO. If this address has any recent transaction yet to be verified in the network, please wait a while and try again later.",
        _desc: String? = null,
        _data: Any? = null
) : BaseException(HttpStatus.FAILED_DEPENDENCY, "CARDANO_CLI_BAD_UTXO", _error, _desc, _data)