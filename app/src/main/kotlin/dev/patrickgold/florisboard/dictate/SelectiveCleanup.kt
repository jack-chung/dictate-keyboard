/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

internal object SelectiveCleanup {
    private val cue = Regex("""(?<![\p{L}\p{M}\p{N}_&&[^\p{IsHan}]])i\s+mean(?![\p{L}\p{M}\p{N}_&&[^\p{IsHan}]])""", RegexOption.IGNORE_CASE)
    private val quotes = Regex("""["“”‘「」『』]|(?<![a-zA-Z])['’]|['’](?![a-zA-Z])""")
    private val alternatives = listOf(
        "monday|tuesday|wednesday|thursday|friday|saturday|sunday",
        "january|february|march|april|may|june|july|august|september|october|november|december",
        "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve",
        "red|blue|green|yellow|black|white|orange|purple|pink|brown",
    ).map { Regex("""\b($it)\b""", RegexOption.IGNORE_CASE) } +
        listOf(Regex("(星期|禮拜|周)[一二三四五六日天]"), Regex("""(?<!\S)\d+(?![\p{L}\p{N}_.])"""))

    private fun hasHan(text: String) = text.codePoints().anyMatch {
        Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN
    }

    fun needsCleanup(text: String) = hasHan(text) || cue.containsMatchIn(text)

    fun validated(original: String, candidate: String): String {
        val result = candidate.trim()
        if (result.isEmpty() || result == original) return original
        val mixed = hasHan(original)
        if (mixed && closeTranscript(original, result)) return result

        // Removing a cue is safe only for a single, adjacent pair of comparable alternatives.
        val match = cue.findAll(original).singleOrNull() ?: return original
        if (quotes.containsMatchIn(original)) return original
        val before = original.substring(0, match.range.first).trimEnd(' ', ',', '，', '—', '-')
        val after = original.substring(match.range.last + 1).trimStart(' ', ',', '，', '—', '-')
        for (pattern in alternatives) {
            val old = pattern.findAll(before).lastOrNull() ?: continue
            if (old.range.last != before.lastIndex) continue
            val replacement = pattern.find(after) ?: continue
            if (replacement.range.first != 0 || replacement.value.equals(old.value, ignoreCase = true)) continue
            val expected = before.take(old.range.first) + after
            if (result == expected || (mixed && closeTranscript(expected, result))) return result
            if (!mixed && result.trimEnd('.', '?', '!').equals(expected.trimEnd('.', '?', '!'), ignoreCase = true)) {
                return expected
            }
        }
        return original
    }

    // Permit punctuation and spacing at Han boundaries without flattening English terms or decimals.
    private fun content(text: String) = text.filterIndexed { index, char ->
        // Whitespace near a decimal separator must not make a numeric change invisible either.
        if (char in ".,，" && text.getOrNull(index + 1)?.isDigit() == true) return@filterIndexed true
        val atHan = text.getOrNull(index - 1)?.isHan() == true || text.getOrNull(index + 1)?.isHan() == true
        !(atHan && (char.isWhitespace() || char in "，。！？、；：,.?!") ||
            index == text.lastIndex && char in "。！？.?!")
    }

    private fun Char.isHan() = Character.UnicodeScript.of(code) == Character.UnicodeScript.HAN

    private fun closeTranscript(expected: String, result: String): Boolean {
        val source = content(expected)
        val output = content(result)
        if (source.length != output.length) return false
        val budget = ((source.count { it.isHan() } + 1) / 3).coerceAtMost(12)
        val protectedChars = "零〇一二兩两三四五六七八九十百千萬万億亿唔冇沒没無无不未咪莫勿別别非否"
        var changes = 0
        for (i in source.indices) {
            val a = source[i]
            val b = output[i]
            if (a == b) continue
            if (!a.isHan() || !b.isHan() || a in protectedChars || b in protectedChars || changes >= budget) return false
            changes++
        }
        return true
    }
}
