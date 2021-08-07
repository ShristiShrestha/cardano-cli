package io.sireto.exceptions

import io.sireto.entities.common.ErrorDetail
import io.sireto.entities.common.Response
import org.springframework.http.HttpStatus

abstract class BaseException(
        val httpStatus: HttpStatus,
        val code: String,
        val error: String?,
        val desc: String?,
        val data: Any?)
    : Exception(error) {
    fun asErrorResponse() = Response<Any>(error = ErrorDetail(error = error, desc = desc, data = data, code = code))
}