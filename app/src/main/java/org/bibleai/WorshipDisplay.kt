package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

fun worshipSlides(song: WorshipSong, mode: String): List<String> {
    val slides = mutableListOf<String>()
    val lines = mutableListOf<String>()
    val roman = song.roman?.lines()
    fun flush() { if (lines.isNotEmpty()) { slides.add(lines.joinToString("\n")); lines.clear() } }
    song.original.lines().forEachIndexed { i, line ->
        if (line.isBlank()) flush() else {
            lines.add(when {
                roman == null || mode == "Original" -> line
                mode == "Roman" -> roman[i]
                else -> line + "\n" + roman[i]
            })
            if (lines.size == 2) flush()
        }
    }
    flush()
    return slides
}

@Composable
fun WorshipDisplay(song: WorshipSong, mode: String, close: () -> Unit) {
    val slides = remember(song,mode) { worshipSlides(song,mode) }
    var index by rememberSaveable(song.title,mode) { mutableIntStateOf(0) }
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        }
        Surface(Modifier.fillMaxSize(), color = LocalHarmony.current.hero, contentColor = LocalHarmony.current.onHero) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                Text(song.title,style=MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f).verticalScroll(key(index){rememberScrollState()}),verticalArrangement=Arrangement.Center) {
                    Text(slides[index],style=readingStyle(song.languageTag,34))
                }
                Text("${index+1} / ${slides.size}", color = LocalHarmony.current.lamp)
                Row { TextButton(onClick=close){Text(t("Close"))}
                    TextButton(enabled=index>0,onClick={index--}){Text(t("Previous"))}
                    Button(enabled=index<slides.lastIndex,onClick={index++}){Text(t("Next"))}
                }
            }
        }
    }
}
