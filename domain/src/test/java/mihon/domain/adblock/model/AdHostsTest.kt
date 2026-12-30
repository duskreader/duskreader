package mihon.domain.adblock.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AdHostsTest {

    private val adHosts = AdHosts(setOf("ads.example", "track.site.example"))

    @Test
    fun `contains hosts and everything below them`() {
        ("ads.example" in adHosts) shouldBe true
        ("cdn.Ads.example" in adHosts) shouldBe true
        ("a.track.site.example" in adHosts) shouldBe true
    }

    @Test
    fun `doesn't contain parents or similar names`() {
        ("site.example" in adHosts) shouldBe false
        ("example" in adHosts) shouldBe false
        ("myads.example" in adHosts) shouldBe false
    }
}
