package org.clc.justgoup.scoring

/** Immutable reference-grade table shared by scoring models. */
class GradeCatalog private constructor(val grades: Map<String, Grade>) {
    companion object {
        /** Read the reference CSV from its text content (for example a bundled resource). */
        fun fromCsv(text: String): GradeCatalog {
            val rows = parseCsv(text.removePrefix("\uFEFF"))
            require(rows.size > 1) { "Empty grade dataset" }
            val header = rows.first().map { it.trim() }
            require(header.distinct().size == header.size) { "Duplicate CSV column" }
            val required = listOf("lookup_key", "system", "system_key", "grade", "category",
                "beta_lower", "beta_mid", "beta_upper")
            require(header.containsAll(required)) { "Missing columns: ${required - header.toSet()}" }
            val columns = header.withIndex().associate { it.value to it.index }
            val grades = rows.drop(1).mapIndexed { index, row ->
                require(row.size == header.size) { "CSV record ${index + 2}: wrong field count" }
                fun field(name: String) = row[columns.getValue(name)].trim().also {
                    require(it.isNotEmpty()) { "CSV record ${index + 2}: empty $name" }
                }
                Grade(field("lookup_key"), field("system"), field("system_key"), field("grade"),
                    field("category"), field("beta_lower").toDouble(),
                    field("beta_mid").toDouble(), field("beta_upper").toDouble())
            }
            return fromGrades(grades)
        }

        /** Accept preloaded grades (for example from application assets or a database). */
        fun fromGrades(grades: Iterable<Grade>): GradeCatalog {
            val loaded = LinkedHashMap<String, Grade>()
            for (grade in grades) {
                require(grade.lookupKey.isNotBlank() && grade.system.isNotBlank() &&
                    grade.systemKey.isNotBlank() && grade.grade.isNotBlank() && grade.category.isNotBlank()) {
                    "Grade fields must not be blank: ${grade.lookupKey}"
                }
                require(grade.lookupKey == "${grade.systemKey}-${grade.grade}") {
                    "Invalid key: ${grade.lookupKey}"
                }
                require(listOf(grade.betaLower, grade.betaMid, grade.betaUpper).all { it.isFinite() }) {
                    "Nonfinite interval: ${grade.lookupKey}"
                }
                require(grade.betaLower <= grade.betaMid && grade.betaMid <= grade.betaUpper) {
                    "Unordered interval: ${grade.lookupKey}"
                }
                require(!loaded.containsKey(grade.lookupKey)) {
                    "Duplicate key: ${grade.lookupKey}"
                }
                loaded[grade.lookupKey] = grade
            }
            require(loaded.isNotEmpty()) { "Empty grade dataset" }
            return GradeCatalog(loaded)
        }
    }
}

// CSV with quoted commas/newlines, doubled quotes, CRLF and trailing empty fields; no dependency.
private fun parseCsv(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var closed = false
    var i = 0
    fun endField() { row.add(field.toString()); field.setLength(0); closed = false }
    fun endRow() { endField(); if (row.any { it.isNotEmpty() }) rows.add(row.toList()); row.clear() }
    while (i < text.length) {
        val c = text[i++]
        if (quoted) {
            if (c == '"') {
                if (i < text.length && text[i] == '"') { field.append('"'); i++ }
                else { quoted = false; closed = true }
            } else field.append(c)
        } else when (c) {
            ',' -> endField()
            '\n', '\r' -> { endRow(); if (c == '\r' && i < text.length && text[i] == '\n') i++ }
            '"' -> { require(field.isEmpty() && !closed) { "Malformed CSV quote" }; quoted = true }
            else -> { require(!closed) { "Unexpected character after CSV quote" }; field.append(c) }
        }
    }
    require(!quoted) { "Unterminated CSV quote" }
    if (field.isNotEmpty() || row.isNotEmpty() || closed) endRow()
    return rows
}
