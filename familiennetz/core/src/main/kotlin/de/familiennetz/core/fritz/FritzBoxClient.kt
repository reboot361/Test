package de.familiennetz.core.fritz

import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory

open class FritzBoxException(message: String, cause: Throwable? = null) : IOException(message, cause)

class FritzBoxAuthException :
    FritzBoxException("Anmeldung fehlgeschlagen: Benutzername oder Kennwort falsch.")

/**
 * Talks to a FRITZ!Box via TR-064 (SOAP over HTTP with Digest authentication).
 *
 * Requires "Zugriff für Anwendungen zulassen" to be enabled on the box and a user
 * with the "FRITZ!Box Einstellungen" permission.
 *
 * @param address host name or IP of the box, e.g. `fritz.box` or `192.168.178.1`.
 */
class FritzBoxClient(
    address: String,
    private val user: String,
    private val password: String,
    port: Int = TR064_PORT,
    private val timeoutMs: Int = 8_000,
) {
    private val baseUrl = baseUrl(address, port)
    private var challenge: DigestChallenge? = null

    /** Returns all devices the box knows. With [withBlockState], fills in missing block states per device. */
    fun getHosts(withBlockState: Boolean = true): List<Host> {
        val path = call(HOSTS, "X_AVM-DE_GetHostListPath")["NewX_AVM-DE_HostListPath"]
            ?: throw FritzBoxException("Die FRITZ!Box hat keine Geräteliste geliefert.")
        val hosts = parseHostList(get(path))
        if (!withBlockState) return hosts
        return hosts.map { host ->
            if (host.internetBlocked != null || !host.canBeBlocked) host
            else host.copy(internetBlocked = isInternetBlocked(host.ip!!))
        }
    }

    fun isInternetBlocked(ip: String): Boolean =
        call(HOST_FILTER, "GetWANAccessByIP", "NewIPv4Address" to ip)["NewDisallow"] == "1"

    fun setInternetBlocked(ip: String, blocked: Boolean) {
        call(HOST_FILTER, "DisallowWANAccessByIP", "NewIPv4Address" to ip, "NewDisallow" to if (blocked) "1" else "0")
    }

    private class Service(val type: String, val controlUrl: String)

    private fun call(service: Service, action: String, vararg args: Pair<String, String>): Map<String, String> {
        val body = buildString {
            append("""<?xml version="1.0" encoding="utf-8"?>""")
            append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" """)
            append("""s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body>""")
            append("""<u:$action xmlns:u="${service.type}">""")
            for ((name, value) in args) append("<$name>${escapeXml(value)}</$name>")
            append("</u:$action></s:Body></s:Envelope>")
        }
        val (code, response) = request("POST", service.controlUrl, body, "\"${service.type}#$action\"")
        if (code == 500) throw FritzBoxException(soapFault(response) ?: "Fehler bei $action (HTTP 500)")
        if (code !in 200..299) throw FritzBoxException("Fehler bei $action (HTTP $code)")
        return parseActionResponse(response)
    }

    private fun get(path: String): String {
        val (code, response) = request("GET", path, null, null)
        if (code !in 200..299) throw FritzBoxException("Geräteliste konnte nicht geladen werden (HTTP $code)")
        return response
    }

    @Synchronized
    private fun request(method: String, path: String, body: String?, soapAction: String?): Pair<Int, String> {
        // One retry: the first attempt may lack (or carry an expired) Digest challenge.
        for (attempt in 0..1) {
            val conn = (URI(baseUrl + path).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                challenge?.let { setRequestProperty("Authorization", it.authorization(user, password, method, path)) }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                    setRequestProperty("SOAPAction", soapAction)
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code == 401) {
                    val header = conn.headerFields.entries
                        .filter { it.key.equals("WWW-Authenticate", ignoreCase = true) }
                        .flatMap { it.value }
                        .firstNotNullOfOrNull(DigestChallenge::parse)
                    challenge = header
                    if (attempt == 0 && header != null) continue
                    throw FritzBoxAuthException()
                }
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                return code to (stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
            } catch (e: IOException) {
                if (e is FritzBoxException) throw e
                throw FritzBoxException("FRITZ!Box nicht erreichbar. Ist das Handy im Heimnetz?", e)
            } finally {
                conn.disconnect()
            }
        }
        throw FritzBoxAuthException()
    }

    companion object {
        const val TR064_PORT = 49000

        private val HOSTS = Service("urn:dslforum-org:service:Hosts:1", "/upnp/control/hosts")
        private val HOST_FILTER = Service("urn:dslforum-org:service:X_AVM-DE_HostFilter:1", "/upnp/control/x_hostfilter")

        internal fun baseUrl(address: String, port: Int = TR064_PORT): String {
            val host = address.trim()
                .removePrefix("http://").removePrefix("https://")
                .substringBefore('/').substringBefore(':')
                .ifEmpty { "fritz.box" }
            return "http://$host:$port"
        }

        private fun escapeXml(s: String) = s
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")

        private fun parseXml(xml: String): Document =
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                // Not supported (and not needed) by Android's parser, which never resolves external entities.
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }.newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))

        private fun Element.children(): List<Element> =
            (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

        private val Element.name: String get() = localName ?: tagName.substringAfter(':')

        internal fun parseActionResponse(xml: String): Map<String, String> {
            val body = parseXml(xml).documentElement.children().firstOrNull { it.name == "Body" } ?: return emptyMap()
            val response = body.children().firstOrNull() ?: return emptyMap()
            return response.children().associate { it.name to it.textContent.trim() }
        }

        internal fun soapFault(xml: String): String? = runCatching {
            val elements = parseXml(xml).getElementsByTagNameNS("*", "*")
            val values = (0 until elements.length).map { elements.item(it) as Element }
                .associate { it.name to it.textContent.trim() }
            val code = values["errorCode"]
            when (code) {
                "606" -> "Keine Berechtigung. Der FRITZ!Box-Benutzer braucht das Recht \"FRITZ!Box Einstellungen\"."
                "714" -> "Gerät nicht gefunden."
                null -> values["faultstring"]
                else -> "FRITZ!Box-Fehler $code: ${values["errorDescription"].orEmpty()}"
            }
        }.getOrNull()

        internal fun parseHostList(xml: String): List<Host> =
            parseXml(xml).documentElement.children().filter { it.name == "Item" }.mapNotNull { item ->
                val f = item.children().associate { it.name to it.textContent.trim() }
                val mac = f["MACAddress"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Host(
                    mac = normalizeMac(mac),
                    ip = f["IPAddress"]?.takeIf { it.isNotBlank() },
                    name = f["X_AVM-DE_FriendlyName"]?.takeIf { it.isNotBlank() } ?: f["HostName"].orEmpty().ifBlank { mac },
                    active = f["Active"] == "1",
                    connection = when (f["InterfaceType"]) {
                        "802.11" -> Host.Connection.WLAN
                        "Ethernet" -> Host.Connection.LAN
                        else -> Host.Connection.OTHER
                    },
                    internetBlocked = f["X_AVM-DE_Disallow"]?.let { it == "1" }
                        ?: f["X_AVM-DE_WANAccess"]?.let { if (it == "error") null else it == "denied" },
                )
            }
    }
}
