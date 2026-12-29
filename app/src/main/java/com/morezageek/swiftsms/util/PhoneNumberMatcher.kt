package com.morezageek.swiftsms.util

import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import com.morezageek.swiftsms.data.model.ConversationCategory

import java.util.concurrent.ConcurrentHashMap

object PhoneNumberMatcher {

    private val directionalMarksRegex = Regex("[\\u200E\\u200F\\u200C\\u202A-\\u202E\\u2066-\\u2069]")
    private val phoneSeparatorsRegex = Regex("[\\s\\-().]")
    private val variantsCache = ConcurrentHashMap<String, Set<String>>(256)

    data class CompiledFilterRule(
        val rule: FilterRuleEntity,
        val patternVariants: Set<String>
    )

    fun compileRules(rules: List<FilterRuleEntity>): List<CompiledFilterRule> {
        if (rules.isEmpty()) return emptyList()
        // Sort BLOCKED before SPAM once so matching needs only a single pass!
        val blocked = ArrayList<CompiledFilterRule>()
        val spam = ArrayList<CompiledFilterRule>()
        for (r in rules) {
            val variants = canonicalVariants(r.pattern)
            if (variants.isNotEmpty()) {
                val compiled = CompiledFilterRule(r, variants)
                if (r.category == FilterCategory.BLOCKED) blocked.add(compiled) else spam.add(compiled)
            }
        }
        return blocked + spam
    }

    fun findMatchingCompiledRule(address: String, compiledRules: List<CompiledFilterRule>): FilterRuleEntity? {
        if (compiledRules.isEmpty() || address.isBlank()) return null
        val addressVariants = canonicalVariants(address)
        if (addressVariants.isEmpty()) return null
        for (cr in compiledRules) {
            val matched = when (cr.rule.matchType) {
                FilterMatchType.EXACT -> cr.patternVariants.any { p -> addressVariants.contains(p) }
                FilterMatchType.PREFIX -> cr.patternVariants.any { p -> addressVariants.any { a -> a.startsWith(p) } }
                FilterMatchType.CONTAINS -> cr.patternVariants.any { p -> addressVariants.any { a -> a.contains(p) } }
            }
            if (matched) return cr.rule
        }
        return null
    }

    /**
     * Converts Persian (۰-۹) and Arabic-Indic (٠-٩) digits to Latin (0-9).
     */
    fun toLatinDigits(input: String): String {
        if (input.isEmpty()) return input
        var needsConvert = false
        for (ch in input) {
            if (ch in '۰'..'۹' || ch in '٠'..'٩') {
                needsConvert = true
                break
            }
        }
        if (!needsConvert) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Cleans formatting, directional marks, and normalizes digits for comparison.
     */
    fun normalize(raw: String): String {
        val latin = toLatinDigits(raw).replace(directionalMarksRegex, "").trim()
        if (latin.isEmpty()) return ""
        val hasLetters = latin.any { it.isLetter() }
        return if (hasLetters) {
            latin.lowercase()
        } else {
            latin.replace(phoneSeparatorsRegex, "")
        }
    }

    /**
     * Generates normalized comparison variants so +98/0098/98/0 prefixes match consistently
     * for both mobile numbers and short-code service prefixes (سرشماره).
     */
    fun canonicalVariants(raw: String): Set<String> {
        if (raw.isEmpty()) return emptySet()
        variantsCache[raw]?.let { return it }

        val base = normalize(raw)
        if (base.isEmpty()) return emptySet()
        val variants = linkedSetOf(base)

        val digitsOnly = base.removePrefix("+")
        if (digitsOnly.all { it.isDigit() } && digitsOnly.isNotEmpty()) {
            variants.add(digitsOnly)

            val without00 = if (digitsOnly.startsWith("00") && digitsOnly.length > 4) {
                digitsOnly.removePrefix("00")
            } else {
                digitsOnly
            }
            variants.add(without00)

            // Iranian country code equivalence (+98 / 0098 / 98 / 09xx / shortcodes like 982000 -> 2000)
            if (without00.startsWith("98") && without00.length > 4) {
                val national = without00.removePrefix("98")
                variants.add(national)
                if (national.startsWith("9") && national.length >= 9) {
                    variants.add("0$national")
                }
            } else if (without00.startsWith("09") && without00.length >= 10) {
                val international = "98${without00.removePrefix("0")}"
                variants.add(international)
                variants.add("+$international")
            }
        }
        if (variantsCache.size > 4000) {
            variantsCache.clear()
        }
        variantsCache[raw] = variants
        return variants
    }

    fun matchesRule(address: String, rule: FilterRuleEntity): Boolean {
        val patternVariants = canonicalVariants(rule.pattern)
        val addressVariants = canonicalVariants(address)
        if (patternVariants.isEmpty() || addressVariants.isEmpty()) return false

        return when (rule.matchType) {
            FilterMatchType.EXACT -> {
                patternVariants.any { p -> addressVariants.contains(p) }
            }
            FilterMatchType.PREFIX -> {
                patternVariants.any { p -> addressVariants.any { a -> a.startsWith(p) } }
            }
            FilterMatchType.CONTAINS -> {
                patternVariants.any { p -> addressVariants.any { a -> a.contains(p) } }
            }
        }
    }

    /**
     * Evaluates all user filter rules against a sender address.
     * BLOCKED rules always take precedence over SPAM rules.
     */
    fun findMatchingRule(address: String, rules: List<FilterRuleEntity>): FilterRuleEntity? {
        if (rules.isEmpty() || address.isBlank()) return null
        val blockedMatch = rules.firstOrNull {
            it.category == FilterCategory.BLOCKED && matchesRule(address, it)
        }
        if (blockedMatch != null) return blockedMatch

        return rules.firstOrNull {
            it.category == FilterCategory.SPAM && matchesRule(address, it)
        }
    }

    fun classifyAddress(address: String, rules: List<FilterRuleEntity>): ConversationCategory {
        return when (findMatchingRule(address, rules)?.category) {
            FilterCategory.BLOCKED -> ConversationCategory.BLOCKED
            FilterCategory.SPAM -> ConversationCategory.SPAM
            null -> ConversationCategory.INBOX
        }
    }

    /**
     * Suggests a smart prefix (سرشماره) from an address when user taps "Add prefix to Spam/Block".
     * Examples:
     *   "+982000123456" -> "982000"
     *   "50004000123"   -> "5000"
     *   "10008564"      -> "1000"
     *   "09121234567"   -> "09121234567"
     */
    fun extractSuggestedPrefix(address: String): String {
        val norm = normalize(address).removePrefix("+").removePrefix("00")
        if (norm.isEmpty()) return address.trim()
        if (norm.any { it.isLetter() }) return address.trim()

        val knownPrefixes = listOf(
            "982000", "983000", "985000", "981000", "989000", "989999",
            "2000", "3000", "5000", "1000", "9000"
        )
        for (prefix in knownPrefixes) {
            if (norm.startsWith(prefix) && norm.length > prefix.length) {
                return prefix
            }
        }
        return if (norm.length in 7..14 && !norm.startsWith("09") && !norm.startsWith("989")) {
            norm.take(4)
        } else {
            normalize(address)
        }
    }
}
