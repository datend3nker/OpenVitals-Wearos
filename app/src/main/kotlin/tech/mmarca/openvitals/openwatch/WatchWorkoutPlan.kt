package tech.mmarca.openvitals.openwatch

import kotlin.math.roundToInt

/**
 * A plan for a workout the watch records, typed as text and sent as OpenLink's goal (`steps:d2000:d3000p240-299:d2000`):
 * steps separated by commas, semicolons or lines, each a distance (`2km`, `500m`) or a time (`10min`, `90s`) and,
 * after `@`, a pace to hold: `4:xx` is 4:00 to 4:59 a kilometre, `4:15-4:45` a range, `4:30` that pace within ten
 * seconds. `2x(3km@4:xx, 2km)` repeats what is in the brackets. The watch takes up to [MAX_STEPS] steps.
 */
internal object WatchWorkoutPlan {
    sealed interface Parsed {
        data object Empty : Parsed
        data object Invalid : Parsed
        data class Plan(val goal: String) : Parsed
    }

    const val MAX_STEPS = 20
    private const val MAX_METRES = 999_999
    private const val MAX_SECONDS = 86_400
    private const val MIN_PACE = 100
    private const val MAX_PACE = 999
    private const val EXACT_PACE_MARGIN = 10

    private data class Step(val byDistance: Boolean, val amount: Int, val pace: IntRange?) {
        val token: String get() = (if (byDistance) "d" else "t") + amount + (pace?.let { "p${it.first}-${it.last}" } ?: "")
    }

    fun parse(text: String): Parsed {
        val source = text.lowercase().replace('×', 'x').replace('\n', ',').filterNot { it.isWhitespace() }
        if (source.all { it == ',' || it == ';' }) return Parsed.Empty
        val reader = Reader(source)
        val steps = reader.list(depth = 0)
        if (steps == null || reader.i != source.length || steps.isEmpty() || steps.size > MAX_STEPS) return Parsed.Invalid
        return Parsed.Plan("steps:" + steps.joinToString(":") { it.token })
    }

    private class Reader(val s: String) {
        var i = 0

        private fun peek(): Char? = s.getOrNull(i)

        private fun digits(): String? {
            val start = i
            while (peek()?.isDigit() == true) i++
            return s.substring(start, i).takeIf { it.isNotEmpty() }
        }

        /** Items up to a closing bracket or the end, which it leaves unread; null for anything it cannot read. */
        fun list(depth: Int): List<Step>? {
            val out = mutableListOf<Step>()
            while (true) {
                while (peek() == ',' || peek() == ';') i++
                if (peek() == null || peek() == ')') return out
                out += item(depth) ?: return null
                if (out.size > MAX_STEPS) return null
                if (peek() != null && peek() != ',' && peek() != ';' && peek() != ')') return null
            }
        }

        private fun item(depth: Int): List<Step>? {
            val start = i
            val times = digits()?.toIntOrNull()
            if (times != null && peek() == 'x' && s.getOrNull(i + 1) == '(') {
                i += 2
                if (depth >= 2 || times !in 1..MAX_STEPS) return null
                val inner = list(depth + 1) ?: return null
                if (peek() != ')' || inner.isEmpty()) return null
                i++
                return List(times) { inner }.flatten()
            }
            i = start
            return step()?.let { listOf(it) }
        }

        private fun step(): Step? {
            val whole = digits() ?: return null
            var number = whole
            if (peek() == '.') {
                i++
                number += "." + (digits() ?: return null)
            }
            val value = number.toDoubleOrNull() ?: return null
            val rest = s.substring(i)
            val (byDistance, amount) = when {
                rest.startsWith("km") -> { i += 2; true to (value * 1000).roundToInt() }
                rest.startsWith("min") -> { i += 3; false to (value * 60).roundToInt() }
                rest.startsWith("m") -> { i += 1; true to value.roundToInt() }
                rest.startsWith("s") -> { i += 1; false to value.roundToInt() }
                else -> return null
            }
            if (amount !in 1..(if (byDistance) MAX_METRES else MAX_SECONDS)) return null
            var pace: IntRange? = null
            if (peek() == '@') {
                i++
                pace = pace() ?: return null
            }
            return Step(byDistance, amount, pace)
        }

        /** Seconds a kilometre: `4:xx`, `4:15-4:45` or `4:30`. */
        private fun pace(): IntRange? {
            val start = i
            val minutes = digits()?.toIntOrNull()
            if (minutes != null && s.startsWith(":xx", i)) {
                i += 3
                return (minutes * 60..minutes * 60 + 59).takeIf { it.first >= MIN_PACE && it.last <= MAX_PACE }
            }
            i = start
            val first = time() ?: return null
            val range = if (peek() == '-') {
                i++
                val second = time() ?: return null
                minOf(first, second)..maxOf(first, second)
            } else {
                first - EXACT_PACE_MARGIN..first + EXACT_PACE_MARGIN
            }
            return range.takeIf { it.first >= MIN_PACE && it.last <= MAX_PACE }
        }

        /** A time as `m:ss`, in seconds. */
        private fun time(): Int? {
            val minutes = digits()?.toIntOrNull() ?: return null
            if (peek() != ':') return null
            i++
            val ss = s.substring(i, minOf(i + 2, s.length)).takeIf { it.length == 2 && it.all(Char::isDigit) } ?: return null
            i += 2
            return ss.toInt().takeIf { it < 60 }?.let { minutes * 60 + it }
        }
    }
}
