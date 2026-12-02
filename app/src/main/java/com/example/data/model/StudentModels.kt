package com.example.data.model

enum class StudyLanguage(
    val code: String,
    val labelEn: String,
    val labelHi: String,
    val shortBadge: String
) {
    BILINGUAL(
        code = "bilingual",
        labelEn = "Hindi + English",
        labelHi = "हिन्दी + English",
        shortBadge = "HI / EN"
    ),
    HINDI(
        code = "hindi",
        labelEn = "Hindi (हिन्दी)",
        labelHi = "हिन्दी माध्यम",
        shortBadge = "हिन्दी"
    ),
    ENGLISH(
        code = "english",
        labelEn = "English",
        labelHi = "English Medium",
        shortBadge = "EN"
    );

    companion object {
        fun fromCode(code: String): StudyLanguage =
            entries.firstOrNull { it.code == code } ?: BILINGUAL
    }
}

enum class EducationBoard(
    val code: String,
    val displayName: String,
    val hindiName: String
) {
    UP_BOARD(
        code = "UP_BOARD",
        displayName = "UP Board",
        hindiName = "यूपी बोर्ड (UPMSP)"
    ),
    CBSE_NCERT(
        code = "CBSE_NCERT",
        displayName = "CBSE / NCERT",
        hindiName = "CBSE / NCERT"
    ),
    ALL_BOARDS(
        code = "ALL_BOARDS",
        displayName = "All Indian Boards",
        hindiName = "सभी भारतीय बोर्ड"
    );

    companion object {
        fun fromCode(code: String): EducationBoard =
            entries.firstOrNull { it.code == code } ?: UP_BOARD
    }
}

data class StudentProfile(
    val classLevel: Int = 10,
    val board: EducationBoard = EducationBoard.UP_BOARD,
    val language: StudyLanguage = StudyLanguage.BILINGUAL
) {
    fun shortLabel(): String = "Class $classLevel • ${board.displayName}"
}

data class StarterPrompt(
    val id: String,
    val subjectTag: String,
    val title: String,
    val prompt: String
)

object EducationalCurator {

    fun classStageLabel(classLevel: Int, language: StudyLanguage): String {
        val isHindi = language == StudyLanguage.HINDI
        return when (classLevel) {
            in 1..5 -> if (isHindi) "प्राथमिक स्तर (कक्षा 1–5)" else "Primary (Class 1–5)"
            in 6..8 -> if (isHindi) "उच्च प्राथमिक (कक्षा 6–8)" else "Middle School (Class 6–8)"
            in 9..10 -> if (isHindi) "हाईस्कूल (कक्षा 9–10)" else "High School (Class 9–10)"
            else -> if (isHindi) "इंटरमीडिएट (कक्षा 11–12)" else "Intermediate (Class 11–12)"
        }
    }

    fun getStarterPrompts(profile: StudentProfile): List<StarterPrompt> {
        val cls = profile.classLevel
        val boardName = profile.board.displayName
        val preferHindi = profile.language == StudyLanguage.HINDI

        return when (cls) {
            in 1..5 -> if (preferHindi) {
                listOf(
                    StarterPrompt(
                        id = "p1",
                        subjectTag = "गणित • कक्षा $cls",
                        title = "भिन्न (Fractions) आसान उदाहरणों से समझें",
                        prompt = "कक्षा $cls ($boardName) के लिए भिन्न (Fractions) क्या होते हैं? रोज़मर्रा के आसान उदाहरणों और 3 अभ्यास प्रश्नों के साथ समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "p2",
                        subjectTag = "हिन्दी व्याकरण",
                        title = "संज्ञा और सर्वनाम के भेद",
                        prompt = "कक्षा $cls के अनुसार संज्ञा और सर्वनाम किसे कहते हैं? सरल परिभाषा और उदाहरण दीजिए।"
                    ),
                    StarterPrompt(
                        id = "p3",
                        subjectTag = "पर्यावरण / विज्ञान",
                        title = "पौधे अपना भोजन कैसे बनाते हैं?",
                        prompt = "कक्षा $cls के छात्र के लिए सरल भाषा में समझाएँ कि पौधे अपना भोजन कैसे बनाते हैं।"
                    ),
                    StarterPrompt(
                        id = "p4",
                        subjectTag = "English Grammar",
                        title = "Vowels, Consonants और छोटे वाक्य",
                        prompt = "कक्षा $cls के लिए Vowels और Consonants समझाएँ और 5 आसान English वाक्य हिन्दी अर्थ सहित सिखाएँ।"
                    )
                )
            } else {
                listOf(
                    StarterPrompt(
                        id = "p1",
                        subjectTag = "Maths • Class $cls",
                        title = "Understand Fractions with fun daily examples",
                        prompt = "Explain Fractions for a Class $cls ($boardName) student using simple everyday examples like roti or pizza, plus 3 practice questions."
                    ),
                    StarterPrompt(
                        id = "p2",
                        subjectTag = "हिन्दी व्याकरण",
                        title = "संज्ञा और सर्वनाम (Noun & Pronoun) आसानी से",
                        prompt = "कक्षा $cls के लिए संज्ञा और सर्वनाम क्या होते हैं? हिन्दी और English दोनों में आसान उदाहरण सहित समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "p3",
                        subjectTag = "Science / EVS",
                        title = "How do plants make their food?",
                        prompt = "Explain photosynthesis simply for a Class $cls ($boardName) student in clear bilingual Hindi and English."
                    ),
                    StarterPrompt(
                        id = "p4",
                        subjectTag = "English",
                        title = "Write 5 short sentences on My School",
                        prompt = "Help a Class $cls student write 5 simple, correct sentences on 'My School' in English with Hindi meaning."
                    )
                )
            }

            in 6..8 -> if (preferHindi) {
                listOf(
                    StarterPrompt(
                        id = "m1",
                        subjectTag = "गणित • कक्षा $cls",
                        title = "बीजगणित (Algebra) के मूल सूत्र और प्रश्न",
                        prompt = "कक्षा $cls ($boardName) के लिए बीजगणित (Algebra) के मुख्य सूत्र और 2 हल किए हुए उदाहरण सरल चरणों में समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "m2",
                        subjectTag = "विज्ञान • कक्षा $cls",
                        title = "कोशिका (Cell) की संरचना और कार्य",
                        prompt = "कक्षा $cls ($boardName) के अनुसार पादप और जंतु कोशिका में अंतर स्पष्ट करें।"
                    ),
                    StarterPrompt(
                        id = "m3",
                        subjectTag = "हिन्दी • व्याकरण",
                        title = "संधि और समास के मुख्य नियम",
                        prompt = "कक्षा $cls ($boardName) के लिए संधि और समास के मुख्य प्रकार उदाहरण सहित समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "m4",
                        subjectTag = "सामाजिक विज्ञान",
                        title = "भारतीय संविधान की मुख्य विशेषताएँ",
                        prompt = "कक्षा $cls के छात्रों के लिए भारतीय संविधान की 5 प्रमुख विशेषताएँ सरल भाषा में बताएँ।"
                    )
                )
            } else {
                listOf(
                    StarterPrompt(
                        id = "m1",
                        subjectTag = "Maths • Class $cls",
                        title = "Linear Equations step-by-step guide",
                        prompt = "Teach Linear Equations in One Variable for Class $cls ($boardName) with 3 solved step-by-step problems."
                    ),
                    StarterPrompt(
                        id = "m2",
                        subjectTag = "Science • Class $cls",
                        title = "Plant Cell vs Animal Cell explained",
                        prompt = "Explain the differences between Plant Cell and Animal Cell for Class $cls ($boardName) with key terms in English and Hindi."
                    ),
                    StarterPrompt(
                        id = "m3",
                        subjectTag = "हिन्दी व्याकरण",
                        title = "संधि और समास के प्रकार उदाहरण सहित",
                        prompt = "कक्षा $cls ($boardName) के लिए स्वर संधि और समास के भेद सरल उदाहरण सहित समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "m4",
                        subjectTag = "Social Science",
                        title = "Key features of the Indian Constitution",
                        prompt = "Summarize the 5 key features of the Constitution of India for a Class $cls ($boardName) student."
                    )
                )
            }

            in 9..10 -> if (preferHindi) {
                listOf(
                    StarterPrompt(
                        id = "h1",
                        subjectTag = "UP Board विज्ञान • कक्षा $cls",
                        title = "ओम का नियम (Ohm's Law) व सूत्र निगमन",
                        prompt = "कक्षा $cls ($boardName) बोर्ड परीक्षा के अनुसार ओम का नियम (Ohm's Law), सूत्र V = IR, मात्रक और एक आंकिक प्रश्न हल सहित समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "h2",
                        subjectTag = "गणित • कक्षा $cls",
                        title = "द्विघात समीकरण (Quadratic Equations) हल विधि",
                        prompt = "कक्षा $cls ($boardName) के लिए द्विघात समीकरण हल करने की गुणनखंड विधि और श्रीधराचार्य सूत्र एक उदाहरण के साथ समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "h3",
                        subjectTag = "हिन्दी • कक्षा $cls",
                        title = "रस, छंद और अलंकार बोर्ड परीक्षा नोट्स",
                        prompt = "कक्षा $cls ($boardName) परीक्षा के लिए उपमा, रूपक और उत्प्रेक्षा अलंकार की परिभाषा एवं स्पष्ट उदाहरण लिखें।"
                    ),
                    StarterPrompt(
                        id = "h4",
                        subjectTag = "English • कक्षा $cls",
                        title = "Active & Passive Voice के नियम और उदाहरण",
                        prompt = "कक्षा $cls ($boardName) बोर्ड परीक्षा के लिए Active से Passive Voice बदलने के मुख्य नियम उदाहरण सहित समझाएँ।"
                    )
                )
            } else {
                listOf(
                    StarterPrompt(
                        id = "h1",
                        subjectTag = "Science • Class $cls",
                        title = "Ohm's Law & Circuit Numericals (Board Prep)",
                        prompt = "Explain Ohm's Law (V = IR) for Class $cls ($boardName) board exam with derivation, SI units, and 1 solved numerical."
                    ),
                    StarterPrompt(
                        id = "h2",
                        subjectTag = "Maths • Class $cls",
                        title = "Quadratic Formula & Trigonometry identities",
                        prompt = "Explain the Quadratic Formula (Sridharacharya method) and key Trigonometry identities for Class $cls ($boardName) with solved examples."
                    ),
                    StarterPrompt(
                        id = "h3",
                        subjectTag = "हिन्दी • बोर्ड तैयारी",
                        title = "रस, छंद और अलंकार (उपमा, रूपक, उत्प्रेक्षा)",
                        prompt = "कक्षा $cls ($boardName) परीक्षा के लिए उपमा, रूपक और उत्प्रेक्षा अलंकार की परिभाषा और आसान उदाहरण लिखें।"
                    ),
                    StarterPrompt(
                        id = "h4",
                        subjectTag = "English Grammar",
                        title = "Direct & Indirect Speech rules for exams",
                        prompt = "Give concise rules and 5 board-exam level examples for Direct to Indirect Speech for Class $cls ($boardName)."
                    )
                )
            }

            else -> if (preferHindi) {
                listOf(
                    StarterPrompt(
                        id = "i1",
                        subjectTag = "भौतिक विज्ञान • कक्षा $cls",
                        title = "गॉस की प्रमेय (Gauss's Law) व अनुप्रयोग",
                        prompt = "कक्षा $cls ($boardName) इंटरमीडिएट परीक्षा के लिए गॉस की प्रमेय लिखें, सिद्ध करें और एक मुख्य अनुप्रयोग समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "i2",
                        subjectTag = "गणित • कक्षा $cls",
                        title = "समाकलन (Integration) के प्रमुख सूत्र व प्रश्न",
                        prompt = "कक्षा $cls ($boardName) के लिए समाकलन (Integration) के महत्वपूर्ण सूत्र और प्रतिस्थापन विधि का एक हल प्रश्न समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "i3",
                        subjectTag = "रसायन विज्ञान • कक्षा $cls",
                        title = "IUPAC नामकरण व प्रमुख अभिक्रियाएँ",
                        prompt = "कक्षा $cls ($boardName) कार्बनिक रसायन से एल्डोल संघनन और कैनिज़ारो अभिक्रिया समीकरण सहित समझाएँ।"
                    ),
                    StarterPrompt(
                        id = "i4",
                        subjectTag = "सामान्य हिन्दी • कक्षा $cls",
                        title = "साहित्यिक परिचय व निबंध लेखन टिप्स",
                        prompt = "कक्षा $cls ($boardName) सामान्य हिन्दी में अच्छे अंक पाने के लिए निबंध और जीवन परिचय लिखने का सही प्रारूप बताएँ।"
                    )
                )
            } else {
                listOf(
                    StarterPrompt(
                        id = "i1",
                        subjectTag = "Physics • Class $cls",
                        title = "Gauss's Law & Kirchhoff's Rules derivation",
                        prompt = "Explain Gauss's Law in electrostatics for Class $cls ($boardName) Intermediate exam with mathematical proof and key points."
                    ),
                    StarterPrompt(
                        id = "i2",
                        subjectTag = "Maths • Class $cls",
                        title = "Integration by Substitution & key formulas",
                        prompt = "Provide essential Integration formulas and 2 solved board-level problems using Integration by Substitution for Class $cls ($boardName)."
                    ),
                    StarterPrompt(
                        id = "i3",
                        subjectTag = "Chemistry • Class $cls",
                        title = "Aldol Condensation & Cannizzaro Reaction",
                        prompt = "Explain Aldol Condensation and Cannizzaro Reaction with balanced equations for Class $cls ($boardName) Organic Chemistry."
                    ),
                    StarterPrompt(
                        id = "i4",
                        subjectTag = "Biology / Commerce",
                        title = "DNA Replication vs Transcription explained",
                        prompt = "Explain DNA Replication and Transcription step-by-step for Class $cls ($boardName) with bilingual key terms."
                    )
                )
            }
        }
    }
}
