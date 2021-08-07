package io.sireto.artano.exceptions

import io.sireto.artano.dtos.common.ErrorDetail
import io.sireto.artano.dto.common.Response
import org.springframework.http.HttpStatus

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @on 11/23/20
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
abstract class BaseException(
        val httpStatus: HttpStatus,
        val code: String,
        val error: String?,
        val desc: String?,
        val data: Any?)
    : Exception(error) {
    fun asErrorResponse() = Response<Any>(error = ErrorDetail(error = error, desc = desc, data = data, code = code))
}