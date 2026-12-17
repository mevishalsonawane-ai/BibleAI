package org.bibleai

/** Question words removed before keyword retrieval, for every bundled content language. */
private val questionWords: Set<String> = buildSet {
    addAll("what does the say says about bible scripture scriptures how why who whom is are was were do did can could should would i a an of to in on for with and or me my it we our us you tell teach teaches teaching verse verses passage passages god's".split(" "))
    addAll("क्या है हैं था के का की में से को और बाइबल बाइबिल कहती कहता कहते बारे विषय कैसे क्यों कौन यह वह मैं मुझे पर लिए ने हम हमें".split(" "))
    addAll("काय आहे आहेत होते चे चा ची च्या मध्ये ला आणि बायबल सांगते बद्दल विषयी कसे कोण हे ते मी मला आम्ही".split(" "))
    addAll("என்ன பற்றி வேதாகமம் பைபிள் சொல்கிறது எப்படி ஏன் யார் மற்றும் நான் எனக்கு இது அது நாம்".split(" "))
    addAll("ఏమి గురించి బైబిల్ చెబుతుంది ఎలా ఎందుకు ఎవరు మరియు నేను నాకు ఇది అది మనం".split(" "))
    addAll("എന്ത് കുറിച്ച് ബൈബിൾ പറയുന്നു എങ്ങനെ എന്തുകൊണ്ട് ആര് ഞാൻ എനിക്ക് ഇത് അത് നമ്മൾ".split(" "))
    addAll("શું વિશે બાઇબલ કહે છે કેવી રીતે કેમ કોણ અને હું મને આ તે માં નો ની નું".split(" "))
    addAll("ಏನು ಬಗ್ಗೆ ಬೈಬಲ್ ಹೇಳುತ್ತದೆ ಹೇಗೆ ಏಕೆ ಯಾರು ಮತ್ತು ನಾನು ನನಗೆ ಇದು ಅದು ನಾವು".split(" "))
}

fun studyTerms(query: String): List<String> = Regex("[\\p{L}\\p{M}\\p{N}]+")
    .findAll(query.lowercase()).map { it.value }.filter { it !in questionWords && it.length > 1 }
    .distinct().take(8).toList()

/** The reference format the model is asked to cite, e.g. [JHN 3:16]. */
fun citationOf(passage: Passage) = "[${passage.book} ${passage.chapter}:${passage.verse}]"

fun studyPrompt(question: String, language: String, passages: List<Passage>, bookName: (String) -> String): String = buildString {
    appendLine("You help a church member study the Bible. Use only the passages below.")
    appendLine("Rules:")
    appendLine("- Answer in $language, in at most two short paragraphs.")
    appendLine("- After each claim, cite the passage code in square brackets exactly as given, for example ${passages.firstOrNull()?.let(::citationOf) ?: "[JHN 3:16]"}.")
    appendLine("- If the passages do not answer the question, say so plainly. Do not add verses that are not listed.")
    appendLine("- Do not give medical, legal or financial instructions.")
    appendLine()
    appendLine("Passages:")
    passages.forEach { appendLine("${citationOf(it)} ${bookName(it.book)} ${it.chapter}:${it.verse} — ${it.text.trim()}") }
    appendLine()
    append("Question: ").append(question.trim())
}

/** A study answer is written (again) unless a complete one, or one the reader stopped, is already on screen. */
fun needsAnswer(finished: Boolean): Boolean = !finished

data class Citation(val code: String, val verified: Boolean)

private val citationPattern = Regex("""\[([1-3]?[A-Z]{2,3})\s+(\d+):(\d+(?:-\d+)?)]""")

/** Every bracketed reference in a model answer, marked verified only if it was among the retrieved passages. */
fun citationsIn(answer: String, retrieved: List<Passage>): List<Citation> {
    val known = retrieved.map { "${it.book} ${it.chapter}:${it.verse}" }.toSet()
    return citationPattern.findAll(answer).map { m ->
        val code = "${m.groupValues[1]} ${m.groupValues[2]}:${m.groupValues[3]}"
        Citation(code, code in known || retrieved.any { it.book == m.groupValues[1] &&
            it.chapter.toString() == m.groupValues[2] && overlaps(it.verse, m.groupValues[3]) })
    }.distinctBy { it.code }.toList()
}
