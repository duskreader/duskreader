package mihon.data.pornhwadb

import eu.kanade.tachiyomi.data.track.FakeTrackerServer
import eu.kanade.tachiyomi.data.track.trackerJson
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries
import mihon.domain.pornhwadb.service.RateLimitException
import okhttp3.Interceptor
import okio.Buffer
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class PornhwaDbServiceImplTest {

    private val server = FakeTrackerServer { request ->
        if ("tracking" in request.url.encodedPath) {
            """{"data": [{"pornhwa": {"id": 7}, "status": "plan_to_read", "currentChapter": null, "isPrivate": true}]}"""
        } else if (request.url.encodedPath.endsWith("/similar")) {
            """{"data": [{"id": 8, "title": "Other", "coverImage": null, "authors": ["Author"], "artists": [],
                "sharedTags": 3, "hasSharedAuthor": true, "hasSharedArtist": false, "matchScore": 7.5}]}"""
        } else if (request.url.queryParameter("hasGallery") == "true") {
            """{"data": [{"id": 7}]}"""
        } else if (request.url.queryParameter("search") != null) {
            """{"data": [{"id": 7, "title": "Title", "coverImage": "https://example.com/7.jpg",
                "authors": ["Author"], "artists": ["Artist", "Author"]}]}"""
        } else if (request.url.queryParameter("fields") == "alternativeTitles") {
            """{"data": {"alternativeTitles": ["Other"]}}"""
        } else {
            """{"data": {"id": 7, "slug": "title", "title": "Title",
                "characters": [{"id": 1, "name": "Name", "image": null, "role": "Main", "description": ""}],
                "chapters": [
                    {"id": 3, "chapterStart": 12.5, "chapterEnd": null, "description": "Short", "tags": [],
                        "characters": []},
                    {"id": 2, "chapterStart": 3, "chapterEnd": 5, "description": "", "tags": ["Tag"],
                        "characters": [{"id": 1, "name": "Name"}]}
                ]}}"""
        }
    }

    private val service = PornhwaDbServiceImpl(
        networkHelper = mockk { every { client } returns server.client },
        json = trackerJson,
        preferences = mockk { every { apiKey.get() } returns "key" },
    )

    @Test
    fun `reads the details of a series`() = runTest {
        val details = service.getDetails(7)

        details.galleryUrl shouldBe "https://pornhwadb.com/pornhwa/7/title/gallery"
        details.hasGallery shouldBe true
        details.characters shouldContainExactly listOf(SeriesCharacter(1, "Name", null, "Main", null))
        details.scenes shouldContainExactly listOf(
            SeriesScene(2, 3.0, 5.0, null, listOf("Tag"), listOf(1)),
            SeriesScene(3, 12.5, null, "Short", emptyList(), emptyList()),
        )
    }

    @Test
    fun `reads and sends reading progress`() = runTest {
        service.getReadingProgress(7) shouldBe ReadingProgress(ReadingStatus.PlanToRead, null, isPrivate = true)
        service.getAllReadingProgress().keys shouldContainExactly setOf(7L)

        service.setReadingProgress(7, ReadingProgress(ReadingStatus.Reading, 12, isPrivate = true))

        server.lastRequest.method shouldBe "PUT"
        server.lastRequest.url.toString() shouldBe "https://pornhwadb.com/api/v1/me/tracking/7"
        val body = Buffer().also { server.lastRequest.body!!.writeTo(it) }.readUtf8()
        body shouldBe """{"status":"reading","currentChapter":12,"isPrivate":true}"""
    }

    @Test
    fun `sends the API key with a search`() = runTest {
        service.search("Title") shouldContainExactly listOf(
            SeriesSearchResult(7, "Title", "https://example.com/7.jpg", listOf("Author", "Artist")),
        )

        server.lastRequest.header("X-API-Key") shouldBe "key"
        server.lastRequest.url.host shouldBe "pornhwadb.com"
        // The API rejects a search for any field that its lists don't have
        server.lastRequest.url.queryParameter("fields") shouldBe "id,title,coverImage,authors,artists"
    }

    @Test
    fun `tells how long to wait when a limit is reached`() = runTest {
        val limit = Interceptor { chain ->
            chain.proceed(chain.request()).newBuilder().code(429).header("Retry-After", "90").build()
        }
        val limitedClient = server.client.newBuilder()
            .apply { interceptors().add(0, limit) }
            .build()
        val limitedService = PornhwaDbServiceImpl(
            networkHelper = mockk { every { client } returns limitedClient },
            json = trackerJson,
            preferences = mockk { every { apiKey.get() } returns "key" },
        )

        shouldThrow<RateLimitException> { limitedService.search("Title") }.retryAfter shouldBe 90.seconds
    }

    @Test
    fun `reads similar series`() = runTest {
        service.getSimilarSeries(7) shouldContainExactly listOf(
            SimilarSeries(
                series = SeriesSearchResult(8, "Other", coverUrl = null, creators = listOf("Author")),
                sharedTags = 3,
                hasSharedAuthor = true,
                hasSharedArtist = false,
            ),
        )
    }

    @Test
    fun `reads the alternative titles of a series`() = runTest {
        service.getAlternativeTitles(7) shouldContainExactly listOf("Other")
    }
}
