package tachiyomi.domain.release.service

import tachiyomi.domain.release.model.Release

interface ReleaseService {

    /** The latest release, or null when it has no file for this device. */
    suspend fun latest(): Release?
}
