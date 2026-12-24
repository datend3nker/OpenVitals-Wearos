package tech.mmarca.openvitals.openwatch

import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.ShadowTrackPoint
import tech.mmarca.healthcalculations.insights.buildShadowReference
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseRouteStatus
import tech.mmarca.healthcalculations.model.ExerciseSegment
import tech.mmarca.healthcalculations.model.ExerciseSessionRecord
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.openlink.OpenLinkShadow

/** How much faster than the earlier workout the user wants to be. */
internal enum class ShadowTargetUnit { PERCENT, SECONDS_PER_KM }

/** Whether [this] can be run against: it has its route here. */
internal val ExerciseData.hasShadowRoute: Boolean
    get() = route.status == ExerciseRouteStatus.DATA && route.points.size >= 2

/**
 * [workout] as the reference of a shadow training, without a target; null when its route cannot carry one. The
 * power column is the running estimate, for a run of someone whose weight is known.
 */
internal fun shadowOf(
    workout: ExerciseData,
    heartRate: List<HeartRateSample>,
    weightKg: Double?,
    zone: ZoneId = ZoneId.systemDefault(),
): OpenLinkShadow? {
    if (!workout.hasShadowRoute) return null
    val reference = buildShadowReference(
        route = workout.route.points.map { ShadowTrackPoint(it.time.toEpochMilli(), it.latitude, it.longitude, it.altitudeMeters) },
        pauses = workout.segments
            .filter { it.segmentType == ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE }
            .map { it.startTime.toEpochMilli()..it.endTime.toEpochMilli() },
        heartRate = heartRate.map { it.time.toEpochMilli() to it.beatsPerMinute.toInt() },
        distanceMeters = workout.totalDistanceMeters,
        runningWeightKg = weightKg?.takeIf { workout.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING },
    ) ?: return null
    return OpenLinkShadow(
        referenceId = workout.id.take(OpenLinkShadow.MAX_ID_CHARS),
        label = workout.startTime.atZone(zone).toLocalDate().toString(),
        durationSeconds = reference.durationSeconds,
        distanceMeters = reference.distanceMeters,
        pointDistanceMeters = reference.pointDistanceMeters,
        pointElapsedSeconds = reference.pointElapsedSeconds,
        pointHeartRateBpm = reference.pointHeartRateBpm,
        pointPowerWatts = reference.pointPowerWatts,
        routeLatMicro = reference.routeLatMicro,
        routeLonMicro = reference.routeLonMicro,
    ).valid()
}

/** [this] with the target [amount] in [unit]; a pace per kilometre becomes seconds over the whole distance. */
internal fun OpenLinkShadow.withTarget(unit: ShadowTargetUnit, amount: Int): OpenLinkShadow {
    if (amount <= 0) return copy(targetImprovementPercent = null, targetImprovementSeconds = null)
    return when (unit) {
        ShadowTargetUnit.PERCENT -> copy(
            targetImprovementPercent = amount.coerceAtMost(OpenLinkShadow.MAX_IMPROVEMENT_PERCENT),
            targetImprovementSeconds = null,
        )
        ShadowTargetUnit.SECONDS_PER_KM -> copy(
            targetImprovementPercent = null,
            targetImprovementSeconds = Math.round(amount.toDouble() * distanceMeters / 1000).toInt()
                .coerceAtMost(minOf(OpenLinkShadow.MAX_IMPROVEMENT_SECONDS, durationSeconds - 1)),
        )
    }
}
