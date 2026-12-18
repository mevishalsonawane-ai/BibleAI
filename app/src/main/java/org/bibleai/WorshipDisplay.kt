package org.bibleai

import android.content.SharedPreferences
import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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

const val PRESENT_SIZE = "present-size"
const val PRESENT_SIZE_DEFAULT = 34
private const val PRESENT_SIZE_MIN = 22
private const val PRESENT_SIZE_MAX = 58

/** One step larger (+1) or smaller (-1) lyric text on the presentation screen, within readable limits. */
fun presentTextSize(current: Int, step: Int): Int = (current + step * 4).coerceIn(PRESENT_SIZE_MIN, PRESENT_SIZE_MAX)

/** Height in pixels from a window's top on screen to the bottom of the visible display frame (above the navigation bar). */
fun visibleHeight(frameBottom: Int, windowTop: Int): Int = (frameBottom - windowTop).coerceAtLeast(0)

/** The slide after moving [step] from [index], kept inside the song. */
fun nextSlide(index: Int, step: Int, count: Int): Int = (index + step).coerceIn(0, (count - 1).coerceAtLeast(0))

/**
 * Presentation clickers and keyboards: Page Down, right arrow, space and "next track" move forward;
 * Page Up, left arrow and "previous track" move back. Other keys are left alone (0).
 */
fun slideStepForKey(keyCode: Int): Int = when (keyCode) {
    AndroidKey.KEYCODE_PAGE_DOWN, AndroidKey.KEYCODE_DPAD_RIGHT, AndroidKey.KEYCODE_SPACE, AndroidKey.KEYCODE_MEDIA_NEXT -> 1
    AndroidKey.KEYCODE_PAGE_UP, AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_MEDIA_PREVIOUS -> -1
    else -> 0
}

/**
 * Keys that blank the stage (or bring the lyrics back), as presentation software and clickers use them: B and the
 * full stop for a black screen, and the clickers' "black screen" button, which most send as one of those.
 */
fun blankKey(keyCode: Int): Boolean = keyCode == AndroidKey.KEYCODE_B || keyCode == AndroidKey.KEYCODE_PERIOD

/**
 * What a key does on the stage: while it is blank, any slide key brings the lyrics back on the same slide
 * (so a leader who forgot it was blank does not skip a verse). Returns the new blank state and the slide step.
 */
fun stageKey(keyCode: Int, blank: Boolean): Pair<Boolean, Int> = when {
    blankKey(keyCode) -> !blank to 0
    slideStepForKey(keyCode) != 0 -> if (blank) false to 0 else false to slideStepForKey(keyCode)
    else -> blank to 0
}

@Composable
fun WorshipDisplay(prefs: SharedPreferences, song: WorshipSong, mode: String, close: () -> Unit) =
    WorshipDisplay(prefs, listOf(song), mode, close)

/** Presents [songs] back to back (a song set); with one song, that song alone. */
@Composable
fun WorshipDisplay(prefs: SharedPreferences, songs: List<WorshipSong>, mode: String, close: () -> Unit) {
    if (songs.isEmpty()) return
    val slides = remember(songs, mode) { setSlides(songs, mode) }
    var saved by rememberSaveable(songs.joinToString("|") { it.id }, mode) { mutableIntStateOf(0) }
    // The song may have been edited since the index was saved; never read past its last slide.
    val index = saved.coerceIn(0, slides.lastIndex)
    val slide = slides[index]
    val song = songs[slide.song]
    // A blank (black) stage hides the lyrics between songs or during prayer; the slide stays where it was.
    var blank by rememberSaveable { mutableStateOf(false) }
    // Reads the saved state when called, so gesture handlers that outlive a recomposition still move from the current slide.
    // While the stage is blank, a tap, swipe or slide key only brings the lyrics back.
    fun go(step: Int) {
        if (blank) { blank = false; return }
        saved = nextSlide(saved.coerceIn(0, slides.lastIndex), step, slides.size)
    }
    var textSize by remember { mutableIntStateOf(prefs.getInt(PRESENT_SIZE, PRESENT_SIZE_DEFAULT).coerceIn(PRESENT_SIZE_MIN, PRESENT_SIZE_MAX)) }
    fun resize(step: Int) { textSize = presentTextSize(textSize, step); prefs.edit().putInt(PRESENT_SIZE, textSize).apply() }
    val focus = remember { FocusRequester() }
    val swipeDistance = with(LocalDensity.current) { 72.dp.toPx() }

    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        // On some Android versions the full-screen dialog starts below the status bar but keeps the full screen
        // height, so its bottom edge (with the slide buttons) is off screen. Measure what is really visible.
        var visiblePx by remember { mutableIntStateOf(0) }
        fun measureVisible() {
            val frame = android.graphics.Rect(); view.getWindowVisibleDisplayFrame(frame)
            val at = IntArray(2); view.getLocationOnScreen(at)
            val h = visibleHeight(frame.bottom, at[1])
            if (h > 0 && h != visiblePx) visiblePx = h
        }
        DisposableEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Surface(Modifier.fillMaxWidth().then(if (visiblePx > 0) Modifier.height(with(LocalDensity.current) { visiblePx.toDp() }) else Modifier.fillMaxHeight())
            .onGloballyPositioned { measureVisible() }
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                val code = e.key.nativeKeyCode
                val handled = blankKey(code) || slideStepForKey(code) != 0
                if (handled && e.type == KeyEventType.KeyDown) {
                    val (nowBlank, step) = stageKey(code, blank)
                    blank = nowBlank
                    if (step != 0) go(step)
                }
                handled
            }
            // While blank, every touch only brings the lyrics back: the hidden buttons below cannot be pressed by mistake.
            .pointerInput(blank) {
                if (blank) awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        if (event.type == PointerEventType.Release) blank = false
                    }
                }
            },
            color = if (blank) Color.Black else LocalHarmony.current.hero, contentColor = LocalHarmony.current.onHero) {
            // The same elements stay on the stage when blank (only hidden), as the stage must not change shape between slides.
            Column(Modifier.fillMaxSize().alpha(if (blank) 0f else 1f).safeDrawingPadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, fontFamily = contentFont(song.languageTag), modifier = Modifier.weight(1f))
                    val tint = LocalHarmony.current.onHero
                    TextButton(enabled = textSize > PRESENT_SIZE_MIN, onClick = { resize(-1) },
                        modifier = Modifier.semantics { contentDescription = t("Smaller text") },
                        colors = ButtonDefaults.textButtonColors(contentColor = tint)) { Text("A−", style = MaterialTheme.typography.titleSmall) }
                    TextButton(enabled = textSize < PRESENT_SIZE_MAX, onClick = { resize(1) },
                        modifier = Modifier.semantics { contentDescription = t("Larger text") },
                        colors = ButtonDefaults.textButtonColors(contentColor = tint)) { Text("A+", style = MaterialTheme.typography.titleLarge) }
                }
                // Each slide starts at its top. One scroll state, reset on a slide change: the stage keeps the same
                // nodes from slide to slide (only texts change), which a presentation clicker can drive quickly.
                val scroll = rememberScrollState()
                LaunchedEffect(index) { scroll.scrollTo(0) }
                // Tap the right side (or swipe left) for the next slide, the left side (or swipe right) for the previous one.
                var drag by remember { mutableFloatStateOf(0f) }
                Column(Modifier.weight(1f).fillMaxWidth()
                    .pointerInput(slides) {
                        detectTapGestures { at -> go(if (at.x > size.width / 2f) 1 else -1) }
                    }
                    .pointerInput(slides) {
                        detectHorizontalDragGestures(onDragEnd = {
                            val step = swipeStep(drag, swipeDistance); drag = 0f
                            if (step != 0) go(step)
                        }, onDragCancel = { drag = 0f }) { change, amount -> change.consume(); drag += amount }
                    }
                    .verticalScroll(scroll), verticalArrangement = Arrangement.Center) {
                    Text(slide.text, style = readingStyle(song.languageTag, textSize), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    // The song's writer or licence line on its first slide, as many churches must show it. Always present
                    // (empty on other slides) so the stage keeps the same elements from slide to slide.
                    Text(slideCredit(slide, song), style = MaterialTheme.typography.bodyMedium,
                        color = LocalHarmony.current.onHero.copy(alpha = 0.75f), modifier = Modifier.padding(top = 16.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${slide.number + 1} / ${slide.count}", color = LocalHarmony.current.lamp)
                    if (songs.size > 1) Text(t("Song {0} of {1}", slide.song + 1, songs.size), color = LocalHarmony.current.onHero.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                    Spacer(Modifier.weight(1f))
                    if (songs.size > 1) TextButton(enabled = slide.song < songs.lastIndex, onClick = { saved = nextSongStart(slides, index) },
                        colors = ButtonDefaults.textButtonColors(contentColor = LocalHarmony.current.onHero,
                            disabledContentColor = LocalHarmony.current.onHero.copy(alpha = 0.45f))) { Text(t("Next song")) }
                }
                // One line under the counter: what comes next at the end of a song, otherwise the gesture hint on the first slide.
                val following = upNext(slides, index)
                Text(when {
                    following != null -> t("Next: {0}", songs[following].title)
                    index == 0 && slides.size > 1 -> t("Tap the right side or swipe for the next slide.")
                    else -> ""
                }, style = MaterialTheme.typography.bodyMedium, color = LocalHarmony.current.onHero.copy(alpha = 0.75f),
                    fontFamily = following?.let { contentFont(songs[it].languageTag) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Teal text on the indigo stage was hard to read; light text keeps Close and Previous legible.
                    val onStage = ButtonDefaults.textButtonColors(contentColor = LocalHarmony.current.onHero,
                        disabledContentColor = LocalHarmony.current.onHero.copy(alpha = 0.45f))
                    TextButton(onClick = close, colors = onStage) { Text(t("Close")) }
                    TextButton(onClick = { blank = !blank }, colors = onStage) { Text(if (blank) t("Show lyrics") else t("Blank screen")) }
                    Spacer(Modifier.weight(1f))
                    TextButton(enabled = index > 0, onClick = { go(-1) }, colors = onStage) { Text(t("Previous")) }
                    // On the last slide Next stays visible (but off) instead of fading into the indigo stage.
                    Button(enabled = index < slides.lastIndex, onClick = { go(1) }, colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = LocalHarmony.current.onHero.copy(alpha = 0.12f),
                        disabledContentColor = LocalHarmony.current.onHero.copy(alpha = 0.45f))) { Text(t("Next")) }
                }
            }
        }
    }
}
