package tech.mmarca.openvitals.data.repository

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietOverrides
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.openvitals.domain.model.ActiveFast
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings

internal fun encodePlannerSettings(settings: PlannerSettings): String = JSONObject().apply {
    settings.answers?.let { put("answers", encodeAnswers(it)) }
    settings.goal?.let { put("goal", it.name) }
    put("activity", settings.activity.name)
    put(
        "overrides",
        JSONObject().apply { settings.overrides.forEach { (goal, value) -> put(goal.name, encodeOverrides(value)) } },
    )
    put("fasting", encodeFasting(settings.fasting))
    settings.activeFast?.let {
        put("activeFast", JSONObject().put("start", it.start.toEpochMilli()).put("target", it.target.toMinutes()))
    }
    put(
        "history",
        JSONArray().apply {
            settings.history.forEach {
                put(
                    JSONObject()
                        .put("start", it.start.toEpochMilli())
                        .put("end", it.end.toEpochMilli())
                        .put("target", it.target.toMinutes()),
                )
            }
        },
    )
    put("fastingAllowed", settings.fastingAllowed)
    put("watchStopped", settings.watchStopped)
    settings.skipWindowsBefore?.let { put("skipWindowsBefore", it.toEpochMilli()) }
    settings.fastClosedAt?.let { put("fastClosedAt", it.toEpochMilli()) }
    settings.planChangedAt?.let { put("planChangedAt", it.toEpochMilli()) }
    put("watchEvents", JSONArray(settings.appliedWatchEvents))
    settings.planStartedOn?.let { put("planStartedOn", it.toEpochDay()) }
}.toString()

/** Nothing stored, or a file that cannot be read, is a planner not yet set up. */
internal fun decodePlannerSettings(text: String?): PlannerSettings {
    if (text == null) return PlannerSettings()
    return try {
        decode(JSONObject(text))
    } catch (_: JSONException) {
        PlannerSettings()
    }
}

private fun decode(json: JSONObject): PlannerSettings {
    val overrides = json.optJSONObject("overrides")
    val active = json.optJSONObject("activeFast")
    val history = json.optJSONArray("history")
    val events = json.optJSONArray("watchEvents")
    return PlannerSettings(
        answers = json.optJSONObject("answers")?.let(::decodeAnswers),
        goal = enumOrNull<DietGoal>(json.optString("goal")),
        activity = enumOrNull<ActivityLevel>(json.optString("activity")) ?: ActivityLevel.SEDENTARY,
        overrides = DietGoal.entries.mapNotNull { goal ->
            overrides?.optJSONObject(goal.name)?.let { goal to decodeOverrides(it) }
        }.toMap(),
        fasting = json.optJSONObject("fasting")?.let(::decodeFasting) ?: FastingSettings(),
        activeFast = active?.let {
            ActiveFast(Instant.ofEpochMilli(it.getLong("start")), Duration.ofMinutes(it.getLong("target")))
        },
        history = List(history?.length() ?: 0) { index ->
            val record = history!!.getJSONObject(index)
            FastRecord(
                Instant.ofEpochMilli(record.getLong("start")),
                Instant.ofEpochMilli(record.getLong("end")),
                Duration.ofMinutes(record.getLong("target")),
            )
        },
        fastingAllowed = json.optBoolean("fastingAllowed"),
        watchStopped = json.optBoolean("watchStopped"),
        skipWindowsBefore = if (json.has("skipWindowsBefore")) {
            Instant.ofEpochMilli(json.getLong("skipWindowsBefore"))
        } else {
            null
        },
        fastClosedAt = if (json.has("fastClosedAt")) {
            Instant.ofEpochMilli(json.getLong("fastClosedAt"))
        } else {
            null
        },
        planChangedAt = if (json.has("planChangedAt")) {
            Instant.ofEpochMilli(json.getLong("planChangedAt"))
        } else {
            null
        },
        appliedWatchEvents = List(events?.length() ?: 0) { events!!.getString(it) },
        planStartedOn = if (json.has("planStartedOn")) LocalDate.ofEpochDay(json.getLong("planStartedOn")) else null,
    )
}

private fun encodeAnswers(answers: PlannerHealthAnswers) = JSONObject()
    .put("pregnant", answers.pregnant)
    .put("breastfeeding", answers.breastfeeding)
    .put("eatingDisorderHistory", answers.eatingDisorderHistory)
    .put("type1Diabetes", answers.type1Diabetes)
    .put("insulinOrSulfonylurea", answers.insulinOrSulfonylurea)

/** A missing answer throws: half a questionnaire is none. */
private fun decodeAnswers(json: JSONObject) = PlannerHealthAnswers(
    pregnant = json.getBoolean("pregnant"),
    breastfeeding = json.getBoolean("breastfeeding"),
    eatingDisorderHistory = json.getBoolean("eatingDisorderHistory"),
    type1Diabetes = json.getBoolean("type1Diabetes"),
    insulinOrSulfonylurea = json.getBoolean("insulinOrSulfonylurea"),
)

private fun encodeOverrides(value: DietOverrides) = JSONObject().apply {
    value.energyKcal?.let { put("energy", it) }
    value.proteinGrams?.let { put("protein", it) }
    value.fibreGrams?.let { put("fibre", it) }
    value.weeklyRatePercent?.let { put("rate", it) }
}

private fun decodeOverrides(json: JSONObject) = DietOverrides(
    energyKcal = json.doubleOrNull("energy"),
    proteinGrams = json.doubleOrNull("protein"),
    fibreGrams = json.doubleOrNull("fibre"),
    weeklyRatePercent = json.doubleOrNull("rate"),
)

private fun encodeFasting(fasting: FastingSettings) = JSONObject()
    .put("kind", fasting.kind.name)
    .put("eatingStart", fasting.eatingStart.toString())
    .put("eatingEnd", fasting.eatingEnd.toString())
    .put("lowDays", JSONArray(fasting.lowDays.map { it.name }))
    .put("reminders", fasting.remindersEnabled)
    .put(
        "dayTimes",
        JSONObject().apply {
            fasting.dayTimes.forEach { (day, times) ->
                put(day.name, JSONArray(listOf(times.start.toString(), times.end.toString())))
            }
        },
    )

private fun decodeFasting(json: JSONObject): FastingSettings {
    val defaults = FastingSettings()
    val days = json.optJSONArray("lowDays")
    return FastingSettings(
        kind = enumOrNull<FastingKind>(json.optString("kind")) ?: FastingKind.NONE,
        eatingStart = timeOrNull(json.optString("eatingStart")) ?: defaults.eatingStart,
        eatingEnd = timeOrNull(json.optString("eatingEnd")) ?: defaults.eatingEnd,
        lowDays = days
            ?.let { array -> List(array.length()) { enumOrNull<DayOfWeek>(array.getString(it)) } }
            ?.filterNotNull()
            ?.toSet()
            ?: defaults.lowDays,
        remindersEnabled = json.optBoolean("reminders"),
        dayTimes = decodeDayTimes(json.optJSONObject("dayTimes")),
    )
}

private fun decodeDayTimes(json: JSONObject?): Map<DayOfWeek, FastingPlan.EatingTimes> =
    DayOfWeek.entries.mapNotNull { day ->
        val times = json?.optJSONArray(day.name) ?: return@mapNotNull null
        val start = timeOrNull(times.optString(0)) ?: return@mapNotNull null
        val end = timeOrNull(times.optString(1)) ?: return@mapNotNull null
        day to FastingPlan.EatingTimes(start, end)
    }.toMap()

private fun timeOrNull(text: String): LocalTime? = runCatching { LocalTime.parse(text) }.getOrNull()

private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }

private fun JSONObject.doubleOrNull(key: String): Double? =
    if (has(key)) optDouble(key).takeIf { it.isFinite() } else null
