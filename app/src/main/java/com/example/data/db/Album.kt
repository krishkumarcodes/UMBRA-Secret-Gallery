package com.example.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

@Immutable
@Entity(tableName = "albums")
data class Album(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val coverMediaId: Long? = null,
    val backgroundType: String = AlbumBgType.INHERIT, // inherit | solid | aurora | image | gradient
    val backgroundRef: String = "",
    val blur: Float = 36f,
    val dim: Float = 45f,
    val colorTag: Int = 0xFF2C2C35.toInt(),
    val pinned: Boolean = false,
    val sortOrder: Int = 0,
    val locked: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

object AlbumBgType {
    const val INHERIT = "inherit"
    const val SOLID = "solid"
    const val AURORA = "aurora"
    const val IMAGE = "image"
    const val GRADIENT = "gradient"
}
