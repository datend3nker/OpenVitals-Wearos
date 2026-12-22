package tech.mmarca.openvitals.data.repository.contract

/**
 * Which series the workout chart shows, kept per kind of workout: what the user picked for runs is what the next run opens with.
 */
interface ActivityChartPreferences {

    /** The series keys chosen for [exerciseType]; null when the user never chose (the chart then picks its default), empty when they hid every one. */
    fun activityChartSeries(exerciseType: Int): Set<String>?

    fun setActivityChartSeries(exerciseType: Int, series: Set<String>)
}
