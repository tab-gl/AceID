package app.tab.aid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import app.tab.aid.ui.scan.ApprovalLink
import app.tab.aid.ui.scan.ScanViewModel

/**
 * The scanned QR's contents.
 *
 * The QR the website shows encodes `<issuer>/login/qr/approve?request=…&secret=…`. This
 * parses it, and it must refuse everything else: a code for another host, another path,
 * or a plain-http URL is not a sign-in this app should approve.
 */
class ScanLinkTest {

    private val issuer = "https://identity.ace-base.cc"
    private val secret = "s".repeat(43)

    @Test
    fun readsTheRequestAndSecretFromTheIssuerSLink() {
        val link = ScanViewModel.parseApprovalLink(
            "https://identity.ace-base.cc/login/qr/approve?request=req-1&secret=$secret",
            issuer,
        )
        assertEquals(ApprovalLink(request = "req-1", secret = secret), link)
    }

    @Test
    fun refusesACodeForAnotherHost() {
        assertNull(
            ScanViewModel.parseApprovalLink(
                "https://evil.example/login/qr/approve?request=req-1&secret=$secret",
                issuer,
            ),
        )
    }

    @Test
    fun refusesAnotherPathOnTheSameHost() {
        assertNull(
            ScanViewModel.parseApprovalLink(
                "https://identity.ace-base.cc/delete-my-id?request=req-1&secret=$secret",
                issuer,
            ),
        )
    }

    @Test
    fun refusesAPlainHttpCode() {
        assertNull(
            ScanViewModel.parseApprovalLink(
                "http://identity.ace-base.cc/login/qr/approve?request=req-1&secret=$secret",
                issuer,
            ),
        )
    }

    @Test
    fun refusesACodeWithoutASecret() {
        assertNull(
            ScanViewModel.parseApprovalLink(
                "https://identity.ace-base.cc/login/qr/approve?request=req-1",
                issuer,
            ),
        )
    }

    @Test
    fun refusesSomethingThatIsNotAUrl() {
        assertNull(ScanViewModel.parseApprovalLink("just some text", issuer))
    }
}
