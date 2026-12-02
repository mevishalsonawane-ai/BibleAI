package org.bibleai

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun GroupDirectory(role: Role, changeRole: (Role) -> Unit, members: Set<String>, save: (Set<String>) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    Text("Member directory", style = MaterialTheme.typography.headlineSmall)
    Text("Local group preview · ${members.size} members", style = MaterialTheme.typography.labelLarge)
    Choice("Preview role", Role.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) },
        role.name.lowercase().replaceFirstChar(Char::uppercase)) { changeRole(Role.entries[it]) }
    if (canAddMember(role)) Button(onClick = { name = ""; adding = true }) { Text("Add member") }
    if (members.size > 5 || filter.isNotBlank()) OutlinedTextField(filter, { filter = it }, label = { Text("Find member") })
    val shown = members.filter { it.contains(filter.trim(), true) }.sorted()
    if (shown.isEmpty()) Text(if (members.isEmpty()) "No members added yet" else "No matching members")
    shown.forEach { member ->
        ListItem(headlineContent = { Text(member) }, leadingContent = {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(member.take(1).uppercase(), Modifier.padding(10.dp))
            }
        }, trailingContent = { if (canAddMember(role)) TextButton(onClick = { removing = member }) { Text("Remove") } })
    }
    if (adding && canAddMember(role)) {
        val duplicate = members.any { it.equals(name.trim(), true) }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text("Add member") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") },
                isError = duplicate, supportingText = { if (duplicate) Text("Already in your directory") }) },
            confirmButton = { Button(enabled = name.isNotBlank() && !duplicate, onClick = { save(members + name.trim()); adding = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } })
    }
    if (removing.isNotEmpty() && canAddMember(role)) AlertDialog(onDismissRequest = { removing = "" },
        title = { Text("Remove $removing from this directory?") },
        confirmButton = { TextButton(onClick = { save(members - removing); removing = "" }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { removing = "" }) { Text("Keep member") } })
}
