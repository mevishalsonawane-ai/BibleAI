package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionSheet(title: String, groups: Map<String, List<String>>, close: () -> Unit, choose: (String) -> Unit) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    val filtered = groups.mapValues { (_, options) -> options.filter { it.contains(query.trim(), true) || t(it).contains(query.trim(), true) } }.filterValues { it.isNotEmpty() }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (groups.values.sumOf { it.size } > 10) OutlinedTextField(query, { query = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("Search options")) })
            if (filtered.isEmpty()) Text(t("No matching options"))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(bottom = 20.dp)) {
                filtered.forEach { (heading, options) ->
                    if (heading.isNotEmpty()) item { Text(t(heading), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                    items(options) { option ->
                        TextButton(onClick = { choose(option) }, modifier = Modifier.fillMaxWidth()) {
                            Text(t(option), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}
