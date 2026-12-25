package tech.mmarca.openvitals.features.dashboard

import tech.mmarca.openvitals.domain.dashboard.DashboardGridColumns
import tech.mmarca.openvitals.domain.model.DashboardMetric

enum class DashboardWidgetId {
    STEPS,
    DISTANCE,
    CALORIES_OUT,
    ACTIVE_CALORIES,
    FLOORS,
    ELEVATION,
    WHEELCHAIR_PUSHES,
    WORKOUT,
    SLEEP,
    BODY_ENERGY,
    HYDRATION,
    CALORIES_IN,
    PROTEIN,
    CARBS,
    FAT,
    CAFFEINE,
    WEIGHT,
    HEIGHT,
    BMI,
    FFMI,
    BODY_FAT,
    LEAN_MASS,
    BMR,
    BONE_MASS,
    BODY_WATER_MASS,
    AVG_HEART_RATE,
    RESTING_HEART_RATE,
    HRV,
    BLOOD_PRESSURE,
    SPO2,
    VO2_MAX,
    RESPIRATORY_RATE,
    BODY_TEMPERATURE,
    BLOOD_GLUCOSE,
    SKIN_TEMPERATURE,
    WEEKLY_CARDIO_LOAD,
    CARDIO_LOAD,
    MINDFULNESS,
    CYCLE,

    /** The way into medical records. Static: it reads nothing. */
    MEDICAL_RECORDS,

    /** The app's own diet and fasting planner. */
    PLANNER,

    /** The watch OpenWatch syncs, through OpenLink. Device state, not a metric. */
    OPENWATCH,

    /** The medications the user tracks: today's doses and the next one. The app's own data, not Health Connect's. */
    MEDICATIONS,

    /** Today's physiological stress estimate, worked out from the heart signals the day already loads. Opens the stress details. */
    STRESS,
}

const val DashboardWidgetGridColumns = DashboardGridColumns
const val DashboardFixedWidgetRows = 2
const val DashboardCarouselWidgetRows = 3

val DefaultDashboardWidgetIds: List<DashboardWidgetId> = listOf(
    DashboardWidgetId.STEPS,
    DashboardWidgetId.WEEKLY_CARDIO_LOAD,
    // First after the hero rings: it is the tile the user taps to sync.
    DashboardWidgetId.OPENWATCH,
    DashboardWidgetId.DISTANCE,
    DashboardWidgetId.CALORIES_OUT,
    DashboardWidgetId.ACTIVE_CALORIES,
    DashboardWidgetId.FLOORS,
    DashboardWidgetId.ELEVATION,
    DashboardWidgetId.WHEELCHAIR_PUSHES,
    DashboardWidgetId.WORKOUT,
    DashboardWidgetId.SLEEP,
    DashboardWidgetId.BODY_ENERGY,
    DashboardWidgetId.STRESS,
    DashboardWidgetId.HYDRATION,
    DashboardWidgetId.CALORIES_IN,
    DashboardWidgetId.PROTEIN,
    DashboardWidgetId.CARBS,
    DashboardWidgetId.FAT,
    DashboardWidgetId.CAFFEINE,
    DashboardWidgetId.WEIGHT,
    DashboardWidgetId.HEIGHT,
    DashboardWidgetId.BMI,
    DashboardWidgetId.FFMI,
    DashboardWidgetId.BODY_FAT,
    DashboardWidgetId.LEAN_MASS,
    DashboardWidgetId.BMR,
    DashboardWidgetId.BONE_MASS,
    DashboardWidgetId.BODY_WATER_MASS,
    DashboardWidgetId.AVG_HEART_RATE,
    DashboardWidgetId.RESTING_HEART_RATE,
    DashboardWidgetId.HRV,
    DashboardWidgetId.BLOOD_PRESSURE,
    DashboardWidgetId.SPO2,
    DashboardWidgetId.VO2_MAX,
    DashboardWidgetId.RESPIRATORY_RATE,
    DashboardWidgetId.BODY_TEMPERATURE,
    DashboardWidgetId.MINDFULNESS,
    DashboardWidgetId.CYCLE,
    DashboardWidgetId.MEDICATIONS,
    DashboardWidgetId.PLANNER,
    DashboardWidgetId.MEDICAL_RECORDS,
)

fun customizableDashboardWidgetIds(widgetIds: List<DashboardWidgetId>): List<DashboardWidgetId> =
    widgetIds.distinct()

/**
 * Every id that existed before known ids were recorded, so the ids added
 * alongside read as new. Nothing is added here later.
 */
private val WidgetIdsKnownBeforeTracking: Set<String> =
    (DashboardWidgetId.entries - DashboardWidgetId.MEDICAL_RECORDS - DashboardWidgetId.OPENWATCH - DashboardWidgetId.MEDICATIONS - DashboardWidgetId.STRESS - DashboardWidgetId.PLANNER)
        .mapTo(mutableSetOf()) { it.name } + "WATCH"

/**
 * The saved layout with any never-offered widget appended. The known-ids
 * set tells a deliberate removal from a widget added by an update.
 * Persists both lists when something was added.
 */
fun dashboardWidgetIdsWithNewOnesAppended(
    storedIds: List<String>?,
    knownIds: Set<String>?,
    /** A null order leaves the saved arrangement untouched. */
    persist: (order: List<String>?, known: Set<String>) -> Unit,
): List<DashboardWidgetId> {
    val allIds = DashboardWidgetId.entries.map { it.name }.toSet()
    val recordKnown = { order: List<String>? -> if (knownIds != allIds) persist(order, allIds) }
    // No saved order follows the default. Record the baseline but write no
    // order: an empty one reads as "removed everything".
    if (storedIds == null) {
        recordKnown(null)
        return DefaultDashboardWidgetIds
    }
    val fresh = DashboardWidgetId.entries
        .filterNot { it.name in (knownIds ?: WidgetIdsKnownBeforeTracking) }
    if (fresh.isEmpty()) {
        recordKnown(null)
        return dashboardWidgetIdsFromStored(storedIds)
    }
    val appended = insertByDefaultOrder(storedIds, fresh)
    persist(appended, allIds)
    return dashboardWidgetIdsFromStored(appended)
}

/** Places each new id where the default order puts it relative to the kept widgets. */
private fun insertByDefaultOrder(
    stored: List<String>,
    fresh: List<DashboardWidgetId>,
): List<String> {
    val defaultIndex = DefaultDashboardWidgetIds
        .withIndex()
        .associate { (index, id) -> id.name to index }
    val positionOf = { name: String -> defaultIndex[name] ?: Int.MAX_VALUE }
    val result = stored.toMutableList()
    fresh.sortedBy { positionOf(it.name) }
        // Already in the layout: trust the order over the known-ids set.
        .filterNot { it.name in stored }
        .forEach { id ->
        val target = positionOf(id.name)
        // After the last kept widget that precedes it, so an unlisted id sorts last.
        result.add(result.indexOfLast { positionOf(it) < target } + 1, id.name)
    }
    return result
}

fun dashboardWidgetIdsFromStored(storedIds: List<String>?): List<DashboardWidgetId> {
    if (storedIds == null) return DefaultDashboardWidgetIds
    if (storedIds.isEmpty()) return emptyList()

    val parsedIds = storedIds
        .mapNotNull { storedId ->
            runCatching { DashboardWidgetId.valueOf(storedId) }.getOrNull()
        }
        .let(::customizableDashboardWidgetIds)

    return parsedIds.ifEmpty { DefaultDashboardWidgetIds }
}

/**
 * Whether the provider can serve this widget's metric. BODY_ENERGY follows
 * heart rate. A widget with no metric is never gated.
 */
internal fun DashboardWidgetId.isSupportedBy(supportedMetrics: Set<DashboardMetric>): Boolean =
    when (this) {
        DashboardWidgetId.BODY_ENERGY -> DashboardMetric.AVG_HEART_RATE in supportedMetrics
        DashboardWidgetId.STRESS -> StressTileMetrics.any { it in supportedMetrics }
        else -> toDashboardMetricOrNull()?.let { it in supportedMetrics } ?: true
    }

fun DashboardWidgetId.toDashboardMetricOrNull(): DashboardMetric? = when (this) {
    DashboardWidgetId.STEPS -> DashboardMetric.STEPS
    DashboardWidgetId.DISTANCE -> DashboardMetric.DISTANCE
    DashboardWidgetId.CALORIES_OUT -> DashboardMetric.CALORIES_OUT
    DashboardWidgetId.ACTIVE_CALORIES -> DashboardMetric.ACTIVE_CALORIES
    DashboardWidgetId.FLOORS -> DashboardMetric.FLOORS
    DashboardWidgetId.ELEVATION -> DashboardMetric.ELEVATION
    DashboardWidgetId.WHEELCHAIR_PUSHES -> DashboardMetric.WHEELCHAIR_PUSHES
    DashboardWidgetId.WORKOUT -> DashboardMetric.WORKOUT
    DashboardWidgetId.SLEEP -> DashboardMetric.SLEEP
    DashboardWidgetId.BODY_ENERGY -> null
    // Several metrics feed it, so it has none of its own: see [dashboardMetricsNeeded].
    DashboardWidgetId.STRESS -> null
    DashboardWidgetId.HYDRATION -> DashboardMetric.HYDRATION
    DashboardWidgetId.CALORIES_IN -> DashboardMetric.CALORIES_IN
    DashboardWidgetId.PROTEIN -> DashboardMetric.PROTEIN
    DashboardWidgetId.CARBS -> DashboardMetric.CARBS
    DashboardWidgetId.FAT -> DashboardMetric.FAT
    DashboardWidgetId.CAFFEINE -> DashboardMetric.CAFFEINE
    DashboardWidgetId.WEIGHT -> DashboardMetric.WEIGHT
    DashboardWidgetId.HEIGHT -> DashboardMetric.HEIGHT
    DashboardWidgetId.BMI -> DashboardMetric.BMI
    DashboardWidgetId.FFMI -> DashboardMetric.FFMI
    DashboardWidgetId.BODY_FAT -> DashboardMetric.BODY_FAT
    DashboardWidgetId.LEAN_MASS -> DashboardMetric.LEAN_MASS
    DashboardWidgetId.BMR -> DashboardMetric.BMR
    DashboardWidgetId.BONE_MASS -> DashboardMetric.BONE_MASS
    DashboardWidgetId.BODY_WATER_MASS -> DashboardMetric.BODY_WATER_MASS
    DashboardWidgetId.AVG_HEART_RATE -> DashboardMetric.AVG_HEART_RATE
    DashboardWidgetId.RESTING_HEART_RATE -> DashboardMetric.RESTING_HEART_RATE
    DashboardWidgetId.HRV -> DashboardMetric.HRV
    DashboardWidgetId.BLOOD_PRESSURE -> DashboardMetric.BLOOD_PRESSURE
    DashboardWidgetId.SPO2 -> DashboardMetric.SPO2
    DashboardWidgetId.VO2_MAX -> DashboardMetric.VO2_MAX
    DashboardWidgetId.RESPIRATORY_RATE -> DashboardMetric.RESPIRATORY_RATE
    DashboardWidgetId.BODY_TEMPERATURE -> DashboardMetric.BODY_TEMPERATURE
    DashboardWidgetId.BLOOD_GLUCOSE -> DashboardMetric.BLOOD_GLUCOSE
    DashboardWidgetId.SKIN_TEMPERATURE -> DashboardMetric.SKIN_TEMPERATURE
    DashboardWidgetId.WEEKLY_CARDIO_LOAD -> DashboardMetric.WEEKLY_CARDIO_LOAD
    DashboardWidgetId.CARDIO_LOAD -> DashboardMetric.WEEKLY_CARDIO_LOAD
    DashboardWidgetId.MINDFULNESS -> DashboardMetric.MINDFULNESS
    DashboardWidgetId.CYCLE -> DashboardMetric.CYCLE
    // The medical records entry, the OpenWatch tile and the app's own medications and planner, never gated by the provider.
    DashboardWidgetId.MEDICAL_RECORDS, DashboardWidgetId.OPENWATCH, DashboardWidgetId.MEDICATIONS, DashboardWidgetId.PLANNER -> null
}

/**
 * What the stress estimate reads, the same signals the stress details read it from, so the tile
 * and the screen it opens agree. Hydration is in because the estimate weighs it for someone who logs it.
 */
internal val StressTileMetrics: Set<DashboardMetric> = setOf(
    DashboardMetric.HRV,
    DashboardMetric.RESTING_HEART_RATE,
    DashboardMetric.AVG_HEART_RATE,
    DashboardMetric.SLEEP,
    DashboardMetric.WORKOUT,
    DashboardMetric.WEEKLY_CARDIO_LOAD,
    DashboardMetric.INTENSITY_MINUTES,
    DashboardMetric.BODY_TEMPERATURE,
    DashboardMetric.SKIN_TEMPERATURE,
    DashboardMetric.HYDRATION,
    DashboardMetric.CALORIES_IN,
    DashboardMetric.PROTEIN,
    DashboardMetric.CARBS,
    DashboardMetric.FAT,
    DashboardMetric.MINDFULNESS,
)

/** Every metric the widget needs loaded: its own, or for a derived tile the ones it derives from. */
internal fun DashboardWidgetId.dashboardMetricsNeeded(): Collection<DashboardMetric> =
    if (this == DashboardWidgetId.STRESS) StressTileMetrics else listOfNotNull(toDashboardMetricOrNull())
