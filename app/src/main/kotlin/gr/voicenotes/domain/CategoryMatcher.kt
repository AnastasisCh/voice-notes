package gr.voicenotes.domain

/**
 * Chooses a category by meaning. Each category is known by its name, its description and the
 * latest notes that the person saved in it. All vectors have length 1.
 */
object CategoryMatcher {
    /** First guesses. The scores that the app can show are there to tune them with real notes. */
    const val MIN_SCORE = 0.30f
    const val MIN_LEAD = 0.015f
    const val EXAMPLES = 50
    private const val NEAREST = 3

    class Profile(val categoryId: Long, val anchors: List<FloatArray>, val examples: List<FloatArray>)
    data class Score(val categoryId: Long, val value: Float)

    fun anchorTexts(c: Category): List<String> =
        if (c.description.isBlank()) listOf(c.name) else listOf(c.name, c.description, "${c.name}: ${c.description}")

    fun rank(note: FloatArray, profiles: List<Profile>): List<Score> = profiles.map { p ->
        val anchor = p.anchors.maxOfOrNull { dot(note, it) } ?: -1f
        // The mean of the nearest few, so that one odd note cannot decide for a whole category.
        val near = p.examples.map { dot(note, it) }.sortedDescending().take(NEAREST)
        val example = if (near.isEmpty()) -1f else near.average().toFloat()
        Score(p.categoryId, maxOf(anchor, example))
    }.sortedByDescending { it.value }

    /** Null when nothing is close enough, or when two categories are too close to call. */
    fun pick(ranked: List<Score>): Long? {
        val best = ranked.firstOrNull() ?: return null
        val lead = if (ranked.size > 1) best.value - ranked[1].value else Float.MAX_VALUE
        return best.categoryId.takeIf { best.value >= MIN_SCORE && lead >= MIN_LEAD }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return -1f
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }
}
