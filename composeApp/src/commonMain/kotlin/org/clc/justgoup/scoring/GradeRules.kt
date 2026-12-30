package org.clc.justgoup.scoring

/**
 * Internal grade lookup rules used by progression: bounds, system aliases, and repeat difficulty.
 * Reference grades define a stable ladder; supplementary grades must not alter their neighbors.
 */
internal class GradeRules(referenceGrades: Map<String, Grade>, additionalGrades: List<Grade>) {
    val grades: Map<String, Grade> = run {
        val loaded = LinkedHashMap(referenceGrades)
        additionalGrades.forEach { grade ->
            require(grade.category == "bouldering") { "Additional grade must be bouldering: ${grade.lookupKey}" }
            require(grade.lookupKey == "${grade.systemKey}-${grade.grade}") { "Invalid additional key: ${grade.lookupKey}" }
            require(listOf(grade.betaLower, grade.betaMid, grade.betaUpper).all { it.isFinite() } &&
                grade.betaLower <= grade.betaMid && grade.betaMid <= grade.betaUpper) {
                "Invalid additional interval: ${grade.lookupKey}"
            }
            require(!loaded.containsKey(grade.lookupKey)) {
                "Additional grade replaces existing grade: ${grade.lookupKey}"
            }
            loaded[grade.lookupKey] = grade
        }
        loaded
    }

    val supplementaryGradeKeys: Set<String> = (grades.keys - referenceGrades.keys).toSet()
    private val bouldering = grades.values.filter { it.category == "bouldering" }
        .also { require(it.isNotEmpty()) { "Dataset contains no bouldering grades" } }
    val thetaMin: Double = bouldering.minOf { it.betaLower }
    val thetaMax: Double = bouldering.maxOf { it.betaUpper }

    private val boundsByGrade: Map<String, GradeBounds> = run {
        // Added grades must not change the neighbors used to bound reference grades.
        val original = referenceGrades.values.filter { it.category == "bouldering" }
        val standardBounds = original.groupBy { it.systemKey }.values.flatMap { rows ->
            val ladder = rows.map { it.betaMid }.distinct().sorted()
            rows.map { row ->
                val index = ladder.binarySearch(row.betaMid)
                row.lookupKey to GradeBounds(
                    ladder.getOrNull(index - 1) ?: thetaMin,
                    ladder.getOrNull(index + 1) ?: thetaMax,
                    thetaMin,
                    thetaMax,
                )
            }
        }.toMap()
        val supplementaryBounds = bouldering.filter { it.lookupKey !in referenceGrades }.associate { grade ->
            val ladder = original.filter { it.systemKey == grade.systemKey }
                .map { it.betaMid }.distinct().sorted()
            val previous = ladder.lastOrNull { it < grade.betaMid }
            val next = ladder.firstOrNull { it > grade.betaMid }
            require(previous != null && next != null) {
                "Supplementary grade ${grade.lookupKey} must be between standard grade midpoints"
            }
            grade.lookupKey to GradeBounds(previous, next, thetaMin, thetaMax)
        }
        standardBounds + supplementaryBounds
    }

    private val systemAliases: Map<String, String> = buildMap {
        grades.values.forEach { grade ->
            for (name in listOf(grade.systemKey, grade.system)) {
                val alias = name.lowercase()
                val previous = put(alias, grade.systemKey)
                require(previous == null || previous == grade.systemKey) { "Ambiguous system: $name" }
            }
        }
    }

    // Use fixed reference predecessors for standard grades. Supplementary grades use the
    // extended ladder; repeating the lowest grade leaves its difficulty unchanged.
    // Rewards and rating bounds always use the recorded grade, not this effective beta.
    private val repeatBetaByGrade: Map<String, Double> = run {
        fun predecessors(rows: Collection<Grade>): Map<String, Double> = rows.groupBy { it.systemKey }
            .values.flatMap { systemGrades ->
                val ladder = systemGrades.sortedBy { it.betaMid }
                ladder.mapIndexed { index, grade ->
                    grade.lookupKey to ladder[maxOf(0, index - 1)].betaMid
                }
            }.toMap()
        val standard = predecessors(referenceGrades.values.filter { it.category == "bouldering" })
        if (supplementaryGradeKeys.isEmpty()) standard
        else standard + predecessors(bouldering).filterKeys { it in supplementaryGradeKeys }
    }

    fun boundsFor(grade: Grade): GradeBounds = boundsByGrade.getValue(grade.lookupKey)

    fun predictionBeta(grade: Grade, repeat: Boolean): Double =
        if (repeat) repeatBetaByGrade.getValue(grade.lookupKey) else grade.betaMid

    fun resolve(input: AttemptInput): Grade {
        val system = systemAliases[input.system.trim().lowercase()]
            ?: throw IllegalArgumentException("Unknown system: ${input.system}")
        // Grades may contain '-' or '+': never split the composite key.
        val grade = grades["$system-${input.grade.trim()}"]
            ?: throw IllegalArgumentException("Unknown grade: $system-${input.grade}")
        require(grade.category == "bouldering") { "Only bouldering is supported: ${grade.lookupKey}" }
        return grade
    }
}
