package com.fieldmemo.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fieldmemo.app.data.Note
import com.fieldmemo.app.data.NoteRepository
import java.io.File
import kotlinx.coroutines.launch

private val keepColors = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFFFCDD2),
    Color(0xFFFFF9C4),
    Color(0xFFC8E6C9),
    Color(0xFFBBDEFB),
    Color(0xFFE1BEE7)
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NoteListScreen(
    repository: NoteRepository,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var showArchive by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val notes by (
        if (showArchive) repository.archivedNotes() else repository.activeNotes()
    ).collectAsStateWithLifecycle(initialValue = emptyList())

    val filtered = notes.filter {
        it.title.contains(search, ignoreCase = true) ||
            it.body.contains(search, ignoreCase = true) ||
            it.label.contains(search, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("메모 검색") },
                    singleLine = true
                )
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        if (showArchive) "보관함" else "메모",
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = { showArchive = !showArchive },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = "보관함")
                    }
                }
            }
        },
        floatingActionButton = {
            if (!showArchive) {
                FloatingActionButton(onClick = onCreate) {
                    Icon(Icons.Default.Add, contentDescription = "새 메모")
                }
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { note ->
                NoteCard(
                    note = note,
                    onOpen = { onOpen(note.id) },
                    onPin = {
                        scope.launch { repository.save(note.copy(pinned = !note.pinned)) }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    onOpen: () -> Unit,
    onPin: () -> Unit
) {
    val color = keepColors.getOrElse(note.color) { keepColors.first() }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onPin)
    ) {
        Column(Modifier.background(color).padding(10.dp)) {
            if (!note.photoPath.isNullOrBlank() && File(note.photoPath).exists()) {
                AsyncImage(
                    model = File(note.photoPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                )
            }
            if (note.title.isNotBlank()) {
                Text(note.title, modifier = Modifier.padding(top = 6.dp))
            }
            if (note.body.isNotBlank()) {
                Text(note.body, modifier = Modifier.padding(top = 4.dp))
            }
            if (note.pinned) {
                Icon(
                    Icons.Default.PushPin,
                    contentDescription = "고정",
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}
