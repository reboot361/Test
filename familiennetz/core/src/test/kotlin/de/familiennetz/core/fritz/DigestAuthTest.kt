package de.familiennetz.core.fritz

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DigestAuthTest {
    @Test
    fun `matches RFC 2617 example`() {
        val challenge = DigestChallenge.parse(
            """Digest realm="testrealm@host.com", qop="auth,auth-int", """ +
                """nonce="dcd98b7102dd2f0e8b11d0f600bfb0c093", opaque="5ccc069c403ebaf9f0171e9517f40e41"""",
        )!!
        val header = challenge.authorization("Mufasa", "Circle Of Life", "GET", "/dir/index.html", cnonce = "0a4f113b")
        assertContains(header, "response=\"6629fae49393a05397450978507c4ef1\"")
        assertContains(header, "nc=00000001")
        assertContains(header, "opaque=\"5ccc069c403ebaf9f0171e9517f40e41\"")
    }

    @Test
    fun `counts nonce uses`() {
        val challenge = DigestChallenge.parse("""Digest realm="r", nonce="n", qop="auth"""")!!
        challenge.authorization("u", "p", "POST", "/x")
        assertContains(challenge.authorization("u", "p", "POST", "/x"), "nc=00000002")
    }

    @Test
    fun `ignores non-digest challenges`() {
        assertNull(DigestChallenge.parse("""Basic realm="x""""))
    }

    @Test
    fun `parses unquoted values`() {
        val challenge = DigestChallenge.parse("""Digest realm="HTTPS Access",nonce=ABC123,algorithm=MD5,qop=auth""")!!
        assertEquals("HTTPS Access", challenge.realm)
        assertEquals("ABC123", challenge.nonce)
        assertEquals("auth", challenge.qop)
    }
}
