package tech.mmarca.openvitals.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.domain.preferences.SleepSourcePreferences

/**
 * The preferred sleep source, in the app's preferences file so a backup carries it; its own class
 * so [PreferencesRepository] does not grow. Unset reads as [SleepSourcePreferences.DEFAULT].
 */
@Singleton
class SleepSourceStore internal constructor(
    private val prefs: SharedPreferences,
) : SleepSourcePreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val source = MutableStateFlow(read())

    override val preferredSleepSourceFlow: StateFlow<String> = source.asStateFlow()

    override var preferredSleepSource: String
        get() = source.value
        @Synchronized set(value) {
            prefs.edit { putString(KEY, value.trim().ifEmpty { SleepSourcePreferences.DEFAULT }) }
            source.value = read()
        }

    private fun read(): String =
        prefs.getString(KEY, null)?.trim()?.takeIf { it.isNotEmpty() } ?: SleepSourcePreferences.DEFAULT

    private companion object {
        const val KEY = "preferred_sleep_source"
    }
}
