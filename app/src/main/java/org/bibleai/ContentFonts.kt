package org.bibleai

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

private val latin = FontFamily(Font(R.font.noto_latin))
private val devanagari = FontFamily(Font(R.font.noto_devanagari))
private val tamil = FontFamily(Font(R.font.noto_tamil))
private val telugu = FontFamily(Font(R.font.noto_telugu))
private val malayalam = FontFamily(Font(R.font.noto_malayalam))
private val gujarati = FontFamily(Font(R.font.noto_gujarati))
private val kannada = FontFamily(Font(R.font.noto_kannada))

fun contentFont(languageTag: String?): FontFamily = when (languageTag) {
    "hi", "mr" -> devanagari
    "ta" -> tamil
    "te" -> telugu
    "ml" -> malayalam
    "gu" -> gujarati
    "kn" -> kannada
    else -> latin
}
