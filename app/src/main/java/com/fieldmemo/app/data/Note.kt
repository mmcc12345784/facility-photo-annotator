package com.fieldmemo.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey val id: String,
    val title: String = "",
    val body: String = "",
    val photoPath: String? = null,
    val originalPhotoPath: String? = null,
    val annotationData: String = "",
    val color: Int = 0,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val label: String = "",
    val reminderMillis: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
