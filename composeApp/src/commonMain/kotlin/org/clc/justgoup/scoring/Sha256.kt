package org.clc.justgoup.scoring

/** Lowercase hex SHA-256 of [input] encoded as UTF-8, prefixed with `sha256:`. */
internal expect fun sha256Hex(input: String): String
