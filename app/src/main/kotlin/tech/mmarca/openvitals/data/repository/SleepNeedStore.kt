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
import tech.mmarca.openvitals.data.repository.contract.SleepNeedPreferences

/**
 * The sleep need the user states, in the app's preferences file so a backup carries it; its own
 * class so [PreferencesRepository] does not grow. No entry means unset, which is what the
 * estimate and the age band are for.
 */
@Singleton
class SleepNeedStore internal constructor(
    private val prefs: SharedPreferences,
) : SleepNeedPreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val minutes = MutableStateFlow(read())

    override val sleepNeedMinutesFlow: StateFlow<Int?> = minutes.asStateFlow()

    override var sleepNeedMinutes: Int?
        get() = minutes.value
        @Synchronized set(value) {
            prefs.edit {
                if (value == null) {
                    remove(KEY)
                } else {
                    putInt(KEY, value.coerceIn(SleepNeedPreferences.MIN_MINUTES, SleepNeedPreferences.MAX_MINUTES))
                }
            }
            minutes.value = read()
        }

    private fun read(): Int? =
        if (prefs.contains(KEY)) {
            prefs.getInt(KEY, 0).coerceIn(SleepNeedPreferences.MIN_MINUTES, SleepNeedPreferences.MAX_MINUTES)
        } else {
            null
        }

    private companion object {
        const val KEY = "sleep_need_minutes"
    }
}
