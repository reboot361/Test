package de.familiennetz.core.fritz

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs the client against a minimal fake FRITZ!Box that enforces Digest auth. */
class FritzBoxClientTest {
    private val user = "fritz1234"
    private val password = "geheim"
    private val realm = "F!Box SOAP-Auth"
    private val nonce = "4F0E1A2B3C4D5E6F"

    private lateinit var server: HttpServer
    private val disallowed = mutableMapOf("192.168.178.21" to true)
    private val soapActions = mutableListOf<String>()

    @BeforeTest
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex -> ex.use { handle(it) } }
        server.start()
    }

    @AfterTest
    fun stop() = server.stop(0)

    private fun client(pw: String = password) =
        FritzBoxClient("http://127.0.0.1/", user, pw, port = server.address.port)

    private fun handle(ex: HttpExchange) {
        if (ex.requestURI.path == "/devicehostlist.lua") return respond(ex, 200, HOST_LIST)

        if (!authorized(ex)) {
            ex.responseHeaders.add("WWW-Authenticate", """Digest realm="$realm", nonce="$nonce", algorithm=MD5, qop="auth"""")
            return respond(ex, 401, "")
        }
        val action = ex.requestHeaders.getFirst("SOAPAction").trim('"').substringAfter('#')
        soapActions += action
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        fun arg(name: String) = Regex("<$name>([^<]*)</$name>").find(body)!!.groupValues[1]

        when (action) {
            "X_AVM-DE_GetHostListPath" -> respond(ex, 200, soap(action, "NewX_AVM-DE_HostListPath" to "/devicehostlist.lua?sid=abc"))
            "GetWANAccessByIP" -> {
                val blocked = disallowed[arg("NewIPv4Address")] ?: return respond(ex, 500, FAULT_714)
                respond(ex, 200, soap(action, "NewDisallow" to if (blocked) "1" else "0", "NewWANAccess" to if (blocked) "denied" else "granted"))
            }
            "DisallowWANAccessByIP" -> {
                disallowed[arg("NewIPv4Address")] = arg("NewDisallow") == "1"
                respond(ex, 200, soap(action))
            }
            else -> respond(ex, 500, "")
        }
    }

    private fun authorized(ex: HttpExchange): Boolean {
        val header = ex.requestHeaders.getFirst("Authorization") ?: return false
        val p = Regex("""(\w+)="?([^",]*)"?""").findAll(header.removePrefix("Digest ")).associate { it.groupValues[1] to it.groupValues[2] }
        val ha1 = DigestChallenge.md5("$user:$realm:$password")
        val ha2 = DigestChallenge.md5("${ex.requestMethod}:${p["uri"]}")
        val expected = DigestChallenge.md5("$ha1:$nonce:${p["nc"]}:${p["cnonce"]}:auth:$ha2")
        return p["username"] == user && p["nonce"] == nonce && p["response"] == expected
    }

    private fun respond(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray()
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.write(bytes)
    }

    @Test
    fun `lists hosts with block state`() {
        val hosts = client().getHosts()
        assertEquals(3, hosts.size)

        val tablet = hosts.single { it.name == "Tablet-Lena" }
        assertEquals("AA:BB:CC:00:00:01", tablet.mac)
        assertEquals(Host.Connection.WLAN, tablet.connection)
        assertEquals(false, tablet.internetBlocked) // from the host list itself
        assertTrue(tablet.active)

        val console = hosts.single { it.name == "PlayStation" }
        assertEquals(Host.Connection.LAN, console.connection)
        assertEquals(true, console.internetBlocked) // queried via GetWANAccessByIP

        val offline = hosts.single { it.mac == "AA:BB:CC:00:00:03" }
        assertFalse(offline.canBeBlocked)
        assertNull(offline.internetBlocked)
    }

    @Test
    fun `blocks and unblocks a device`() {
        val c = client()
        c.setInternetBlocked("192.168.178.21", false)
        assertFalse(c.isInternetBlocked("192.168.178.21"))
        c.setInternetBlocked("192.168.178.21", true)
        assertTrue(c.isInternetBlocked("192.168.178.21"))
        assertEquals(true, disallowed["192.168.178.21"])
    }

    @Test
    fun `reports wrong password`() {
        assertFailsWith<FritzBoxAuthException> { client("falsch").isInternetBlocked("192.168.178.21") }
    }

    @Test
    fun `translates SOAP faults`() {
        val e = assertFailsWith<FritzBoxException> { client().isInternetBlocked("192.168.178.99") }
        assertEquals("Gerät nicht gefunden.", e.message)
    }

    @Test
    fun `reports unreachable box`() {
        val port = server.address.port
        server.stop(0)
        val e = assertFailsWith<FritzBoxException> {
            FritzBoxClient("127.0.0.1", user, password, port = port, timeoutMs = 1_000).getHosts()
        }
        assertTrue(e.message!!.contains("nicht erreichbar"))
    }

    @Test
    fun `normalises the address`() {
        assertEquals("http://fritz.box:49000", FritzBoxClient.baseUrl(""))
        assertEquals("http://192.168.178.1:49000", FritzBoxClient.baseUrl(" https://192.168.178.1:443/login "))
    }

    private companion object {
        fun soap(action: String, vararg out: Pair<String, String>) =
            """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>""" +
                """<u:${action}Response xmlns:u="urn:x">""" + out.joinToString("") { "<${it.first}>${it.second}</${it.first}>" } +
                "</u:${action}Response></s:Body></s:Envelope>"

        val FAULT_714 = """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><s:Fault>
            <faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail>
            <UPnPError xmlns="urn:dslforum-org:control-1-0"><errorCode>714</errorCode><errorDescription>NoSuchEntryInArray</errorDescription></UPnPError>
            </detail></s:Fault></s:Body></s:Envelope>"""

        val HOST_LIST = """<?xml version="1.0"?><List>
            <Item><Index>1</Index><IPAddress>192.168.178.20</IPAddress><MACAddress>aa:bb:cc:00:00:01</MACAddress>
              <Active>1</Active><HostName>Tablet-Lena</HostName><InterfaceType>802.11</InterfaceType>
              <X_AVM-DE_WANAccess>granted</X_AVM-DE_WANAccess><X_AVM-DE_Disallow>0</X_AVM-DE_Disallow></Item>
            <Item><Index>2</Index><IPAddress>192.168.178.21</IPAddress><MACAddress>AA:BB:CC:00:00:02</MACAddress>
              <Active>0</Active><HostName>PlayStation</HostName><InterfaceType>Ethernet</InterfaceType></Item>
            <Item><Index>3</Index><IPAddress></IPAddress><MACAddress>AA-BB-CC-00-00-03</MACAddress>
              <Active>0</Active><HostName></HostName><InterfaceType></InterfaceType></Item>
            </List>"""
    }
}
