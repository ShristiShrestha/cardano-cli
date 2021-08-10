package io.sireto.cardano_cli.utils

import org.apache.commons.io.FilenameUtils
import org.springframework.util.MimeType
import org.springframework.web.multipart.MultipartFile
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLConnection

/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @on 12/11/20
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/
object FileUtils {

    fun convertMultipartToFile(file: MultipartFile, path: String): File {
        val newFile = File(path)
        val fos = FileOutputStream(newFile)
        fos.write(file.bytes)
        fos.close()
        return newFile
    }

    fun determineType(ipStream: InputStream) = URLConnection.guessContentTypeFromStream( ipStream )

    fun determineExtensionFromType(type: String): String{
        val mimeType = MimeType.valueOf(type)
        return if (mimeType.subtype.isBlank()) mimeType.type else mimeType.subtype
    }

    fun getFileName(file: MultipartFile) = (file.originalFilename ?: file.name)

    fun getFileExtension(file: MultipartFile) = FilenameUtils.getExtension(file.getOriginalFilename());

    fun getKiloBytesSize(file: File) = (file.length() / 1024).toString().toDouble()

    fun getBytesSize(file: File) = file.length().toString().toInt()
}