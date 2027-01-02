package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.phonesync.repository.PhoneSyncRepository
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.isPaired

/** Version 1.7.0 never sent a paired PC what was on the phone before pairing, so the next round does. */
@Inject
@ContributesIntoSet(AppScope::class)
class PhoneSyncFirstRoundMigration(
    private val preferences: PhoneSyncPreferences,
    private val repository: PhoneSyncRepository,
) : Migration {
    override val version: Float = 10f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        if (preferences.isPaired) repository.noteEverything()
        return true
    }
}
