package io.sireto.exceptions

import io.sireto.artano.exceptions.BaseException
import org.springframework.http.HttpStatus

/**
 * Missing or invalid params
 * in cardano cli service
 */
class BadParamsException(
        _error: String = "Bad Request",
        _desc: String? = null,
        _data: Any? = null
) : BaseException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", _error, _desc, _data)