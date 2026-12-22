package tech.mmarca.openvitals.data.repository

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.data.repository.contract.ActivityChartPreferences

/** In a preference file of its own: [PreferencesRepository] is at its size ceiling. */
@Singleton
class ActivityChartPreferencesRepository @Inject constructor(
    @ApplicationContext context: Context,
) : ActivityChartPreferences {
    private val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    override fun activityChartSeries(exerciseType: Int): Set<String>? =
        prefs.getString(KEY_SERIES_PREFIX + exerciseType, null)?.split(',')?.filter { it.isNotEmpty() }?.toSet()

    override fun setActivityChartSeries(exerciseType: Int, series: Set<String>) {
        prefs.edit { putString(KEY_SERIES_PREFIX + exerciseType, series.sorted().joinToString(",")) }
    }

    companion object {
        const val PREFS_FILE = "openvitals_activity_chart_preferences"
        private const val KEY_SERIES_PREFIX = "activity_chart_series_"
    }
}
