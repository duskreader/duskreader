package mihon.domain.pornhwadb.interactor

import eu.kanade.tachiyomi.network.HttpException
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import java.io.IOException

class SetApiKeyTest {

    private val service = FakePornhwaDbService()
    private val preferences = PornhwaDbPreferences(InMemoryPreferenceStore()).apply { apiKey.set("old") }
    private val setApiKey = SetApiKey(service, preferences)

    @Test
    fun `saves a key that works`() = runTest {
        setApiKey.await("new") shouldBe SetApiKey.Result.Connected

        preferences.apiKey.get() shouldBe "new"
    }

    @Test
    fun `keeps the old key when the new one is rejected`() = runTest {
        listOf(HttpException(401), HttpException(403), IllegalArgumentException()).forEach { error ->
            service.apiKeyError = error

            setApiKey.await("new") shouldBe SetApiKey.Result.Rejected

            preferences.apiKey.get() shouldBe "old"
        }
    }

    @Test
    fun `saves a key that can't be checked`() = runTest {
        service.apiKeyError = IOException()

        setApiKey.await("new") shouldBe SetApiKey.Result.Unchecked

        preferences.apiKey.get() shouldBe "new"
    }
}
