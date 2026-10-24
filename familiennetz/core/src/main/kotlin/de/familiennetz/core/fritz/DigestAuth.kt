package de.familiennetz.core.fritz

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * HTTP Digest authentication (RFC 2617, MD5, qop=auth), as required by the
 * FRITZ!Box TR-064 interface.
 */
internal class DigestChallenge(
    val realm: String,
    val nonce: String,
    val qop: String?,
    val opaque: String?,
) {
    private var nonceCount = 0

    fun authorization(
        user: String,
        password: String,
        method: String,
        uri: String,
        cnonce: String = randomHex(8),
    ): String {
        val ha1 = md5("$user:$realm:$password")
        val ha2 = md5("$method:$uri")
        val parts = mutableListOf(
            "username=\"$user\"",
            "realm=\"$realm\"",
            "nonce=\"$nonce\"",
            "uri=\"$uri\"",
            "algorithm=MD5",
        )
        val response = if (qop != null) {
            val nc = "%08x".format(++nonceCount)
            parts += listOf("qop=$qop", "nc=$nc", "cnonce=\"$cnonce\"")
            md5("$ha1:$nonce:$nc:$cnonce:$qop:$ha2")
        } else {
            md5("$ha1:$nonce:$ha2")
        }
        parts += "response=\"$response\""
        if (opaque != null) parts += "opaque=\"$opaque\""
        return "Digest " + parts.joinToString(", ")
    }

    companion object {
        private val PARAM = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^\s,]+))""")

        /** Parses a `WWW-Authenticate` header value, or returns null if it is not a Digest challenge. */
        fun parse(header: String): DigestChallenge? {
            val value = header.trim()
            if (!value.startsWith("Digest", ignoreCase = true)) return null
            val params = PARAM.findAll(value.substring(6)).associate { m ->
                m.groupValues[1].lowercase() to m.groupValues[2].ifEmpty { m.groupValues[3] }
            }
            val nonce = params["nonce"] ?: return null
            val qop = params["qop"]?.split(',')?.map { it.trim() }?.let { if ("auth" in it) "auth" else null }
            return DigestChallenge(params["realm"].orEmpty(), nonce, qop, params["opaque"])
        }

        fun md5(s: String): String =
            MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private val random = SecureRandom()

        private fun randomHex(bytes: Int): String =
            ByteArray(bytes).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
