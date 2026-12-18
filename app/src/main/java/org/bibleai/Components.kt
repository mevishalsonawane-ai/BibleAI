package org.bibleai

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads data off the main thread, keyed like remember(). Null while loading. */
@Composable
fun <T> scriptureResult(vararg keys: Any?, fetch: () -> T): Result<T>? {
    var result by remember(*keys) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(*keys) {
        result = try { Result.success(withContext(Dispatchers.IO) { fetch() }) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }
    return result
}

/** The brass "lamp" rule: marks where the reader is. Used for the current verse and live steps. */
@Composable
fun LampBar(modifier: Modifier = Modifier, width: Dp = 3.dp) {
    Box(modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(LocalHarmony.current.lamp))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

/** A plain list row: the default way to show a destination or an item. */
@Composable
fun NavRow(title: String, detail: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier,
           titleStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
           trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                    Icon(icon, null, Modifier.padding(9.dp).size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
            }
            // With a large system font a button beside the text leaves the title one word per line, so it goes below.
            val below = trailing != null && trailingBelow(androidx.compose.ui.platform.LocalDensity.current.fontScale)
            Column(Modifier.weight(1f)) {
                Text(title, style = titleStyle)
                if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (below) Box(Modifier.padding(top = 4.dp)) { trailing!!() }
            }
            if (trailing == null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
            else if (!below) trailing()
        }
    }
}

/** A row's button moves under its text from one and a half times the normal system font size. */
fun trailingBelow(fontScale: Float): Boolean = fontScale >= 1.5f

@Composable
fun EmptyState(title: String, detail: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.invoke()
    }
}

@Composable
fun Choice(label: String, options: List<String>, current: String, choose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(start = 16.dp, end = 8.dp)) {
            Text("$label: $current")
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, name -> DropdownMenuItem(text = { Text(name) }, onClick = { open = false; choose(i) }) }
        }
    }
}

/** Segmented control for two to four exclusive views. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Segments(options: List<String>, selected: Int, modifier: Modifier = Modifier, choose: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(selected = i == selected, onClick = { choose(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size)) {
                // Two lines, so a long Hindi or Marathi label or a large system font is not cut off mid-word.
                Text(label, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** Bottom sheet scaffold used for every secondary panel instead of stacked dialogs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
            content()
        }
    }
}
