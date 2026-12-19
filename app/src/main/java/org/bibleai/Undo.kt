package org.bibleai

import androidx.compose.runtime.staticCompositionLocalOf

/*
 * Undo for deletes. A screen that deletes something calls LocalUndo.current(message) { put it back }.
 * The app shell shows a snackbar with "Undo"; when it is pressed it runs the lambda and then re-reads
 * storage everywhere (as after a restore), so the lambda only has to write preferences.
 *
 * The lambda must read the current saved list rather than a list captured when the item was deleted:
 * the reader may have changed something else while the snackbar was showing.
 */
val LocalUndo = staticCompositionLocalOf<(String, () -> Unit) -> Unit> { { _, _ -> } }

/** [list] with [item] put back at [index] (or at the end when the list has since become shorter), unless it is already there. */
fun <T> restoreAt(list: List<T>, item: T, index: Int): List<T> =
    if (item in list) list else list.toMutableList().apply { add(index.coerceIn(0, size), item) }

/** Like [restoreAt], for items that may have changed since: an item with the same [id] counts as already there. */
fun <T, K> restoreAtBy(list: List<T>, item: T, index: Int, id: (T) -> K): List<T> =
    if (list.any { id(it) == id(item) }) list else restoreAt(list, item, index)
