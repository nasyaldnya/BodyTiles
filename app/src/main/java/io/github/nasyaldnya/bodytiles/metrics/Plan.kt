package io.github.nasyaldnya.bodytiles.metrics

/** One stretch of a planned workout as it is actually done, with repeats written out. */
data class Block(val step: Step, val seconds: Double)

object Plan {
    private const val MOST = 120

    /**
     * Writes out repeats: Garmin puts "repeat n times, starting from step k" after the steps it repeats.
     * [speed] in metres per second turns distances into time, so that every block shares one scale.
     */
    fun blocks(steps: List<Step>, speed: Double?): List<Block> {
        val out = mutableListOf<Block>()
        val starts = IntArray(steps.size)
        steps.forEachIndexed { i, step ->
            starts[i] = out.size
            if (step.ends?.startsWith("REPEAT") == true) {
                val from = step.amount?.toInt()?.takeIf { it in 0 until i } ?: return@forEachIndexed
                val times = step.zone?.toInt()?.takeIf { step.ends == "REPEAT_UNTIL_STEPS_CMPLT" } ?: return@forEachIndexed
                val round = out.subList(starts[from], out.size).toList()
                repeat(times - 1) { if (out.size + round.size <= MOST) out += round }
            } else out += Block(step, seconds(step, speed))
        }
        return out
    }

    private fun seconds(step: Step, speed: Double?): Double {
        val amount = step.amount?.takeIf { it > 0 }
        val aim = step.low?.takeIf { step.target == "SPEED" && it > 0 } ?: speed?.takeIf { it > 0 } ?: 2.5
        return when {
            amount == null -> OPEN
            step.ends == "TIME" -> amount
            step.ends == "DISTANCE" -> amount / aim
            step.ends == "REPS" -> amount * 3
            else -> OPEN
        }
    }

    /** Steps without a length get a plain five minutes. */
    private const val OPEN = 300.0
}
