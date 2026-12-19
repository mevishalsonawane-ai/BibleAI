package org.bibleai

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Preview and share a verse as an image card. */
@Composable
fun VerseCardSheet(text: String, reference: String, editionLabel: String, languageTag: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var style by remember { mutableStateOf(CardStyle.INDIGO) }
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(style, text) {
        bitmap = null
        bitmap = withContext(Dispatchers.Default) { runCatching { VerseImage.render(context, text, reference, editionLabel, languageTag, style) }.getOrNull() }
    }
    Sheet(t("Share as an image"), onDismiss) {
        Box(Modifier.fillMaxWidth().aspectRatio(1080f / 1350f).clip(MaterialTheme.shapes.large)) {
            bitmap?.let { Image(it.asImageBitmap(), t("Preview of {0}", reference), Modifier.fillMaxSize()) }
                ?: CircularProgressIndicator(Modifier.padding(40.dp))
        }
        Segments(CardStyle.entries.map { t(it.label) }, style.ordinal, Modifier.padding(top = 12.dp)) { style = CardStyle.entries[it] }
        Button(enabled = bitmap != null, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), onClick = {
            bitmap?.let { VerseImage.share(context, it, "$reference · $editionLabel") }
            onDismiss()
        }) { Text(t("Share image")) }
    }
}
