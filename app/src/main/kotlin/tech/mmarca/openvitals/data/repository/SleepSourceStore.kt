package tech.mmarca.openvitals.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import tech.mmarca.openvitals.domain.preferences.SleepSourceChoice
import tech.mmarca.openvitals.domain.preferences.SleepSourcePreferences

/**
 * The preferred sleep source, in the app's preferences file so a backup carries it; its own class
 * so [PreferencesRepository] does not grow. Unset reads as [SleepSourcePreferences.DEFAULT].
 */
@Singleton
class SleepSourceStore internal constructor(
    private val prefs: SharedPreferences,
    private val today: () -> LocalDate = { LocalDate.now() },
) : SleepSourcePreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val source = MutableStateFlow(read())

    override val preferredSleepSourceFlow: StateFlow<String> = source.asStateFlow()

    private val revision = MutableStateFlow(0)

    override val choiceChanges: Flow<Unit> = revision.map { }

    override var preferredSleepSource: String
        get() = source.value
        @Synchronized set(value) {
            prefs.edit { putString(KEY, value.trim().ifEmpty { SleepSourcePreferences.DEFAULT }) }
            source.value = read()
            revision.value++
        }

    override fun nightSource(date: LocalDate): String? = readNights()[date]

    @Synchronized
    override fun setNightSource(date: LocalDate, key: String?) {
        val cutoff = today().minusDays(KEEP_DAYS)
        val next = readNights().filterKeys { it >= cutoff && it != date }.toMutableMap()
        if (key != null && date >= cutoff) next[date] = key
        prefs.edit { putString(NIGHTS_KEY, next.entries.joinToString(";") { (d, k) -> "$d=$k" }) }
        source.value = read()
        revision.value++
    }

    override fun choice(): SleepSourceChoice = SleepSourceChoice(source.value, readNights())

    private fun readNights(): Map<LocalDate, String> =
        prefs.getString(NIGHTS_KEY, null).orEmpty().split(';').mapNotNull { entry ->
            val (date, key) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { LocalDate.parse(date) }.getOrNull()?.let { it to key }
        }.toMap()

    private fun read(): String =
        prefs.getString(KEY, null)?.trim()?.takeIf { it.isNotEmpty() } ?: SleepSourcePreferences.DEFAULT

    private companion object {
        const val KEY = "preferred_sleep_source"
        const val NIGHTS_KEY = "preferred_sleep_source_nights"
        const val KEEP_DAYS = 366L
    }
}
