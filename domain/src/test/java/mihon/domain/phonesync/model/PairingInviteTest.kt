package mihon.domain.phonesync.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PairingInviteTest {

    @Test
    fun `takes a typed address with or without the port`() {
        PairingInvite.typedIn(" 192.168.1.20 ", "k7qm4xpd")?.addresses shouldBe listOf("192.168.1.20:4591")
        PairingInvite.typedIn("https://made-up-pc.local:5000/", "K7QM-4XPD")?.addresses shouldBe
            listOf("made-up-pc.local:5000")
        PairingInvite.typedIn("[fd7a:115c::1]", "K7QM-4XPD")?.addresses shouldBe listOf("[fd7a:115c::1]:4591")
    }

    @Test
    fun `takes an address as the PC's page lists it`() {
        PairingInvite.typedIn("https://192.168.1.5:4591", "K7QM 4XPD") shouldBe
            PairingInvite(listOf("192.168.1.5:4591"), "K7QM-4XPD", fingerprint = null)
    }

    @Test
    fun `a typed address comes without a fingerprint`() {
        PairingInvite.typedIn("192.168.1.20", "K7QM-4XPD")?.fingerprint shouldBe null
    }

    @Test
    fun `reads the PC's QR code`() {
        val fingerprint = List(32) { "AB" }.joinToString(":")
        val addresses = """["https://192.168.1.5:4591","https://100.64.0.7:4591"]"""

        PairingInvite.scanned(
            """{"duskreaderSync":1,"code":"K7QM-4XPD","addresses":$addresses,"fingerprint":"$fingerprint","new":true}""",
        ) shouldBe PairingInvite(
            addresses = listOf("192.168.1.5:4591", "100.64.0.7:4591"),
            code = "K7QM-4XPD",
            fingerprint = "AB".repeat(32),
        )
    }

    @Test
    fun `refuses QR codes that can't be paired with`() {
        val fingerprint = "AB".repeat(32)

        PairingInvite.scanned("https://example.com") shouldBe null
        PairingInvite.scanned(
            """{"duskreaderSync":2,"code":"K7QM-4XPD","addresses":["192.168.1.5"],"fingerprint":"$fingerprint"}""",
        ) shouldBe null
        PairingInvite.scanned(
            """{"duskreaderSync":1,"code":"K7QM-4XPD","addresses":[],"fingerprint":"$fingerprint"}""",
        ) shouldBe null
        PairingInvite.scanned("""{"duskreaderSync":1,"code":"K7QM-4XPD","addresses":["192.168.1.5"]}""") shouldBe null
    }

    @Test
    fun `refuses what can't be an address or a code`() {
        PairingInvite.typedIn("", "K7QM-4XPD") shouldBe null
        PairingInvite.typedIn("user@192.168.1.20", "K7QM-4XPD") shouldBe null
        PairingInvite.typedIn("http://192.168.1.20:4567", "K7QM-4XPD") shouldBe null
        PairingInvite.typedIn("192.168.1.20", "K7QM") shouldBe null
    }

    @Test
    fun `shows the fingerprint as the PC does`() {
        "0123456789ABCDEF".displayedFingerprint() shouldBe "01:23:45:67:89:AB:CD:EF"
    }

    @Test
    fun `reads a fingerprint as the PC shows it`() {
        val pairs = "AB:CD:EF:01:23:45:67:89".repeat(4).chunked(23).joinToString(":")

        PairingInvite.normalizeFingerprint(pairs) shouldBe "ABCDEF0123456789".repeat(4)
        PairingInvite.normalizeFingerprint("AB:CD") shouldBe null
    }
}
