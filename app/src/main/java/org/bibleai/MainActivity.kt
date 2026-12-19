package org.bibleai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Church
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var launch by mutableStateOf(Launch())
    private var launches by mutableIntStateOf(0)
    // Outlives the launch key below, so following a link does not open a second set of Bible database handles.
    private val store by lazy { ScriptureStore(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launch = Launch.from(intent)
        launches = savedInstanceState?.getInt("launches") ?: 0 // keeps the saved screens after a rotation
        // A new launch key starts the screens afresh, so saved navigation does not override the linked screen.
        setContent { key(launches) { DivineHarmonyApp(launch, store) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("launches", launches)
    }

    /**
     * A notification or widget tap while the app is open (single top): go to what it links to. Recreating the activity
     * instead would restore the saved screen over the link.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (opensLink(intent.action)) { setIntent(intent); launch = Launch.from(intent); launches++ }
    }
}

/** Intents that should take the reader to a verse or the church screen even when the app is already open. */
fun opensLink(action: String?): Boolean = action == DAILY_LINK || action == CHURCH_LINK

/** What the app was opened for: a notification's verse, or (for automated screenshots) a screen. */
data class Launch(val route: String = Route.TODAY, val reference: String = "", val edition: String = "", val show: String = "") {
    companion object {
        fun from(intent: Intent?): Launch = when {
            intent?.action == DAILY_LINK -> Launch(Route.SCRIPTURE, intent.getStringExtra("reading").orEmpty(), intent.getStringExtra("edition").orEmpty())
            intent?.action == CHURCH_LINK -> Launch(Route.CHURCH, show = "groups")
            intent?.getStringExtra("open") in Route.all -> Launch(intent!!.getStringExtra("open")!!, intent.getStringExtra("reading").orEmpty(), show = intent.getStringExtra("show").orEmpty())
            else -> Launch()
        }
    }
}

object Route {
    const val TODAY = "today"; const val BIBLE = "bible"; const val SONGS = "songs"; const val STUDY = "study"; const val CHURCH = "church"
    const val SCRIPTURE = "scripture"; const val LYRICS = "lyrics"; const val PLANS = "plans"; const val SETTINGS = "settings"; const val NOTES = "notes"; const val PRAYER = "prayer"; const val MEMORY = "memory"
    val tabs = listOf(TODAY, BIBLE, SONGS, STUDY, CHURCH)
    val all = tabs + listOf(SCRIPTURE, LYRICS, PLANS, SETTINGS, NOTES, PRAYER, MEMORY)
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab(Route.TODAY, "Today", Icons.Outlined.WbSunny),
    Tab(Route.BIBLE, "Bible", Icons.AutoMirrored.Outlined.MenuBook),
    Tab(Route.SONGS, "Songs", Icons.Outlined.MusicNote),
    Tab(Route.STUDY, "Study", Icons.Outlined.AutoAwesome),
    Tab(Route.CHURCH, "Church", Icons.Outlined.Church),
)

private fun titleOf(route: String) = when (route) {
    Route.TODAY -> "Divine Harmony"; Route.BIBLE, Route.SCRIPTURE -> "Bible"; Route.SONGS -> "Songs"
    Route.LYRICS -> "Lyrics"; Route.STUDY -> "Study"; Route.CHURCH -> "Church"; Route.PLANS -> "Reading plans"; Route.NOTES -> "My notes"; Route.PRAYER -> "Prayer journal"; Route.MEMORY -> "Memory verses"
    else -> "Settings"
}

@Composable
fun DivineHarmonyApp(launch: Launch = Launch(), shared: ScriptureStore? = null) {
    val context = LocalContext.current.applicationContext
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    var themeMode by rememberSaveable { mutableStateOf(readThemeMode(prefs)) }
    val store = remember { shared ?: ScriptureStore(context) }
    val catalog = scriptureResult(store) { store.editions }
    val editions = catalog?.getOrNull().orEmpty()
    val languages = editions.distinctBy { it.languageTag }
    val installedIds = remember(editions) { editions.map { it.id }.toSet() }
    var language by rememberSaveable { mutableStateOf(prefs.getString(CONTENT_LANGUAGE, null)) }
    var uiChoice by rememberSaveable { mutableStateOf(prefs.getString(Ui.PREF, "auto") ?: "auto") }
    val uiLanguage = Ui.resolve(uiChoice, language)
    Ui.language = uiLanguage
    var choosingLanguage by rememberSaveable { mutableStateOf(false) }
    var dataVersion by remember { mutableIntStateOf(0) } // bumps after a restore so screens re-read storage
    val edition = defaultEdition(editions, language, prefs.getString("edition", null))
    var songCatalog by remember(dataVersion) { mutableStateOf(readSongLibrary(prefs)) }

    LaunchedEffect(editions) { if (editions.isNotEmpty()) withContext(Dispatchers.IO) { runCatching { store.pruneOutdated() } } }
    LaunchedEffect(language) { if (language != null) VerseWidget.refresh(context) }
    // Church news checks stop if the app is force-stopped; set them again when it opens (no-op when already set or off).
    // The daily verse alarm is lost the same way; setting it again only replaces the same alarm.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) {
        runCatching { scheduleChurchCheck(context, restart = false) }
        runCatching { scheduleReminder(context) }
    } }
    // Posts by others that the reader has not opened yet: a count on the Church tab, kept current as checks run.
    val churchPrefs = remember { context.getSharedPreferences(CHURCH_PREFS, 0) }
    var churchChanges by remember { mutableIntStateOf(0) }
    DisposableEffect(churchPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> churchChanges++ }
        churchPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { churchPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var churchUnread by remember { mutableIntStateOf(0) }
    LaunchedEffect(churchChanges, dataVersion) {
        churchUnread = withContext(Dispatchers.IO) { runCatching { ChurchClient(context).unreadPosts().size }.getOrDefault(0) }
    }

    var route by rememberSaveable { mutableStateOf(launch.route) }
    var stack by rememberSaveable { mutableStateOf(if (launch.route == Route.TODAY) listOf<String>() else listOf(Route.TODAY)) }
    var selected by rememberSaveable { mutableStateOf(launch.reference) }
    var routeEdition by rememberSaveable { mutableStateOf(launch.edition) }

    fun open(target: String, key: String = "", editionId: String = "") {
        stack = stack + route; route = target; selected = key; routeEdition = editionId
    }
    fun switchTab(target: String) {
        if (route == target) return
        stack = if (target == Route.TODAY) emptyList() else listOf(Route.TODAY)
        route = target; selected = ""; routeEdition = ""
    }
    fun back() { route = stack.lastOrNull() ?: Route.TODAY; stack = stack.dropLast(1) }
    BackHandler(enabled = route != Route.TODAY) { back() }

    val activeTab = when (route) {
        in Route.tabs -> route
        Route.SCRIPTURE -> if (stack.lastOrNull() == Route.CHURCH) Route.CHURCH else Route.BIBLE
        Route.LYRICS -> if (stack.lastOrNull() == Route.CHURCH) Route.CHURCH else Route.SONGS
        Route.PLANS, Route.NOTES, Route.PRAYER, Route.MEMORY -> Route.TODAY
        else -> stack.lastOrNull { it in Route.tabs } ?: Route.TODAY
    }

    // Undo after a delete: a snackbar; pressing Undo puts the item back and re-reads storage everywhere.
    val snackbars = remember { SnackbarHostState() }
    val shellScope = rememberCoroutineScope()
    val offerUndo: (String, () -> Unit) -> Unit = remember {
        { message, undo ->
            shellScope.launch {
                snackbars.currentSnackbarData?.dismiss()
                val result = snackbars.showSnackbar(message, actionLabel = t("Undo"), duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) { undo(); dataVersion++ }
            }
        }
    }

    // Re-create the screens when the interface language changes, so every string is read again.
    key(uiLanguage) { HarmonyTheme(themeMode) { CompositionLocalProvider(LocalUndo provides offerUndo) {
        if (languages.isNotEmpty() && (languages.none { it.languageTag == language } || choosingLanguage)) {
            ContentLanguageDialog(languages, edition?.languageTag ?: "en", onboarding = languages.none { it.languageTag == language },
                onDismiss = { choosingLanguage = false }) { tag ->
                prefs.edit().putString(CONTENT_LANGUAGE, tag).apply(); language = tag; choosingLanguage = false
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbars) },
            topBar = {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (route !in Route.tabs) IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) }
                    else Spacer(Modifier.width(12.dp))
                    Text(t(titleOf(route)), style = if (route in Route.tabs) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f).padding(vertical = 10.dp).semantics { heading() })
                    if (route in Route.tabs) IconButton(onClick = { open(Route.SETTINGS) }) { Icon(Icons.Outlined.Settings, t("Settings")) }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    tabs.forEach { tab ->
                        val unread = if (tab.route == Route.CHURCH) churchUnread else 0
                        NavigationBarItem(selected = tab.route == activeTab, onClick = { switchTab(tab.route) },
                            icon = {
                                if (unread > 0) BadgedBox(badge = { Badge(containerColor = Harmony.Rose, contentColor = Harmony.OnIndigo) { Text(unreadBadge(unread)) } }) { Icon(tab.icon, null) }
                                else Icon(tab.icon, null)
                            }, label = { Text(t(tab.label)) },
                            modifier = if (unread > 0) Modifier.semantics { stateDescription = unreadDescription(unread) } else Modifier,
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer))
                    }
                }
            },
        ) { padding ->
            val body = Modifier.padding(padding).fillMaxSize()
            if (catalog?.isFailure == true) {
                Column(body.padding(20.dp)) { EmptyState(t("Scripture could not be opened"), t("Free some storage space on this phone, then reopen Divine Harmony.")) }
                return@Scaffold
            }
            when (route) {
                Route.BIBLE, Route.SCRIPTURE -> Box(body.padding(horizontal = 16.dp)) {
                    if (editions.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else OfflineReader(store, editions, if (route == Route.SCRIPTURE) selected else "",
                        routeEdition.ifBlank { edition?.id.orEmpty() }, dataVersion, launch.show)
                }
                else -> Column(body.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                    when (route) {
                        Route.TODAY -> TodayScreen(prefs, store, edition, installedIds, dataVersion, launch.show,
                            openReference = { ref, ed -> open(Route.SCRIPTURE, ref, ed) },
                            openRoute = { r -> if (r in Route.tabs) switchTab(r) else open(r) })
                        Route.SONGS -> SongsScreen(prefs, songCatalog, languages, edition?.languageTag ?: "en",
                            onCatalogChanged = { songCatalog = readSongLibrary(prefs) }) { id -> open(Route.LYRICS, id) }
                        Route.LYRICS -> LyricsScreen(prefs, songCatalog, selected, languages,
                            onCatalogChanged = { songCatalog = readSongLibrary(prefs) }, onDeleted = ::back, show = launch.show)
                        Route.STUDY -> if (edition != null) StudyScreen(store, edition, editions) { p, ed -> open(Route.SCRIPTURE, p.key, ed.id) }
                        Route.CHURCH -> ChurchScreen(prefs, songCatalog, store, edition, editions, launch.show) { target, key, ed -> open(target, key, ed) }
                        Route.PRAYER -> PrayerJournal(prefs, dataVersion)
                        Route.MEMORY -> MemoryVerses(prefs, store, editions, dataVersion, launch.show)
                        Route.NOTES -> NotesScreen(prefs, editions, dataVersion) { ref, ed -> open(Route.SCRIPTURE, ref, ed) }
                        Route.PLANS -> if (edition != null) ReadingPlans(prefs, edition, dataVersion) { ref -> open(Route.SCRIPTURE, ref, edition.id) }
                        Route.SETTINGS -> SettingsScreen(prefs, edition, languages, themeMode, uiChoice, dataVersion, launch.show,
                            setUiLanguage = { uiChoice = it; prefs.edit().putString(Ui.PREF, it).apply() },
                            setTheme = { themeMode = it; prefs.edit().putString("theme", it.name).apply() },
                            chooseLanguage = { choosingLanguage = true },
                            onRestored = { dataVersion++; language = prefs.getString(CONTENT_LANGUAGE, null); themeMode = readThemeMode(prefs)
                                uiChoice = prefs.getString(Ui.PREF, "auto") ?: "auto" })
                    }
                    if (edition == null && route in listOf(Route.STUDY, Route.PLANS)) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    } } }
}

fun readThemeMode(prefs: android.content.SharedPreferences): ThemeMode =
    prefs.getString("theme", null)?.let { name -> ThemeMode.entries.find { it.name == name } }
        ?: if (prefs.contains("dark")) (if (prefs.getBoolean("dark", false)) ThemeMode.DARK else ThemeMode.LIGHT) else ThemeMode.SYSTEM
