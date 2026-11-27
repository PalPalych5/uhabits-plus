/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import kotlin.math.min

/**
 * Fast, offline, zero-dependency relevance search engine shared by vector icons and Emoji.
 *
 * Features:
 * - Case-insensitive matching with Russian `ё` -> `е` normalization.
 * - Multi-word AND queries with per-token relevance scoring.
 * - Lightweight Russian & English word-form/stem matching.
 * - Bounded Damerau-Levenshtein typo tolerance that is automatically suppressed when
 *   strong exact, prefix, or semantic matches exist (preventing result pollution).
 */
internal object IconSearchEngine {

    private const val STRONG_MATCH_THRESHOLD = 300

    private val NEGATION_QUERY_TOKENS = setOf(
        "не", "без", "отказ", "бросить", "no", "without", "quit", "stop"
    )

    private val PROHIBITION_DOC_TOKENS = setOf(
        "не", "без", "отказ", "бросить", "запрет", "трезвость", "самоконтроль", "тишина",
        "no", "off", "quit", "free", "sober", "abstain", "detox", "dnd", "mute"
    )

    data class SearchDocument<T>(
        val item: T,
        val primaryPhrases: List<String>,
        val primaryTokens: List<String>,
        val primaryStems: List<String>,
        val synonymTokens: List<String>,
        val synonymStems: List<String>,
        val keywordTokens: List<String>,
        val keywordStems: List<String>,
        val exactSymbol: String? = null
    )

    fun <T> buildDocument(
        item: T,
        labelRu: String,
        labelEn: String,
        synonyms: List<String>,
        keywords: List<String>,
        exactSymbol: String? = null
    ): SearchDocument<T> {
        val phrases = listOf(labelRu, labelEn)
            .map { normalizePhrase(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        val pTokens = (tokenize(labelRu) + tokenize(labelEn)).distinct()
        val sTokens = synonyms.flatMap { tokenize(it) }.distinct()
        val kTokens = keywords.flatMap { tokenize(it) }.distinct()

        return SearchDocument(
            item = item,
            primaryPhrases = phrases,
            primaryTokens = pTokens,
            primaryStems = pTokens.map { stem(it) }.distinct(),
            synonymTokens = sTokens,
            synonymStems = sTokens.map { stem(it) }.distinct(),
            keywordTokens = kTokens,
            keywordStems = kTokens.map { stem(it) }.distinct(),
            exactSymbol = exactSymbol
        )
    }

    fun <T> search(query: String, documents: List<SearchDocument<T>>): List<T> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return documents.map { it.item }

        val normalizedPhrase = normalizePhrase(trimmed)
        val queryTokens = tokenize(trimmed)

        if (queryTokens.isEmpty()) {
            // Symbol-only query (e.g. an emoji character)
            return documents
                .filter { it.exactSymbol != null && it.exactSymbol == trimmed }
                .map { it.item }
        }

        val queryStems = queryTokens.map { stem(it) }
        val hasNegationIntent = queryTokens.size >= 2 && queryTokens.any { it in NEGATION_QUERY_TOKENS }
        val scored = ArrayList<ScoredMatch<T>>(32)
        var hasStrongMatch = false

        for (index in documents.indices) {
            val doc = documents[index]
            val match = scoreDocument(
                doc = doc,
                rawQuery = trimmed,
                normalizedPhrase = normalizedPhrase,
                queryTokens = queryTokens,
                queryStems = queryStems,
                requireAllTokens = true,
                hasNegationIntent = hasNegationIntent
            )
            if (match != null) {
                if (match.isStrong) hasStrongMatch = true
                scored.add(ScoredMatch(doc.item, match.score, match.isStrong, index))
            }
        }

        // Graceful multi-word fallback: if a natural habit name (e.g. "пить 2 литра воды")
        // has no strict all-token match, match on strong content tokens without fuzzy pollution.
        if (scored.isEmpty() && queryTokens.size >= 2) {
            for (index in documents.indices) {
                val doc = documents[index]
                val match = scoreDocument(
                    doc = doc,
                    rawQuery = trimmed,
                    normalizedPhrase = normalizedPhrase,
                    queryTokens = queryTokens,
                    queryStems = queryStems,
                    requireAllTokens = false,
                    hasNegationIntent = hasNegationIntent
                )
                if (match != null && match.isStrong) {
                    hasStrongMatch = true
                    scored.add(ScoredMatch(doc.item, match.score, true, index))
                }
            }
        }

        val filtered = if (hasStrongMatch) {
            scored.filter { it.isStrong }
        } else {
            scored
        }

        return filtered
            .sortedWith(compareByDescending<ScoredMatch<T>> { it.score }.thenBy { it.order })
            .map { it.item }
    }

    private data class DocScore(val score: Int, val isStrong: Boolean)
    private data class ScoredMatch<T>(val item: T, val score: Int, val isStrong: Boolean, val order: Int)

    private fun <T> scoreDocument(
        doc: SearchDocument<T>,
        rawQuery: String,
        normalizedPhrase: String,
        queryTokens: List<String>,
        queryStems: List<String>,
        requireAllTokens: Boolean,
        hasNegationIntent: Boolean
    ): DocScore? {
        if (doc.exactSymbol != null && doc.exactSymbol == rawQuery) {
            return DocScore(score = 1200, isStrong = true)
        }

        var totalScore = 0
        var matchedTokens = 0
        var strongMatches = 0

        if (normalizedPhrase.isNotEmpty() && doc.primaryPhrases.any { it == normalizedPhrase }) {
            totalScore += 250
        }

        for (i in queryTokens.indices) {
            val q = queryTokens[i]
            val qStem = queryStems[i]
            val tokenScore = scoreToken(doc, q, qStem)
            if (tokenScore <= 0) {
                if (requireAllTokens) return null
                continue
            }
            matchedTokens++
            if (tokenScore >= STRONG_MATCH_THRESHOLD) {
                strongMatches++
            }
            totalScore += tokenScore
        }

        if (matchedTokens == 0) return null
        if (!requireAllTokens && strongMatches == 0) return null
        // Reward matching more tokens in multi-word fallback
        if (!requireAllTokens) {
            totalScore += matchedTokens * 300
        }

        // Negation-aware scoring: boost icons with explicit prohibition semantics for the
        // matched object, and demote bare positive-object icons when negation is requested.
        if (hasNegationIntent) {
            val docHasProhibition = doc.primaryTokens.any { it in PROHIBITION_DOC_TOKENS } ||
                doc.synonymTokens.any { it in PROHIBITION_DOC_TOKENS }
            if (docHasProhibition) {
                totalScore += 600
            } else {
                totalScore -= 400
            }
        }

        val isStrong = if (requireAllTokens) strongMatches == queryTokens.size else strongMatches > 0
        return DocScore(score = totalScore, isStrong = isStrong)
    }

    private fun <T> scoreToken(doc: SearchDocument<T>, q: String, qStem: String): Int {
        // Tier 1: Exact matches
        if (doc.primaryTokens.any { it == q }) return 950
        if (doc.synonymTokens.any { it == q }) return 820

        // Tier 1b: Prefix matches on primary & synonyms
        if (q.length >= 2) {
            if (doc.primaryTokens.any { it.startsWith(q) }) return 720
            if (doc.synonymTokens.any { it.startsWith(q) }) return 640
        }

        // Tier 2: Keyword exact & prefix matches
        if (doc.keywordTokens.any { it == q }) return 540
        if (q.length >= 2 && doc.keywordTokens.any { it.startsWith(q) }) return 450

        // Tier 2b: Stem / word-form matches.
        // Exact stem match for stems >= 3 chars; prefix-on-stem ONLY for stems >= 5 chars
        // so short 3-4 char stems (e.g. "курить" -> "кур") never match unrelated words ("курица", "курсы").
        if (q.length >= 3 && qStem.length >= 3) {
            val allowStemPrefix = qStem.length >= 5
            if (doc.primaryStems.any { it == qStem || (allowStemPrefix && (it.startsWith(qStem) || (qStem.startsWith(it) && it.length >= 5))) }) {
                return 430
            }
            if (doc.synonymStems.any { it == qStem || (allowStemPrefix && (it.startsWith(qStem) || (qStem.startsWith(it) && it.length >= 5))) }) {
                return 380
            }
            if (doc.keywordStems.any { it == qStem || (allowStemPrefix && it.startsWith(qStem)) }) {
                return 320
            }
        }

        // Tier 3: Bounded typo tolerance (Damerau-Levenshtein) on primary & synonyms only
        if (q.length >= 4) {
            val maxDist = if (q.length >= 7) 2 else 1
            val bestPrimary = bestFuzzyDistance(q, doc.primaryTokens, maxDist)
            if (bestPrimary != null) {
                return if (bestPrimary == 1) 200 else 150
            }
            val bestSynonym = bestFuzzyDistance(q, doc.synonymTokens, maxDist)
            if (bestSynonym != null) {
                return if (bestSynonym == 1) 170 else 120
            }
        }

        return 0
    }

    private fun bestFuzzyDistance(query: String, candidates: List<String>, maxDist: Int): Int? {
        var best: Int? = null
        for (candidate in candidates) {
            if (candidate.length < 3) continue
            val lenDiff = kotlin.math.abs(candidate.length - query.length)
            if (lenDiff > maxDist) continue
            // Require first character match for short 4-char tokens to avoid false positives
            if (query.length <= 4 && candidate[0] != query[0]) continue
            val dist = damerauLevenshtein(query, candidate, maxDist)
            if (dist <= maxDist && (best == null || dist < best)) {
                best = dist
                if (best == 1) return 1
            }
        }
        return best
    }

    internal fun normalizePhrase(text: String): String {
        return tokenize(text).joinToString(" ")
    }

    internal fun tokenize(text: String): List<String> {
        val sb = StringBuilder(text.length)
        val tokens = ArrayList<String>(4)
        for (ch in text) {
            val lowered = ch.lowercaseChar()
            val norm = if (lowered == 'ё') 'е' else lowered
            if (norm.isLetterOrDigit()) {
                sb.append(norm)
            } else if (sb.isNotEmpty()) {
                tokens.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) {
            tokens.add(sb.toString())
        }
        return tokens
    }

    private val RU_SUFFIXES = listOf(
        "овать", "евать", "ться", "ами", "ями", "ого", "его", "ому", "ему",
        "ыми", "ими", "ать", "ять", "ить", "еть", "ия", "ие", "ий", "ый",
        "ой", "ая", "ое", "ые", "ов", "ев", "ей", "ам", "ям", "ах", "ях",
        "ом", "ем", "ую", "юю", "а", "я", "у", "ю", "ы", "и", "е", "о", "ь"
    )

    private val EN_SUFFIXES = listOf("ing", "ies", "es", "ed", "s")

    internal fun stem(token: String): String {
        if (token.length <= 3) return token
        val isCyrillic = token[0] in '\u0400'..'\u04FF'
        val suffixes = if (isCyrillic) RU_SUFFIXES else EN_SUFFIXES
        for (suffix in suffixes) {
            if (token.length - suffix.length >= 3 && token.endsWith(suffix)) {
                return token.substring(0, token.length - suffix.length)
            }
        }
        return token
    }

    internal fun damerauLevenshtein(a: String, b: String, maxDist: Int): Int {
        val n = a.length
        val m = b.length
        if (kotlin.math.abs(n - m) > maxDist) return maxDist + 1
        if (a == b) return 0

        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j

        for (i in 1..n) {
            var rowMin = maxDist + 1
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, d[i - 2][j - 2] + 1)
                }
                d[i][j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDist) return maxDist + 1
        }
        return d[n][m]
    }
}
