package com.example.data.model

object AppIdentity {
    const val OFFICIAL_NAME = "Indian AI Organisation"
    const val SHORT_NAME = "IAIO"
    const val CREATOR_NAME = "SHIVANSHU"

    const val CREATOR_ANSWER_HI =
        "मुझे SHIVANSHU ने बनाया है। मैं Indian AI Organisation (IAIO) का AI Assistant हूँ।"
    const val CREATOR_ANSWER_EN =
        "I was created by SHIVANSHU. I am the AI assistant of Indian AI Organisation (IAIO)."

    private val devanagariRegex = Regex("[\\u0900-\\u097F]")

    private val englishSelfRefs = listOf(
        "you", "your", "yourself", "this app", "the app", "this ai", "the ai",
        "this assistant", "this chatbot", "iaio", "indian ai organisation"
    )

    private val englishCreatorKeywords = listOf(
        "created", "create", "made", "make", "developer", "developed",
        "develop", "creator", "built", "build", "founded", "founder",
        "invented", "owner", "programmed", "designed"
    )

    private val hindiSelfRefs = listOf(
        "तुम्हें", "तुमको", "तुम", "तुम्हारा", "तुम्हारी", "तुम्हारे",
        "आपको", "आपका", "आपकी", "आपके", "आप",
        "इसे", "इस ऐप", "tumhe", "tumko", "tumhara", "tumhari",
        "aapko", "aapka", "aapki", "iaio", "indian ai organisation"
    )

    private val hindiCreatorKeywords = listOf(
        "बनाया", "बनाने", "निर्माता", "निर्मित", "रचयिता", "डेवलपर", "विकास",
        "banaya", "banane", "nirmata", "developer", "creator", "kisne"
    )

    private val hinglishMarkers = listOf(
        "tumhe", "tumko", "tumhara", "tumhari", "aapko", "aapka", "aapki",
        "kisne", "kaun", "kon", "banaya", "banane", "nirmata", "hai"
    )

    fun matchCreatorQuestion(rawQuery: String): String? {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase()
        val hasDevanagari = devanagariRegex.containsMatchIn(trimmed)

        if (hasDevanagari) {
            val hasHindiRef = hindiSelfRefs.any { lower.contains(it) }
            val hasHindiCreatorWord = hindiCreatorKeywords.any { lower.contains(it) }
            val hasWhoWord = lower.contains("किसने") || lower.contains("कौन") || lower.contains("किस")
            if (hasHindiRef && (hasHindiCreatorWord || hasWhoWord)) {
                return CREATOR_ANSWER_HI
            }
        }

        val hasHinglishSelfRef = hindiSelfRefs.any { containsWordOrPhrase(lower, it) }
        val hasHinglishCreator = hindiCreatorKeywords.any { containsWordOrPhrase(lower, it) }
        val isHinglish = hinglishMarkers.any { containsWordOrPhrase(lower, it) }
        if (hasHinglishSelfRef && hasHinglishCreator && isHinglish) {
            return CREATOR_ANSWER_HI
        }

        val hasEnglishSelfRef = englishSelfRefs.any { containsWordOrPhrase(lower, it) }
        val hasEnglishCreator = englishCreatorKeywords.any { containsWordOrPhrase(lower, it) }
        val isQuestionAboutCreator = lower.contains("who") || lower.contains("whose") || lower.contains("name")
        if (hasEnglishSelfRef && hasEnglishCreator && isQuestionAboutCreator) {
            return CREATOR_ANSWER_EN
        }

        return null
    }

    private fun containsWordOrPhrase(text: String, target: String): Boolean {
        if (devanagariRegex.containsMatchIn(target)) {
            return text.contains(target)
        }
        val escaped = Regex.escape(target)
        return Regex("(^|\\W)$escaped(\\W|$)").containsMatchIn(text)
    }
}
