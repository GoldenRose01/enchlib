package goldenrose01.enchlib.network

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Utility per comprimere/decomprimere snapshot JSON/config prima dell'invio in rete.
 */
object ConfigCompression {

    fun compressUtf8(text: String): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(text.toByteArray(StandardCharsets.UTF_8))
        }
        return bos.toByteArray()
    }

    fun decompressUtf8(compressed: ByteArray): String {
        val bis = ByteArrayInputStream(compressed)
        return GZIPInputStream(bis).use { gzip ->
            gzip.readAllBytes().toString(StandardCharsets.UTF_8)
        }
    }
}
