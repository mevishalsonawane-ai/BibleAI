package org.bibleai

// Editorial topic selections. Each destination opens the installed edition.
val relatedPassages = listOf(
    listOf("PSA 23:1","JHN 10:11","ISA 40:11"),
    listOf("PHP 4:6","1PE 5:7","MAT 6:34","JHN 14:27"),
    listOf("MAT 6:12","EPH 4:32","COL 3:13"),
    listOf("JHN 13:34","1JN 4:11","1CO 13:13"),
    listOf("HEB 11:1","ROM 10:17","2CO 5:7"),
    listOf("MAT 6:9","LUK 11:2","1TH 5:17")
)
fun companionsFor(passage: Passage): List<String> {
    val prefix="${passage.book} ${passage.chapter}:"
    return relatedPassages.filter { set -> set.any { it.startsWith(prefix) && overlaps(it.substringAfter(":"),passage.verse) } }
        .flatten().distinct().filterNot { it.startsWith(prefix) && overlaps(it.substringAfter(":"),passage.verse) }
}
