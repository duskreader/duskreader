package mihon.data.phonesync

import mihon.domain.phonesync.model.sha256
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * Trusts exactly the certificate the PC made for itself, by the fingerprint the user compared when pairing. The PC's
 * certificate is self-signed, so no certificate authority can vouch for it, and the fingerprint is what tells it is
 * the paired PC.
 */
internal class PinnedTrustManager(private val fingerprint: String) : X509TrustManager {

    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
        val presented = chain.firstOrNull()?.fingerprint()
        if (!presented.equals(fingerprint, ignoreCase = true)) throw PinMismatchException()
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
        throw CertificateException("No client certificates")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    fun socketFactory(): SSLSocketFactory {
        return SSLContext.getInstance("TLS").apply { init(null, arrayOf(this@PinnedTrustManager), SecureRandom()) }
            .socketFactory
    }
}

/**
 * Notes the certificate the PC presents and refuses it, so the connection ends before anything is sent: its
 * fingerprint is only shown for the user to compare with the one on the PC's page.
 */
internal class CapturingTrustManager : X509TrustManager {

    var certificate: X509Certificate? = null
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
        certificate = chain.firstOrNull()
        throw CertificateException("Only noted for comparing")
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
        throw CertificateException("No client certificates")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

internal class PinMismatchException : CertificateException("Not the paired PC's certificate")

/** The SHA-256 of the certificate, as the PC shows it. */
internal fun X509Certificate.fingerprint(): String = encoded.sha256().uppercase()
