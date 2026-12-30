package mihon.data.adblock

import eu.kanade.tachiyomi.data.track.FakeTrackerServer
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AdHostRepositoryImplTest {

    @TempDir
    lateinit var tempDir: File

    private var requests = 0
    private var response = """
        [Adblock Plus 2.0]
        ! Title: EasyList
        ||ads.example^
        ||popup.example^${'$'}popup
        ||other.example^${'$'}third-party,popup
        ||site.example^${'$'}domain=a.example
        ||path.example/ads/
        @@||allowed.example^
        a.example##.banner
    """.trimIndent()

    private val server = FakeTrackerServer {
        requests++
        response
    }

    private fun getRepository() = AdHostRepositoryImpl(
        context = mockk { every { cacheDir } returns tempDir },
        networkHelper = mockk { every { client } returns server.client },
    )

    @Test
    fun `keeps the hosts that are blocked completely`() = runTest {
        val expected = listOf("ads.example", "popup.example", "other.example")

        getRepository().getAdHosts() shouldContainExactlyInAnyOrder expected
        getRepository().getAdHosts() shouldContainExactlyInAnyOrder expected

        requests shouldBe 1
    }

    @Test
    fun `keeps the old list when a new one can't be read`() = runTest {
        getRepository().getAdHosts().size shouldBe 3
        File(tempDir, "ad_hosts.txt").setLastModified(0)
        response = "<html></html>"

        getRepository().getAdHosts().size shouldBe 3
        requests shouldBe 2
    }
}
