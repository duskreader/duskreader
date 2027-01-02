package mihon.domain.phonesync.model

import kotlinx.serialization.Serializable

/** How the last round went, for the Phone sync settings. */
@Serializable
data class PhoneSyncResult(
    val finishedAt: Long,
    val error: Error? = null,
    val received: Int = 0,
    val sent: Int = 0,
    val imagesReceived: Int = 0,
    val imagesSent: Int = 0,
    /** Received images that weren't a valid image, or not the file that was asked for. */
    val imagesRejected: Int = 0,
    /** Images whose file comes with a round on Wi-Fi. */
    val imagesWaiting: Int = 0,
    /** Progress that waits until the chapters of its entry are there. */
    val progressWaiting: Int = 0,
) {
    enum class Error {
        /** None of the PC's addresses answered. */
        NotReachable,

        /** The PC no longer knows this phone, so it was unpaired. */
        Unpaired,

        /** The PC isn't the one that was paired: its certificate changed. */
        WrongCertificate,
        Failed,
    }
}
