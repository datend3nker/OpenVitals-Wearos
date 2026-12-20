package tech.mmarca.openvitals.features.sleep

import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.splitNightAndNaps

/**
 * The sources of the sessions that make up the day's night (the cluster [dailySleepSummary] merges), each once, in
 * the order the sessions start. The merged night keeps only the first session's source, so a night from two apps
 * would show one badge while the list shows both; the badge shows every source that contributes. A night of one
 * source gives that source, as before.
 */
internal fun sleepNightSources(dailySessions: List<SleepData>): List<String> =
    splitNightAndNaps(dailySessions).night
        .sortedBy { it.startTime }
        .map { it.source }
        .distinct()
