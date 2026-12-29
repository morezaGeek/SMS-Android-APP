package com.morezageek.swiftsms.util

object TextDirectionHelper {

    /**
     * Returns true if the given SMS text should be rendered Right-to-Left (RTL),
     * such as Persian, Arabic, or Hebrew text, even when the app UI is in English (LTR).
     */
    fun isRtlText(text: String): Boolean {
        if (text.isBlank()) return false

        var rtlLetters = 0
        var ltrLetters = 0
        var firstStrongIsRtl: Boolean? = null

        for (ch in text) {
            val isRtlChar = isRtlScriptChar(ch)
            val isLtrChar = (ch in 'A'..'Z') || (ch in 'a'..'z')
            if (isRtlChar) {
                if (firstStrongIsRtl == null) firstStrongIsRtl = true
                rtlLetters++
            } else if (isLtrChar) {
                if (firstStrongIsRtl == null) firstStrongIsRtl = false
                ltrLetters++
            }
        }

        if (rtlLetters == 0) return false
        if (firstStrongIsRtl == true) return true
        // Even if a Persian SMS starts with an English brand/URL/code, treat as RTL if >= 25% of letters are Persian/Arabic
        val totalLetters = rtlLetters + ltrLetters
        return totalLetters > 0 && (rtlLetters * 4 >= totalLetters)
    }

    private fun isRtlScriptChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0600..0x06FF) || // Arabic & Persian
            (code in 0x0750..0x077F) ||    // Arabic Supplement
            (code in 0x08A0..0x08FF) ||    // Arabic Extended-A
            (code in 0xFB50..0xFDFF) ||    // Arabic Presentation Forms-A
            (code in 0xFE70..0xFEFF) ||    // Arabic Presentation Forms-B
            (code in 0x0590..0x05FF)       // Hebrew
    }
}
