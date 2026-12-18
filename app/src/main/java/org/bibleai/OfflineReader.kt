package org.bibleai

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OfflineReader(store: ScriptureStore, editions: List<Edition>, initial: String, linkedEdition: String = "", dataVersion: Int = 0, show: String = "") {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    var editionId by rememberSaveable { mutableStateOf(linkedEdition.takeIf { id -> editions.any { it.id == id } } ?: prefs.getString("edition", null) ?: editions.first().id) }
    val ed = editions.firstOrNull { it.id == editionId } ?: editions.first()
    val saved = initial.ifBlank { prefs.getString("position-${ed.id}", "") ?: "" }
    var book by rememberSaveable(ed.id, initial) { mutableStateOf(saved.substringBefore(" ").takeIf { it in ed.books } ?: "GEN") }
    val chapterCount = ed.books.getValue(book).second
    var chapter by rememberSaveable(ed.id, initial) {
        mutableIntStateOf((saved.substringAfter(" ").substringBefore(":").toIntOrNull() ?: 1).coerceIn(1, chapterCount))
    }
    var label by rememberSaveable(ed.id, initial) { mutableStateOf(saved.substringAfter(":", "1")) }
    var panel by rememberSaveable { mutableStateOf(show.takeIf { it in setOf("Search", "Tools") }.orEmpty()) }
    var font by remember { mutableIntStateOf(prefs.getInt("reader-size", 20).coerceIn(16, 32)) }
    var bookmarks by remember(ed.id, dataVersion) { mutableStateOf(prefs.getStringSet("marks-${ed.id}", emptySet()).orEmpty().toSet()) }
    var highlights by remember(ed.id, dataVersion) { mutableStateOf(prefs.getStringSet("highlights-${ed.id}", emptySet()).orEmpty().toSet()) }
    var recent by remember(ed.id, dataVersion) { mutableStateOf(prefs.getString("recent-${ed.id}", "").orEmpty().lines().filter { it.isNotBlank() }) }
    // Counts jumps to a passage, so going to a verse in the chapter already open still scrolls to it.
    var jumps by rememberSaveable { mutableIntStateOf(0) }
    val offerUndo = LocalUndo.current
    fun go(key: String) {
        val target = passageTarget(ed.books, key) ?: return
        recent = (listOf(key) + recent).distinct().take(6)
        prefs.edit().putString("recent-${ed.id}", recent.joinToString("\n")).apply()
        book = target.first
        chapter = target.second
        label = target.third
        jumps++
        panel = ""
    }
    // +1 after moving forward, -1 after moving back: decides which way the chapter title slides.
    var lastStep by remember { mutableIntStateOf(0) }
    fun turn(step: Int) {
        adjacentChapter(ed.books, book, chapter, step)?.let { (b, c) -> lastStep = step; book = b; chapter = c; label = "1" }
    }
    val previous = adjacentChapter(ed.books, book, chapter, -1)
    val following = adjacentChapter(ed.books, book, chapter, 1)
    fun chapterName(target: Pair<String, Int>) =
        if (target.first == book) t("Chapter {0}", target.second) else "${ed.books.getValue(target.first).first} ${target.second}"
    val result = scriptureResult(ed.id, book, chapter) { store.chapter(ed, book, chapter) }
    // Read alongside: an optional second Bible shown under each verse.
    var secondId by rememberSaveable { mutableStateOf(prefs.getString("second-edition", null)) }
    val second = editions.firstOrNull { it.id == secondId && it.id != ed.id }
    val secondRows = scriptureResult(second?.id, book, chapter) { second?.let { store.chapter(it, book, chapter) }.orEmpty() }
    val alongside = remember(result, secondRows) { alignVerses(result?.getOrNull().orEmpty(), secondRows?.getOrNull().orEmpty()) }
    val rows = result?.getOrNull().orEmpty()
    val selected = rows.find { it.verse == label } ?: rows.find { overlaps(it.verse, label) } ?: rows.firstOrNull()
    val state = rememberLazyListState()
    LaunchedEffect(ed.id, book, chapter, rows.size, jumps) {
        if (selected != null) state.scrollToItem((rows.indexOf(selected) - 1).coerceAtLeast(0))
    }
    LaunchedEffect(ed.id, selected?.key) { if (selected != null) prefs.edit().putString("position-${ed.id}", selected.key).apply() }
    LaunchedEffect(ed.id, book, chapter) {
        val today = java.time.LocalDate.now()
        prefs.edit().putStringSet("read-days", recordReadingDay(prefs.getStringSet("read-days", emptySet()).orEmpty(), today)).apply()
    }
    var drag by remember { mutableFloatStateOf(0f) }
    val swipeDistance = with(LocalDensity.current) { 96.dp.toPx() }
    var colours by remember(ed.id, dataVersion) { mutableStateOf(highlightColours(prefs.all, ed.id)) }
    val extras = LocalHarmony.current

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Surface(onClick = { panel = "Navigate" }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.widthIn(max = 230.dp)) {
                Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The title slides in from the side the reader moved towards.
                    AnimatedContent(targetState = book to chapter, modifier = Modifier.weight(1f, fill = false), label = "chapter title",
                        transitionSpec = {
                            val dir = if (lastStep < 0) -1 else 1
                            (slideInHorizontally { w -> dir * w / 2 } + fadeIn()) togetherWith (slideOutHorizontally { w -> -dir * w / 2 } + fadeOut())
                        }) { (b, c) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ed.books[b]?.first ?: b, style = MaterialTheme.typography.titleMedium,
                                fontFamily = contentFont(ed.languageTag), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            Text(" $c", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                    }
                    Icon(Icons.Filled.ArrowDropDown, t("Choose passage"))
                }
            }
            TextButton(onClick = { panel = "Edition" }) { Text(editionLabel(ed), maxLines = 1) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { panel = "Search" }) { Icon(Icons.Outlined.Search, t("Search this Bible")) }
            IconButton(onClick = { panel = "Tools" }) { Icon(Icons.Outlined.Tune, t("Reading tools")) }
        }
        when {
            result == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            result.isFailure -> EmptyState(t("This Bible could not be opened"), t("Free some storage space, then open the Bible again."))
            // Swipe left for the next chapter and right for the previous one; the page follows the finger a little.
            else -> LazyColumn(state = state, modifier = Modifier.fillMaxSize()
                .graphicsLayer { translationX = drag * 0.35f; alpha = 1f - (kotlin.math.abs(drag) / (swipeDistance * 4f)).coerceIn(0f, 0.4f) }
                .pointerInput(ed.id, book, chapter) {
                    detectHorizontalDragGestures(onDragEnd = {
                        val step = swipeStep(drag, swipeDistance)
                        drag = 0f
                        if (step != 0) turn(step)
                    }, onDragCancel = { drag = 0f }) { change, amount -> change.consume(); drag += amount }
                }, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                items(rows, key = { it.key }) { row ->
                    val current = row == selected
                    val marked = row.key in highlights
                    // The verse text itself stays readable to TalkBack; the click label says what tapping does.
                    val openVerse = { label = row.verse; panel = "Verse" }
                    val other = if (second != null) alongside[row.key] else null
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .clickable(onClickLabel = t("Verse options")) { openVerse() }
                        // TalkBack reads the verse (and the second Bible's) and says whether it is highlighted or bookmarked,
                        // instead of the colour (which it cannot see) and the ◆ sign.
                        .clearAndSetSemantics {
                            contentDescription = listOfNotNull("${row.verse} ${row.text}", other).joinToString("\n")
                            verseState(marked, row.key in bookmarks, current).takeIf { it.isNotEmpty() }?.let { stateDescription = it }
                            onClick(label = t("Verse options")) { openVerse(); true }
                        }
                        .padding(vertical = 4.dp)) {
                        if (current) LampBar() else Spacer(Modifier.width(3.dp))
                        Column(Modifier.padding(start = 12.dp, end = 4.dp)) {
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold, fontSize = (font * 0.62f).sp)) {
                                append(row.verse); append("  ")
                            }
                            if (marked) withStyle(SpanStyle(background = extras.highlights[colours[row.key] ?: 0], color = extras.onHighlight)) { append(row.text) }
                            else append(row.text)
                            if (row.key in bookmarks) withStyle(SpanStyle(color = extras.lamp)) { append("  ◆") }
                        }, style = readingStyle(ed.languageTag, font))
                        if (second != null && other != null) {
                            Text(other, style = readingStyle(second.languageTag, (font * 0.82f).toInt()), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
                        }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(enabled = previous != null, onClick = { turn(-1) }, modifier = Modifier.weight(1f, fill = false)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
                            Text(previous?.let { chapterName(it) } ?: t("Previous"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                fontFamily = contentFont(ed.languageTag))
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(enabled = following != null, onClick = { turn(1) }, modifier = Modifier.weight(1f, fill = false)) {
                            Text(following?.let { chapterName(it) } ?: t("Next"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                fontFamily = contentFont(ed.languageTag))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    }
                }
            }
        }
    }

    val close = { panel = "" }
    when (panel) {
        "Navigate" -> PassagePicker(store, ed, editions.first(), book, chapter, selected?.verse ?: label, recent, close, ::go)
        "Edition" -> Sheet(t("Choose a Bible"), close) {
            editions.groupBy { it.language }.forEach { (language, group) ->
                Text(language, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = contentFont(group.first().languageTag), modifier = Modifier.padding(top = 8.dp))
                group.forEach { option ->
                    NavRow("${option.title} · ${option.canon}", null, trailing = { RadioButton(option.id == ed.id, null) }) {
                        editionId = option.id
                        if (option.languageTag == prefs.getString(CONTENT_LANGUAGE, null)) prefs.edit().putString("edition", option.id).apply()
                        close()
                    }
                }
            }
        }
        "Search" -> Sheet(t("Search {0}", ed.language), close) { ScriptureSearch(store, ed, ::go) }
        "Verse" -> if (selected != null) Sheet("${ed.books.getValue(book).first} $chapter:${selected.verse}", close) {
            Text(selected.text, style = readingStyle(ed.languageTag, 17), modifier = Modifier.padding(bottom = 8.dp))
            val key = selected.key
            var added by remember(key, ed.id) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                extras.highlights.forEachIndexed { i, colour ->
                    val chosen = key in highlights && (colours[key] ?: 0) == i
                    Surface(onClick = {
                        setHighlight(prefs, ed.id, key, i)
                        highlights = highlights + key; colours = highlightColours(prefs.all, ed.id) + (key to i); close()
                    }, shape = androidx.compose.foundation.shape.CircleShape, color = colour, modifier = Modifier.size(40.dp)
                        .semantics { contentDescription = t("Highlight {0}", t(highlightNames[i])); this.selected = chosen },
                        border = if (chosen) androidx.compose.foundation.BorderStroke(3.dp, extras.lamp) else null) {}
                }
                if (key in highlights) TextButton(onClick = {
                    val colour = colours[key] ?: 0
                    setHighlight(prefs, ed.id, key, null); highlights = highlights - key; colours = colours - key; close()
                    // Undo puts the same colour back, unless the verse has been highlighted again meanwhile.
                    offerUndo(t("Highlight cleared")) {
                        if (key !in prefs.getStringSet("highlights-${ed.id}", emptySet()).orEmpty()) setHighlight(prefs, ed.id, key, colour)
                    }
                }) { Text(t("Clear")) }
            }
            NavRow(if (key in bookmarks) t("Remove bookmark") else t("Bookmark"), null) {
                bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
                prefs.edit().putStringSet("marks-${ed.id}", bookmarks).apply(); close()
            }
            NavRow(t("Write a note"), prefs.getString("note-${ed.id}-$key", null)?.take(60)) { panel = "Note" }
            NavRow(t("Compare with another Bible"), null) { panel = "Parallel" }
            NavRow(t("Listen"), t("Read aloud with an offline voice")) { panel = "Listen" }
            var learning by remember(key, ed.id) { mutableStateOf(decodeCards(prefs.getString(MEMORY, null)).any { it.edition == ed.id && it.ref == key }) }
            NavRow(if (learning) t("In your memory verses") else t("Learn by heart"), t("Short daily reviews until you know it")) {
                if (!learning) { addMemoryCard(prefs, ed.id, key); learning = true }
            }
            NavRow(if (added) t("Added to the service plan") else t("Add to the service plan"), null) {
                if (!added) { appendReading(prefs, ed, selected); added = true }
            }
            NavRow(t("Share as an image"), t("For WhatsApp status and social media")) { panel = "Card" }
            val shared = verseShareText(selected.text, "${ed.books.getValue(book).first} $chapter:${selected.verse}", ed.title)
            NavRow(t("Copy"), t("To paste in a message or a document")) {
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(t("Bible verse"), shared))
                // Android 13 and later show their own confirmation when something is copied.
                if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, t("Verse copied"), android.widget.Toast.LENGTH_SHORT).show()
                close()
            }
            NavRow(t("Share as text"), null) {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, shared), null))
            }
            val related = companionsFor(selected)
            if (related.isNotEmpty()) {
                SectionTitle(t("Related readings"))
                related.forEach { ref -> NavRow(ed.books[ref.substringBefore(" ")]?.first.orEmpty() + " " + ref.substringAfter(" "), null) { go(ref) } }
            }
        }
        "Card" -> if (selected != null) VerseCardSheet(selected.text, "${ed.books.getValue(book).first} $chapter:${selected.verse}",
            "${ed.title}", ed.languageTag, close)
        "Note" -> if (selected != null) Sheet(t("Note on {0} {1}:{2}", ed.books.getValue(book).first, chapter, selected.verse), close) {
            val key = "note-${ed.id}-${selected.key}"
            var note by rememberSaveable(key) { mutableStateOf(prefs.getString(key, "") ?: "") }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp), label = { Text(t("Your note")) })
            Button(onClick = {
                val before = prefs.getString(key, null)
                prefs.edit().apply { if (note.isBlank()) remove(key) else putString(key, note.trim()) }.apply(); close()
                // Saving an emptied note deletes it: offer it back, unless a new note has been written meanwhile.
                if (noteDeleted(before, note)) offerUndo(t("Note deleted")) {
                    restoredNote(prefs.getString(key, null), before)?.let { prefs.edit().putString(key, it).apply() }
                }
            }) { Text(t("Save note")) }
        }
        "Parallel" -> if (selected != null) Sheet(t("Compare"), close) {
            val others = editions.filter { it.id != ed.id }
            Text(selected.text, style = readingStyle(ed.languageTag, 17))
            Text(editionLabel(ed), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            others.forEach { other ->
                val parallel = scriptureResult(other.id, selected.key) { store.chapter(other, book, chapter).filter { overlaps(it.verse, selected.verse) } }
                val text = parallel?.getOrNull()?.joinToString(" ") { it.text }
                if (!text.isNullOrBlank()) {
                    Text(text, style = readingStyle(other.languageTag, 16))
                    Text(editionLabel(other), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp))
                }
            }
            Text(t("Verse numbers follow each Bible’s own numbering."), style = MaterialTheme.typography.bodySmall)
        }
        "Listen" -> if (selected != null) Sheet(t("Listen"), close) { ListenToPassage(ed, rows, selected) }
        "Tools" -> Sheet(t("Reading"), close) {
            Text(t("Read alongside"), style = MaterialTheme.typography.titleMedium)
            Text(t("Show a second Bible under each verse."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val others = editions.filter { it.id != ed.id }
            Choice(t("Second Bible"), listOf(t("None")) + others.map { "${it.language} · ${editionLabel(it)}" },
                second?.let { "${it.language} · ${editionLabel(it)}" } ?: t("None")) { i ->
                secondId = if (i == 0) null else others[i - 1].id
                prefs.edit().apply { if (secondId == null) remove("second-edition") else putString("second-edition", secondId) }.apply()
            }
            Spacer(Modifier.height(12.dp))
            Text(t("Text size"), style = MaterialTheme.typography.titleMedium)
            Slider(modifier = Modifier.semantics { contentDescription = t("Text size") }, value = font.toFloat(), onValueChange = { font = kotlin.math.round(it).toInt() }, valueRange = 16f..32f, steps = 15,
                onValueChangeFinished = { prefs.edit().putInt("reader-size", font).apply() })
            Text(t("In the beginning"), style = readingStyle(ed.languageTag, font))
            SectionTitle(t("Bookmarks"))
            if (bookmarks.isEmpty()) Text(t("Tap a verse and choose Bookmark."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            bookmarks.sorted().forEach { key -> NavRow(ed.books[key.substringBefore(" ")]?.first.orEmpty() + " " + key.substringAfter(" "), null) { go(key) } }
            SectionTitle(t("Notes"))
            val prefix = "note-${ed.id}-"
            val notes = prefs.all.filter { (k, v) -> k.startsWith(prefix) && v is String && v.isNotBlank() }.toSortedMap()
            if (notes.isEmpty()) Text(t("Tap a verse and choose Write a note."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            notes.forEach { (k, v) ->
                val ref = k.removePrefix(prefix)
                NavRow(ed.books[ref.substringBefore(" ")]?.first.orEmpty() + " " + ref.substringAfter(" "), v.toString().take(80)) { go(ref); panel = "Note" }
            }
            SectionTitle(t("About this Bible"))
            val notice = scriptureResult(ed.id, "notice") { store.notice(ed) }
            Text(notice?.getOrNull().orEmpty(), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Where a reference such as "JHN 3:16" leads in this Bible: book, chapter (kept inside the book) and verse label.
 * Null for a book this Bible does not have or a reference that cannot be read (a hand-edited or restored copy).
 */
fun passageTarget(books: Map<String, Pair<String, Int>>, key: String): Triple<String, Int, String>? {
    val book = key.substringBefore(" ", "")
    val count = books[book]?.second ?: return null
    val chapter = key.substringAfter(" ").substringBefore(":").toIntOrNull() ?: return null
    if (chapter < 1) return null
    return Triple(book, chapter.coerceAtMost(count), key.substringAfter(":", "1").ifBlank { "1" })
}

/** What TalkBack says about a verse besides its text: highlighted, bookmarked, and where the reader is. */
fun verseState(highlighted: Boolean, bookmarked: Boolean, current: Boolean): String =
    listOfNotNull(t("Highlighted").takeIf { highlighted }, t("Bookmarked").takeIf { bookmarked }, t("You are here").takeIf { current })
        .joinToString(", ")

/** A verse as it is copied or shared as text: the verse, then "— John 3:16 (World English Bible)". */
fun verseShareText(text: String, reference: String, bible: String): String = "${text.trim()}\n— $reference ($bible)"

/** Saving an empty note over a written one deletes it. */
fun noteDeleted(before: String?, saved: String): Boolean = !before.isNullOrBlank() && saved.isBlank()

/** The note Undo writes back: the deleted one, unless a new note has been written since. */
fun restoredNote(current: String?, deleted: String?): String? = deleted?.takeIf { current.isNullOrBlank() && it.isNotBlank() }

fun editionLabel(ed: Edition) = if (ed.languageTag == "en") "WEB ${if (ed.canon == "Catholic") "Catholic" else ""}".trim() else "IRV"

@Composable
private fun ScriptureSearch(store: ScriptureStore, ed: Edition, go: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable(ed.id) { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.ALL) }
    // Searching closes the keyboard, so the results are not hidden under it.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("Words in the verse")) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { if (query.isNotBlank()) { search = query.trim(); keyboard?.hide() } }),
        trailingIcon = { IconButton(enabled = query.isNotBlank(), onClick = { search = query.trim(); keyboard?.hide() }) { Icon(Icons.Outlined.Search, t("Search")) } })
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf(SearchScope.ALL to t("Whole Bible"), SearchScope.OLD to t("Old Testament"), SearchScope.NEW to t("New Testament"))) { (value, label) ->
            FilterChip(scope == value, { scope = value }, label = { Text(label) })
        }
    }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    // How words match: every word anywhere (default), the exact phrase, and whole words only. Remembered between searches.
    var options by remember { mutableStateOf(SearchOptions(prefs.getBoolean(SEARCH_PHRASE, false), prefs.getBoolean(SEARCH_WHOLE, false))) }
    fun setOptions(next: SearchOptions) {
        options = next; prefs.edit().putBoolean(SEARCH_PHRASE, next.phrase).putBoolean(SEARCH_WHOLE, next.wholeWords).apply()
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(options.phrase, { setOptions(options.copy(phrase = !options.phrase)) }, label = { Text(t("Exact phrase")) }) }
        item { FilterChip(options.wholeWords, { setOptions(options.copy(wholeWords = !options.wholeWords)) }, label = { Text(t("Whole words")) }) }
    }
    // Recent searches, newest first, shared by every Bible.
    var recentSearches by remember { mutableStateOf(decodeRecentSearches(prefs.getString(RECENT_SEARCHES, null))) }
    LaunchedEffect(search) {
        if (search.isNotEmpty()) {
            recentSearches = rememberSearch(recentSearches, search)
            prefs.edit().putString(RECENT_SEARCHES, recentSearches.joinToString("\n")).apply()
        }
    }
    if (search.isEmpty() && recentSearches.isNotEmpty()) {
        SectionTitle(t("Recent searches"), action = {
            TextButton(onClick = { recentSearches = emptyList(); prefs.edit().remove(RECENT_SEARCHES).apply() }) { Text(t("Clear")) }
        })
        recentSearches.forEach { term ->
            NavRow(term, null, icon = Icons.Outlined.History, titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(ed.languageTag))) {
                query = term; search = term
            }
        }
    }
    if (search.isNotEmpty()) {
        val matches = scriptureResult(ed.id, search, scope, options) { store.search(ed, search, scope, options) }
        val mark = LocalHarmony.current.highlights[1]
        when {
            matches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches.isFailure -> Text(t("Search is unavailable for this Bible."))
            else -> {
                val hits = matches.getOrThrow()
                Text(when { hits.isEmpty() -> t("No verses contain “{0}”.", search); hits.size == 50 -> t("First 50 verses")
                    hits.size == 1 -> t("1 verse"); else -> t("{0} verses", hits.size) },
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                hits.forEach { hit ->
                    Surface(onClick = { go(hit.key) }, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text("${ed.books[hit.book]?.first} ${hit.chapter}:${hit.verse}", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.tertiary, fontFamily = contentFont(ed.languageTag))
                            val (snippet, found) = searchSnippetRanges(hit.text, searchMatches(hit.text, search, options))
                            val onMark = LocalHarmony.current.onHighlight
                            Text(buildAnnotatedString {
                                append(snippet)
                                found.forEach { r -> addStyle(SpanStyle(background = mark, color = onMark), r.first, (r.last + 1).coerceAtMost(snippet.length)) }
                            }, style = readingStyle(ed.languageTag, 16))
                        }
                    }
                }
            }
        }
    }
}

const val RECENT_SEARCHES = "recent-searches"

fun decodeRecentSearches(saved: String?): List<String> = saved.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }

/** Puts [term] first, drops an earlier copy of it (ignoring case), and keeps the newest [max]. */
fun rememberSearch(recent: List<String>, term: String, max: Int = 6): List<String> {
    val clean = term.trim().replace('\n', ' ')
    if (clean.isEmpty()) return recent
    return (listOf(clean) + recent.filterNot { it.equals(clean, ignoreCase = true) }).take(max)
}

/** A finished horizontal drag of [drag] pixels: 1 for the next chapter (swiped left), -1 for the previous, 0 if too short. */
fun swipeStep(drag: Float, distance: Float): Int = when {
    drag <= -distance -> 1
    drag >= distance -> -1
    else -> 0
}

/**
 * The chapter before or after this one, crossing into the neighbouring book at either end
 * (Genesis 50 → Exodus 1, Exodus 1 → Genesis 50). Null before the first chapter or after the last.
 * Books follow the edition's own order.
 */
fun adjacentChapter(books: Map<String, Pair<String, Int>>, book: String, chapter: Int, step: Int): Pair<String, Int>? {
    val codes = books.keys.toList()
    val i = codes.indexOf(book)
    if (i < 0) return null
    val count = books.getValue(book).second
    return when {
        step > 0 && chapter < count -> book to chapter + 1
        step > 0 -> codes.getOrNull(i + 1)?.let { it to 1 }
        step < 0 && chapter > 1 -> book to chapter - 1
        step < 0 -> codes.getOrNull(i - 1)?.let { it to books.getValue(it).second }
        else -> book to chapter
    }
}

/** A window of the verse around the first match, and where the match starts in it (-1 if not found). */
fun searchSnippet(text: String, term: String, radius: Int = 70): Pair<String, Int> {
    // Compare character by character so the index is into the original text, even where lowercasing changes the length.
    val i = if (term.isEmpty()) -1 else text.indexOf(term, ignoreCase = true)
    if (i < 0) return text.take(radius * 2) to -1
    val start = (i - radius).coerceAtLeast(0).let { s -> text.lastIndexOf(' ', s).takeIf { it in 0 until i }?.plus(1) ?: s }
    val end = (i + term.length + radius).coerceAtMost(text.length)
    val prefix = if (start > 0) "…" else ""
    return prefix + text.substring(start, end) + (if (end < text.length) "…" else "") to prefix.length + i - start
}

fun overlaps(first: String, second: String): Boolean {
    fun bounds(label: String): IntRange {
        val start = label.substringBefore('-').toIntOrNull() ?: return IntRange.EMPTY
        val end = label.substringAfter('-', label).toIntOrNull() ?: return IntRange.EMPTY
        return start..end
    }
    val a = bounds(first)
    val b = bounds(second)
    return !a.isEmpty() && !b.isEmpty() && a.first <= b.last && b.first <= a.last
}
