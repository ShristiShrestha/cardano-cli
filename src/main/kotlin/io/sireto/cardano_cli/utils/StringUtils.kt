package io.sireto.cardano_cli.utils

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException


/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
object StringUtils {

    private val gson = Gson()

    private fun ByteArray.toHex() = joinToString(separator = "") { byte -> "%02x".format(byte) }

    fun String.toHash(): String {
        val digest: MessageDigest
        try {
            digest = MessageDigest.getInstance("SHA-256")
            val hash = digest.digest(
                this.toByteArray(StandardCharsets.UTF_8)
            )
            return hash.toHex()
        } catch (e: NoSuchAlgorithmException) {
            e.printStackTrace()
        }
        return ""
    }

    fun jsonToMap(json: String?): Map<String, Any> =
            if (json.isNullOrBlank()) mapOf()
            else gson.fromJson(json, object : TypeToken<Map<String, Any>>() {}.type)
}