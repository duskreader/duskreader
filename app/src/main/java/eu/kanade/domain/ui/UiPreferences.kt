package eu.kanade.domain.ui

import android.text.format.DateFormat
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.TimeFormat
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.isDynamicColorAvailable
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

@Inject
@SingleIn(AppScope::class)
class UiPreferences(
    preferenceStore: PreferenceStore,
) {

    val portraitStyle = preferenceStore.getEnum("portrait_style", PortraitStyle.Cropped)
    val characterGrid = preferenceStore.getBoolean("character_grid", true)
    val chapterGrid = preferenceStore.getBoolean("chapter_grid", false)
    val sceneGrid = preferenceStore.getBoolean("scene_grid", false)
    val savedGrid = preferenceStore.getBoolean("saved_grid", false)

    val bookmarkSort = preferenceStore.getEnum("bookmark_sort", BookmarkSort.LastRead)
    val bookmarksOldestFirst = preferenceStore.getBoolean("bookmarks_oldest_first", false)

    /** The entry that was last opened in Bookmarks. */
    val lastBookmarksEntry = preferenceStore.getLong(Preference.appStateKey("last_bookmarks_entry"), 0)

    val themeMode: Preference<ThemeMode> = preferenceStore.getEnum("pref_theme_mode_key", ThemeMode.SYSTEM)

    val appTheme: Preference<AppTheme> = preferenceStore.getEnum(
        "pref_app_theme",
        if (DeviceUtil.isDynamicColorAvailable) {
            AppTheme.MONET
        } else {
            AppTheme.DEFAULT
        },
    )

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_dark_amoled_key", false)

    val relativeTime: Preference<Boolean> = preferenceStore.getBoolean("relative_time_v2", true)

    val dateFormat: Preference<String> = preferenceStore.getString("app_date_format", "")

    val timeFormat: Preference<TimeFormat> = preferenceStore.getEnum("app_time_format", TimeFormat.FOLLOW_LANGUAGE)

    val tabletUiMode: Preference<TabletUiMode> = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    /** The part of the width the start pane of the entry screen takes in tablet UI, or 0 for the default. */
    val mangaStartPaneFraction: Preference<Float> = preferenceStore.getFloat("manga_start_pane_fraction", 0f)

    val imagesInDescription: Preference<Boolean> = preferenceStore.getBoolean("pref_render_images_description", true)

    companion object {
        fun dateFormat(format: String, locale: Locale): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
            else -> DateTimeFormatter.ofPattern(format, locale)
        }

        fun timeFormat(timeFormat: TimeFormat, locale: Locale, is24HourSystem: Boolean): DateTimeFormatter {
            if (timeFormat == TimeFormat.FOLLOW_LANGUAGE) {
                return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            }

            val use24Hours = uses24Hours(timeFormat, locale, is24HourSystem)
            val skeleton = if (use24Hours) "Hm" else "hm"
            val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
            return try {
                DateTimeFormatter.ofPattern(pattern, locale)
            } catch (e: IllegalArgumentException) {
                val fallbackPattern = if (use24Hours) "HH:mm" else "h:mm a"
                logcat(LogPriority.ERROR, e) {
                    "Failed to apply best pattern ('$pattern'), falling back to '$fallbackPattern'"
                }
                DateTimeFormatter.ofPattern(fallbackPattern, locale)
            }
        }

        fun uses24Hours(timeFormat: TimeFormat, locale: Locale, is24HourSystem: Boolean): Boolean = when (timeFormat) {
            TimeFormat.FOLLOW_LANGUAGE -> {
                val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
                    null,
                    FormatStyle.SHORT,
                    IsoChronology.INSTANCE,
                    locale,
                )
                'H' in pattern || 'k' in pattern
            }

            TimeFormat.FOLLOW_SYSTEM -> is24HourSystem
            TimeFormat.HOURS_24 -> true
            TimeFormat.HOURS_12 -> false
        }

        fun dateTimeFormat(
            dateFormat: String,
            timeFormat: TimeFormat,
            locale: Locale,
            is24HourSystem: Boolean,
        ): DateTimeFormatter {
            return DateTimeFormatterBuilder()
                .append(dateFormat(dateFormat, locale))
                .appendLiteral(' ')
                .append(timeFormat(timeFormat, locale, is24HourSystem))
                .toFormatter(locale)
        }
    }
}

enum class PortraitStyle { Cropped, Circle, Square, Full }

enum class BookmarkSort(val titleRes: StringResource) {
    LastRead(MR.strings.action_sort_last_read),
    Title(MR.strings.action_sort_alpha),
    Count(MR.strings.saved_sort_count),
}
