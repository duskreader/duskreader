package mihon.data.phonesync

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.jsonMime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import mihon.domain.phonesync.model.MAX_IMAGE_SIZE
import mihon.domain.phonesync.model.PairingInvite
import mihon.domain.phonesync.model.SyncRecord
import mihon.domain.phonesync.model.toSyncRecord
import mihon.domain.phonesync.model.toWire
import mihon.domain.phonesync.service.PairedPc
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.PhoneSyncService
import mihon.domain.phonesync.service.PullPage
import mihon.domain.phonesync.service.PushResult
import mihon.domain.phonesync.service.RefusedRecord
import mihon.domain.phonesync.service.UnpairedException
import mihon.domain.phonesync.service.WrongCertificateException
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class PhoneSyncServiceImpl(
    appJson: Json,
    private val preferences: PhoneSyncPreferences,
    private val tokenStore: PhoneSyncTokenStore,
) : PhoneSyncService {

    // Every field is sent, so the PC needn't know this app's defaults, and nulls are left out as the PC does
    private val json = Json(appJson) {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    private var client: Pair<String, OkHttpClient>? = null

    override suspend fun getFingerprint(address: String): String = withContext(Dispatchers.IO) {
        val (host, port) = hostAndPort(address)
        val trustManager = CapturingTrustManager()
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
        (context.socketFactory.createSocket() as SSLSocket).use { socket ->
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT.inWholeMilliseconds.toInt())
            socket.soTimeout = CONNECT_TIMEOUT.inWholeMilliseconds.toInt()
            try {
                socket.startHandshake()
            } catch (e: SSLException) {
                // The trust manager refuses every certificate once it noted it
                trustManager.certificate ?: throw e
            }
        }
        trustManager.certificate?.fingerprint() ?: throw IOException("No certificate")
    }

    override suspend fun pair(invite: PairingInvite, deviceName: String): PairedPc {
        val request = PairRequest(invite.code, deviceName, allowUnencrypted = false)
        val body = json.encodeToString(request).toRequestBody(jsonMime)
        val response = send(authorized = false) { post(it.url("pair"), body) }
        val paired = response.use { json.decodeFromString<PairResponse>(it.body.string()) }
        tokenStore.set(paired.token)
        return PairedPc(paired.deviceId.toString())
    }

    override suspend fun unpair() {
        try {
            send { post(it.url("unpair"), EMPTY_BODY) }.close()
        } finally {
            tokenStore.delete()
            client = null
        }
    }

    override suspend fun pull(cursor: Long, clientTime: Long): PullPage {
        val body = json.encodeToString(PullRequest(cursor, clientTime, PULL_LIMIT)).toRequestBody(jsonMime)
        val response = send { post(it.url("pull"), body) }
        val page = response.use { json.decodeFromString<PullResponse>(it.body.string()) }
        return PullPage(
            records = page.records.mapNotNull { it.toSyncRecord() },
            cursor = page.cursor,
            serverTime = page.serverTime,
            more = page.more,
            full = page.full,
        )
    }

    override suspend fun push(records: List<SyncRecord>, clientTime: Long, cursor: Long): PushResult {
        val request = PushRequest(cursor, clientTime, records.map { it.toWire() })
        val body = json.encodeToString(request).toRequestBody(jsonMime)
        val response = send { post(it.url("push"), body) }
        val result = response.use { json.decodeFromString<PushResponse>(it.body.string()) }
        return PushResult(
            cursor = result.cursor,
            serverTime = result.serverTime,
            merged = result.merged.mapNotNull { it.toSyncRecord() },
            refused = result.refused.mapNotNull { refused ->
                records.getOrNull(refused.index)?.let { RefusedRecord(it, refused.reason) }
            },
            needFiles = result.needFiles,
        )
    }

    override suspend fun getMissingImages(sha256s: List<String>): Set<String> {
        if (sha256s.isEmpty()) return emptySet()
        val body = json.encodeToString(MissingImagesRequest(sha256s)).toRequestBody(jsonMime)
        val response = send { post(it.url("images", "missing"), body) }
        return response.use { json.decodeFromString<MissingImagesResponse>(it.body.string()).missing.toSet() }
    }

    override suspend fun uploadImage(sha256: String, bytes: ByteArray) {
        val body = bytes.toRequestBody(OCTET_STREAM)
        send { Request.Builder().url(it.url("images", sha256)).put(body).build() }.close()
    }

    override suspend fun downloadImage(sha256: String): ByteArray {
        val response = send { Request.Builder().url(it.url("images", sha256)).get().build() }
        return response.use {
            val length = it.body.contentLength()
            if (length > MAX_IMAGE_SIZE) throw IOException("Image too large: $length")
            // One byte more than allowed is read, so a larger file sent without its length is told apart
            val source = it.body.source()
            val _ = source.request(MAX_IMAGE_SIZE + 1L)
            val bytes = source.buffer.readByteArray(minOf(source.buffer.size, MAX_IMAGE_SIZE + 1L))
            if (bytes.size > MAX_IMAGE_SIZE) throw IOException("Image too large")
            bytes
        }
    }

    /**
     * Sends the request to the PC's addresses in turn, starting with the one that answered last, and remembers the
     * one that answers.
     */
    private suspend fun send(authorized: Boolean = true, request: (address: String) -> Request): Response {
        val token = if (authorized) tokenStore.get() ?: throw UnpairedException() else null
        val addresses = preferences.addresses.get()
            .sortedByDescending { it == preferences.lastAddress.get() }
        var error: IOException = IOException("No address")
        var wrongCertificate = false
        for (address in addresses) {
            val built = request(address).let { if (token == null) it else it.withToken(token) }
            val response = try {
                withContext(Dispatchers.IO) { getClient().newCall(built).await() }
            } catch (e: IOException) {
                // Another device can have the address by now, so the others are still tried
                if (e.hasCause<PinMismatchException>()) wrongCertificate = true
                error = e
                continue
            }
            preferences.lastAddress.set(address)
            when {
                response.isSuccessful -> return response
                response.code == UNAUTHORIZED && authorized -> {
                    response.close()
                    throw UnpairedException()
                }
                else -> {
                    response.close()
                    throw HttpException(response.code)
                }
            }
        }
        throw if (wrongCertificate) WrongCertificateException() else error
    }

    private fun getClient(): OkHttpClient {
        val fingerprint = preferences.fingerprint.get()
        client?.takeIf { it.first == fingerprint }?.let { return it.second }
        val trustManager = PinnedTrustManager(fingerprint)
        // Not the app's usual client: no cache, no DNS over HTTPS, nothing that would send the token elsewhere
        val newClient = OkHttpClient.Builder()
            .sslSocketFactory(trustManager.socketFactory(), trustManager)
            // The certificate names no address, since the PC's addresses change: the pinned certificate is what counts
            .hostnameVerifier { _, session ->
                val presented = session.peerCertificates.firstOrNull() as? X509Certificate
                presented?.fingerprint().equals(fingerprint, ignoreCase = true)
            }
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(CONNECT_TIMEOUT.toJavaDuration())
            .readTimeout(READ_TIMEOUT.toJavaDuration())
            .writeTimeout(READ_TIMEOUT.toJavaDuration())
            .build()
        client = fingerprint to newClient
        return newClient
    }

    private fun String.url(vararg segments: String): HttpUrl {
        val (host, port) = hostAndPort(this)
        return HttpUrl.Builder()
            .scheme("https")
            .host(host)
            .port(port)
            .addPathSegments(API_PATH)
            .apply { segments.forEach { addPathSegment(it) } }
            .build()
    }

    /** Without the brackets of an IPv6 address. */
    private fun hostAndPort(address: String): Pair<String, Int> {
        val uri = URI("https://$address")
        val host = uri.host.removePrefix("[").removeSuffix("]")
        return host to if (uri.port == -1) PairingInvite.DEFAULT_PORT else uri.port
    }

    private fun post(url: HttpUrl, body: RequestBody): Request = Request.Builder().url(url).post(body).build()

    private fun Request.withToken(token: String): Request = newBuilder().header(
        "Authorization",
        "Bearer $token",
    ).build()

    private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean {
        return generateSequence(this) { it.cause }.any { it is T }
    }

    companion object {
        private const val API_PATH = "api/v1/duskreader/sync"
        private const val PULL_LIMIT = 1000
        private const val UNAUTHORIZED = 401
        private val CONNECT_TIMEOUT = 5.seconds
        private val READ_TIMEOUT = 60.seconds
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)
    }
}
