package org.bibleai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

const val CONTENT_LANGUAGE = "content-language"

fun defaultEdition(editions: List<Edition>, language: String?, previousId: String?): Edition? {
    val previous = editions.find { it.id == previousId }
    val matching = editions.filter { it.languageTag == language }
    return when {
        matching.isEmpty() -> previous ?: editions.firstOrNull()
        previous in matching -> previous
        else -> matching.first()
    }
}

@Composable
fun ContentLanguageDialog(
    languages: List<Edition>,
    suggested: String,
    onboarding: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var selection by rememberSaveable { mutableStateOf(suggested) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onboarding) stringResource(R.string.app_name) else t("Default content language")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(t("Choose a default language for the Bible and worship songs."))
                languages.forEach { edition ->
                    FilterChip(
                        modifier = Modifier.fillMaxWidth(),
                        selected = selection == edition.languageTag,
                        onClick = { selection = edition.languageTag },
                        label = { Text(edition.language, fontFamily = contentFont(edition.languageTag)) },
                    )
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(selection) }) { Text(if (onboarding) t("Continue") else t("Save")) } },
        dismissButton = {
            if (!onboarding) TextButton(onClick = onDismiss) { Text(t("Cancel")) }
        },
    )
}
