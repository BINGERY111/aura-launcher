package com.auralauncher.ai.data

import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType

object PinyinMatcher {
    private val format = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    data class PinyinTokens(
        val full: String,
        val initials: String
    )

    fun extract(text: String): PinyinTokens {
        if (text.isBlank()) return PinyinTokens("", "")
        val fullSb = StringBuilder(text.length * 3)
        val initSb = StringBuilder(text.length)
        var prevIsLatin = false

        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF') {
                val py = runCatching {
                    PinyinHelper.toHanyuPinyinStringArray(ch, format)?.firstOrNull()
                }.getOrNull()
                if (!py.isNullOrEmpty()) {
                    fullSb.append(py)
                    initSb.append(py[0])
                } else {
                    fullSb.append(ch.lowercaseChar())
                    initSb.append(ch.lowercaseChar())
                }
                prevIsLatin = false
            } else if (ch.isLetterOrDigit()) {
                val lower = ch.lowercaseChar()
                fullSb.append(lower)
                if (!prevIsLatin) {
                    initSb.append(lower)
                }
                prevIsLatin = true
            } else {
                prevIsLatin = false
            }
        }
        return PinyinTokens(fullSb.toString(), initSb.toString())
    }

    /**
     * Returns match score (> 0 means matched; higher is better).
     * Supports Chinese exact/prefix/substring, full pinyin, pinyin initials (e.g. "wx" -> "微信"),
     * package name substring, and subsequence matching.
     */
    fun score(
        query: String,
        label: String,
        pinyinFull: String,
        pinyinInitials: String,
        packageName: String = ""
    ): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 1

        val lbl = label.lowercase()
        val pkg = packageName.lowercase()

        return when {
            lbl == q -> 1000
            lbl.startsWith(q) -> 900 - (lbl.length - q.length).coerceAtMost(100)
            pinyinInitials == q -> 860
            pinyinFull == q -> 850
            pinyinInitials.startsWith(q) -> 800 - (pinyinInitials.length - q.length).coerceAtMost(80)
            pinyinFull.startsWith(q) -> 760 - (pinyinFull.length - q.length).coerceAtMost(80)
            lbl.contains(q) -> 700
            pinyinInitials.contains(q) -> 620
            pinyinFull.contains(q) -> 560
            pkg.contains(q) && q.length >= 3 -> 420
            isSubsequence(q, lbl) || isSubsequence(q, pinyinFull) -> 300
            else -> 0
        }
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        if (needle.length < 2 || needle.length > haystack.length) return false
        var ni = 0
        for (ch in haystack) {
            if (ch == needle[ni]) {
                ni++
                if (ni == needle.length) return true
            }
        }
        return false
    }

    fun sortBucketLetter(label: String, pinyinInitials: String): Char {
        val first = pinyinInitials.firstOrNull()?.uppercaseChar()
            ?: label.firstOrNull()?.uppercaseChar()
            ?: '#'
        return if (first in 'A'..'Z') first else '#'
    }
}
