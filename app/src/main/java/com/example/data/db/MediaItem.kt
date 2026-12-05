package com.example.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["isTrashed"]),
        Index(value = ["isFavorite"]),
        Index(value = ["hash"]),
        Index(value = ["dateTaken"]),
        Index(value = ["dateImported"]),
        Index(value = ["type"]),
        Index(value = ["size"]),
        Index(value = ["trashedAt"])
    ]
)
data class MediaItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val originalName: String,
    val mime: String,
    val type: String, // "image" | "video" | "other"
    val extension: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val duration: Long = 0L, // ms for video
    val dateTaken: Long,
    val dateImported: Long,
    val albumId: Long? = null, // null = Unsorted
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val hash: String = "",
    val phash: Long = 0L,
    val tags: String = "", // comma-separated quick search tags
    val dominantColor: Int = 0xFF16161C.toInt(),
    val paletteJson: String = "{}", // {"vibrant":..., "muted":..., "dominant":...}
    val lastPlayedPosition: Long = 0L,
    val locked: Boolean = false,
    val encrypted: Boolean = false,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val blurScore: Float = 1.0f // higher = sharper
)

object MediaType {
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val OTHER = "other"
}
