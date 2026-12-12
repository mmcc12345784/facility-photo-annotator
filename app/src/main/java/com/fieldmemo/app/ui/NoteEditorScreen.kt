package com.fieldmemo.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.fieldmemo.app.data.Note
import com.fieldmemo.app.data.NoteRepository
import com.fieldmemo.app.data.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.UUID

private data class DrawStroke(val points: MutableList<Offset>, val color: Color, val width: Float)
private data class DrawText(val text: String, val position: Offset)
private data class EditAction(
    val addedStroke: DrawStroke? = null,
    val addedText: DrawText? = null,
    val erasedStrokes: List<DrawStroke> = emptyList()
)

private val annotationColors = listOf(
    Color.Black,
    Color.Red,
    Color.Yellow,
    Color.Blue,
    Color.White
)

private val noteColors = listOf(
    0, 1, 2, 3, 4, 5
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    repository: NoteRepository,
    noteId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<Note?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(0) }
    var pinned by remember { mutableStateOf(false) }
    var archived by remember { mutableStateOf(false) }
    var reminderMillis by remember { mutableStateOf<Long?>(null) }
    var reminderDialogOpen by remember { mutableStateOf(false) }
    var deleteDialogOpen by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf("pen") }
    var penColor by remember { mutableStateOf(Color.Red) }
    var textDialogOpen by remember { mutableStateOf(false) }
    var textToAdd by remember { mutableStateOf("") }
    var pendingTextPosition by remember { mutableStateOf<Offset?>(null) }
    var saveError by remember { mutableStateOf(false) }
    var saveErrorMessage by remember { mutableStateOf("") }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val texts = remember { mutableStateListOf<DrawText>() }
    val undoActions = remember { mutableStateListOf<EditAction>() }
    val redoActions = remember { mutableStateListOf<EditAction>() }
    val erasedDuringGesture = remember { mutableStateListOf<DrawStroke>() }

    LaunchedEffect(noteId) {
        val loaded = repository.getById(noteId)
        note = loaded
        title = loaded?.title.orEmpty()
        body = loaded?.body.orEmpty()
        label = loaded?.label.orEmpty()
        color = loaded?.color ?: 0
        pinned = loaded?.pinned ?: false
        archived = loaded?.archived ?: false
        reminderMillis = loaded?.reminderMillis
        val (savedStrokes, savedTexts) = decodeAnnotations(loaded?.annotationData.orEmpty())
        strokes.clear()
        strokes.addAll(savedStrokes)
        texts.clear()
        texts.addAll(savedTexts)
        undoActions.clear()
        redoActions.clear()
    }

    val photoFile = note?.let { File(it.originalPhotoPath ?: it.photoPath.orEmpty()) }
        ?.takeIf { it.isFile }
    val originalBitmap = remember(photoFile?.absolutePath) {
        photoFile?.let(::decodeOrientedBitmap)
    }

    suspend fun saveAndExit() {
        val current = note ?: return
        val savedStrokes = strokes.toList()
        val savedTexts = texts.toList()
        val savedAnnotations = encodeAnnotations(savedStrokes, savedTexts)
        val annotationsChanged = savedAnnotations != current.annotationData
        val originalPhoto = photoFile?.absolutePath
        val savedPhoto = when {
            !annotationsChanged -> current.photoPath ?: originalPhoto
            savedStrokes.isEmpty() && savedTexts.isEmpty() -> originalPhoto
            originalBitmap != null -> withContext(Dispatchers.IO) {
                flattenAnnotations(context, originalBitmap, current.id, savedStrokes, savedTexts)
            }
            else -> current.photoPath ?: originalPhoto
        }
        repository.save(
            current.copy(
                title = title,
                body = body,
                label = label,
                color = color,
                pinned = pinned,
                archived = archived,
                reminderMillis = reminderMillis,
                photoPath = savedPhoto,
                originalPhotoPath = originalPhoto,
                annotationData = savedAnnotations
            )
        )
        reminderMillis?.let { ReminderScheduler.schedule(context, current.copy(title = title, body = body), it) }
        onBack()
    }

    fun saveChanges() {
        scope.launch {
            try {
                saveAndExit()
            } catch (_: Exception) {
                saveErrorMessage = "메모와 사진을 저장하지 못했습니다. 저장 공간을 확인한 뒤 다시 시도해 주세요."
                saveError = true
            }
        }
    }

    fun updateReminder(timeMillis: Long?) {
        val current = note ?: return
        val updated = current.copy(
            title = title,
            body = body,
            reminderMillis = timeMillis
        )
        scope.launch {
            try {
                repository.save(updated)
                if (timeMillis == null) {
                    ReminderScheduler.cancel(context, current.id)
                } else {
                    ReminderScheduler.schedule(context, updated, timeMillis)
                }
                note = updated
                reminderMillis = timeMillis
            } catch (_: Exception) {
                saveErrorMessage = "메모와 사진을 저장하지 못했습니다. 저장 공간을 확인한 뒤 다시 시도해 주세요."
                saveError = true
            }
        }
    }

    fun chooseReminderTime() {
        val initial = Calendar.getInstance().apply {
            reminderMillis?.let { timeInMillis = it }
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        chosen.set(Calendar.HOUR_OF_DAY, hour)
                        chosen.set(Calendar.MINUTE, minute)
                        chosen.set(Calendar.SECOND, 0)
                        chosen.set(Calendar.MILLISECOND, 0)
                        if (chosen.timeInMillis <= System.currentTimeMillis()) {
                            saveErrorMessage = "알림 시간은 현재보다 늦은 시간으로 설정해 주세요."
                            saveError = true
                        } else {
                            updateReminder(chosen.timeInMillis)
                        }
                    },
                    initial.get(Calendar.HOUR_OF_DAY),
                    initial.get(Calendar.MINUTE),
                    true
                ).show()
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    BackHandler(enabled = note != null) { saveChanges() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("메모") },
                navigationIcon = {
                    IconButton(onClick = { saveChanges() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    IconButton(onClick = { saveChanges() }) {
                        Icon(Icons.Default.Check, contentDescription = "저장")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(keepNoteColors[color]))
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("제목") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                singleLine = true
            )

            if (originalBitmap != null) {
                val aspect = originalBitmap.width.toFloat() / originalBitmap.height.toFloat()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .aspectRatio(aspect)
                        .border(1.dp, Color.Gray, RoundedCornerShape(6.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(tool) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (tool == "pen" || tool == "marker") {
                                            val stroke = DrawStroke(
                                                mutableListOf(
                                                    Offset(start.x / size.width, start.y / size.height)
                                                ),
                                                if (tool == "marker") penColor.copy(alpha = 0.45f) else penColor,
                                                (if (tool == "marker") 24f else 10f) / size.width
                                            )
                                            strokes.add(stroke)
                                            undoActions.add(EditAction(addedStroke = stroke))
                                            redoActions.clear()
                                        } else if (tool == "eraser") {
                                            erasedDuringGesture.clear()
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if ((tool == "pen" || tool == "marker") && strokes.isNotEmpty()) {
                                            strokes.last().points.add(
                                                Offset(
                                                    change.position.x / size.width,
                                                    change.position.y / size.height
                                                )
                                            )
                                        } else if (tool == "eraser") {
                                            val removed = strokes.filter { stroke ->
                                                stroke.points.any {
                                                    (it.x - change.position.x / size.width) *
                                                        (it.x - change.position.x / size.width) +
                                                        (it.y - change.position.y / size.height) *
                                                        (it.y - change.position.y / size.height) < 0.0016f
                                                }
                                            }
                                            erasedDuringGesture.addAll(removed)
                                            strokes.removeAll(removed.toSet())
                                        }
                                    },
                                    onDragEnd = {
                                        if (erasedDuringGesture.isNotEmpty()) {
                                            undoActions.add(
                                                EditAction(erasedStrokes = erasedDuringGesture.toList())
                                            )
                                            redoActions.clear()
                                            erasedDuringGesture.clear()
                                        }
                                    },
                                    onDragCancel = { erasedDuringGesture.clear() }
                                )
                            }
                    ) {
                        drawImage(
                            originalBitmap.asImageBitmap(),
                            dstSize = IntSize(size.width.toInt(), size.height.toInt())
                        )
                        strokes.forEach { stroke ->
                            if (stroke.points.size == 1) {
                                drawCircle(
                                    stroke.color,
                                    radius = stroke.width * size.width / 2,
                                    center = Offset(
                                        stroke.points.first().x * size.width,
                                        stroke.points.first().y * size.height
                                    )
                                )
                            } else {
                                for (i in 0 until stroke.points.lastIndex) {
                                    drawLine(
                                        color = stroke.color,
                                        start = Offset(stroke.points[i].x * size.width, stroke.points[i].y * size.height),
                                        end = Offset(stroke.points[i + 1].x * size.width, stroke.points[i + 1].y * size.height),
                                        strokeWidth = stroke.width * size.width,
                                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                                    )
                                }
                            }
                        }
                        texts.forEach { item ->
                            drawContext.canvas.nativeCanvas.drawText(
                                item.text,
                                item.position.x * size.width,
                                item.position.y * size.height,
                                Paint().apply {
                                    isAntiAlias = true
                                    textSize = size.width * 0.045f
                                    color = android.graphics.Color.RED
                                    isFakeBoldText = true
                                }
                            )
                        }
                    }

                    if (tool == "text") {
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                                detectTapGestures(onTap = { position ->
                                    textToAdd = ""
                                    pendingTextPosition =
                                        Offset(position.x / size.width, position.y / size.height)
                                    textDialogOpen = true
                                })
                            }
                        ) {}
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { tool = "pen" }) {
                    Icon(Icons.Default.Edit, contentDescription = "펜")
                }
                IconButton(onClick = { tool = "marker" }) {
                    Icon(Icons.Default.Highlight, contentDescription = "마커")
                }
                IconButton(onClick = { tool = "eraser" }) {
                    Icon(Icons.Default.Delete, contentDescription = "지우개")
                }
                IconButton(onClick = { tool = "text"; textDialogOpen = false }) {
                    Icon(Icons.Default.TextFields, contentDescription = "텍스트")
                }
                IconButton(onClick = {
                    if (undoActions.isNotEmpty()) {
                        val action = undoActions.removeAt(undoActions.lastIndex)
                        action.addedStroke?.let(strokes::remove)
                        action.addedText?.let(texts::remove)
                        strokes.addAll(action.erasedStrokes)
                        redoActions.add(action)
                    }
                }) {
                    Icon(Icons.Default.Undo, contentDescription = "실행 취소")
                }
                IconButton(onClick = {
                    if (redoActions.isNotEmpty()) {
                        val action = redoActions.removeAt(redoActions.lastIndex)
                        action.addedStroke?.let(strokes::add)
                        action.addedText?.let(texts::add)
                        strokes.removeAll(action.erasedStrokes.toSet())
                        undoActions.add(action)
                    }
                }) {
                    Icon(Icons.Default.Redo, contentDescription = "다시 실행")
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(annotationColors) { selected ->
                    IconButton(onClick = { penColor = selected }) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .background(selected, CircleShape)
                                .border(
                                    if (penColor == selected) 3.dp else 1.dp,
                                    Color.DarkGray,
                                    CircleShape
                                )
                        )
                    }
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(noteColors) { selected ->
                    IconButton(onClick = { color = selected }) {
                        Box(
                            Modifier.size(34.dp).background(
                                Color(keepNoteColors[selected]), CircleShape
                            ).border(
                                if (color == selected) 2.dp else 1.dp,
                                Color.Gray,
                                CircleShape
                            )
                        )
                    }
                }
            }

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                placeholder = { Text("메모") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 120.dp)
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = { Text("라벨") },
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                singleLine = true
            )

            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                IconButton(onClick = { reminderDialogOpen = true }) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = "알림",
                        tint = if (reminderMillis != null) Color.Blue else Color.Gray
                    )
                }
                IconButton(onClick = { pinned = !pinned }) {
                    Icon(Icons.Default.PushPin, contentDescription = "고정", tint = if (pinned) Color.Blue else Color.Gray)
                }
                IconButton(onClick = { archived = !archived }) {
                    Icon(Icons.Default.Archive, contentDescription = "보관", tint = if (archived) Color.Blue else Color.Gray)
                }
                IconButton(onClick = {
                    deleteDialogOpen = true
                }) {
                    Icon(Icons.Default.Delete, contentDescription = "삭제")
                }
            }
        }
    }

    if (reminderDialogOpen) {
        AlertDialog(
            onDismissRequest = { reminderDialogOpen = false },
            title = { Text("알림") },
            text = {
                Text(
                    reminderMillis?.let {
                        DateFormat.getDateTimeInstance().format(Date(it))
                    } ?: "알림이 설정되지 않았습니다."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    reminderDialogOpen = false
                    chooseReminderTime()
                }) { Text("시간 설정") }
            },
            dismissButton = {
                TextButton(onClick = {
                    reminderDialogOpen = false
                    if (reminderMillis != null) updateReminder(null)
                }) { Text(if (reminderMillis != null) "해제" else "닫기") }
            }
        )
    }

    if (deleteDialogOpen) {
        AlertDialog(
            onDismissRequest = { deleteDialogOpen = false },
            title = { Text("메모 삭제") },
            text = { Text("이 메모와 사진을 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    deleteDialogOpen = false
                    scope.launch {
                        note?.let {
                            ReminderScheduler.cancel(context, it.id)
                            repository.delete(it)
                        }
                        onBack()
                    }
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogOpen = false }) { Text("취소") }
            }
        )
    }

    if (textDialogOpen) {
        AlertDialog(
            onDismissRequest = {
                textDialogOpen = false
                pendingTextPosition = null
            },
            title = { Text("텍스트 추가") },
            text = {
                OutlinedTextField(
                    value = textToAdd,
                    onValueChange = { textToAdd = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val position = pendingTextPosition
                    if (position != null && textToAdd.isNotBlank()) {
                        val text = DrawText(textToAdd, position)
                        texts.add(text)
                        undoActions.add(EditAction(addedText = text))
                        redoActions.clear()
                    }
                    textDialogOpen = false
                    pendingTextPosition = null
                }) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = {
                    textDialogOpen = false
                    pendingTextPosition = null
                }) { Text("취소") }
            }
        )
    }

    if (saveError) {
        AlertDialog(
            onDismissRequest = { saveError = false },
            title = { Text("저장하지 못했습니다") },
            text = { Text(saveErrorMessage) },
            confirmButton = {
                TextButton(onClick = { saveError = false }) { Text("확인") }
            }
        )
    }
}

private val keepNoteColors = listOf(
    0xFFFFFFFF, 0xFFFFCDD2, 0xFFFFF9C4, 0xFFC8E6C9, 0xFFBBDEFB, 0xFFE1BEE7
)

private fun decodeOrientedBitmap(file: File): Bitmap? {
    val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
    val orientation = ExifInterface(file.absolutePath).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
    )
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return bitmap
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
        if (it !== bitmap) bitmap.recycle()
    }
}

private fun flattenAnnotations(
    context: android.content.Context,
    source: Bitmap,
    noteId: String,
    strokes: List<DrawStroke>,
    texts: List<DrawText>
): String {
    val result = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(result)
    val paint = Paint().apply {
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    strokes.forEach { stroke ->
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke.width * result.width
        paint.color = stroke.color.toArgb()
        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(
                p.x * result.width,
                p.y * result.height,
                paint.strokeWidth / 2,
                paint
            )
        } else {
            for (i in 0 until stroke.points.lastIndex) {
                val a = stroke.points[i]
                val b = stroke.points[i + 1]
                canvas.drawLine(
                    a.x * result.width,
                    a.y * result.height,
                    b.x * result.width,
                    b.y * result.height,
                    paint
                )
            }
        }
    }

    val textPaint = Paint().apply {
        isAntiAlias = true
        textSize = result.width * 0.045f
        color = android.graphics.Color.RED
        isFakeBoldText = true
    }
    texts.forEach {
        if (it.text.isNotBlank()) {
            canvas.drawText(
                it.text,
                it.position.x * result.width,
                it.position.y * result.height,
                textPaint
            )
        }
    }

    val output = File(context.filesDir, "photos/$noteId-${UUID.randomUUID()}-annotated.jpg")
    output.parentFile?.mkdirs()
    FileOutputStream(output).use {
        check(result.compress(Bitmap.CompressFormat.JPEG, 92, it)) { "Could not encode annotated image" }
    }
    return output.absolutePath
}

private fun encodeAnnotations(strokes: List<DrawStroke>, texts: List<DrawText>): String =
    JSONObject().apply {
        put("strokes", JSONArray().apply {
            strokes.forEach { stroke ->
                put(JSONObject().apply {
                    put("color", stroke.color.toArgb())
                    put("width", stroke.width)
                    put("points", JSONArray().apply {
                        stroke.points.forEach { point ->
                            put(JSONArray().put(point.x).put(point.y))
                        }
                    })
                })
            }
        })
        put("texts", JSONArray().apply {
            texts.forEach { item ->
                put(JSONObject().apply {
                    put("text", item.text)
                    put("x", item.position.x)
                    put("y", item.position.y)
                })
            }
        })
    }.toString()

private fun decodeAnnotations(json: String): Pair<List<DrawStroke>, List<DrawText>> {
    if (json.isBlank()) return emptyList<DrawStroke>() to emptyList()
    val root = JSONObject(json)
    val strokes = buildList {
        val saved = root.optJSONArray("strokes") ?: JSONArray()
        for (i in 0 until saved.length()) {
            val item = saved.getJSONObject(i)
            val points = item.getJSONArray("points")
            add(
                DrawStroke(
                    points = buildList {
                        for (j in 0 until points.length()) {
                            val point = points.getJSONArray(j)
                            add(Offset(point.getDouble(0).toFloat(), point.getDouble(1).toFloat()))
                        }
                    }.toMutableList(),
                    color = Color(item.optInt("color", android.graphics.Color.RED)),
                    width = item.optDouble("width", 10.0).toFloat()
                )
            )
        }
    }
    val texts = buildList {
        val saved = root.optJSONArray("texts") ?: JSONArray()
        for (i in 0 until saved.length()) {
            val item = saved.getJSONObject(i)
            add(
                DrawText(
                    text = item.optString("text"),
                    position = Offset(
                        item.optDouble("x").toFloat(),
                        item.optDouble("y").toFloat()
                    )
                )
            )
        }
    }
    return strokes to texts
}
