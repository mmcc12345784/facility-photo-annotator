package com.fieldmemo.app.data

import android.content.Context

class NoteRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).noteDao()

    fun activeNotes() = dao.activeNotes()
    fun archivedNotes() = dao.archivedNotes()
    suspend fun getById(id: String) = dao.getById(id)
    suspend fun save(note: Note) {
        val previous = dao.getById(note.id)
        val updated = note.copy(updatedAt = System.currentTimeMillis())
        dao.save(updated)
        if (previous?.photoPath != updated.photoPath &&
            previous?.photoPath != previous?.originalPhotoPath
        ) {
            previous?.photoPath?.let(::deleteManagedPhoto)
        }
    }

    suspend fun delete(note: Note) {
        dao.delete(note)
        val paths = listOfNotNull(note.photoPath, note.originalPhotoPath).distinct()
        paths.forEach(::deleteManagedPhoto)
        val photoDirectory = java.io.File(appContext.filesDir, "photos").canonicalFile
        photoDirectory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("${note.id}-") }
            ?.forEach { it.delete() }
    }

    private fun deleteManagedPhoto(path: String) {
        val photoDirectory = java.io.File(appContext.filesDir, "photos").canonicalFile
        val file = java.io.File(path).canonicalFile
        if (file.parentFile == photoDirectory && file.isFile) file.delete()
    }
}
