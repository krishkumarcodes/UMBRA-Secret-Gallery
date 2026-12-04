package com.example.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)]
)
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)

@Immutable
@Entity(
    tableName = "media_tag_cross_ref",
    primaryKeys = ["mediaId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaItem::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Tag::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["tagId"])]
)
data class MediaTagCrossRef(
    val mediaId: Long,
    val tagId: Long
)

@Immutable
@Entity(
    tableName = "collage_items",
    indices = [Index(value = ["albumId"])]
)
data class CollageItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val albumId: Long,
    val mediaId: Long? = null, // null when sticker-only label
    val x: Float = 0.5f, // normalized 0..1 of canvas width
    val y: Float = 0.5f, // normalized 0..1 of canvas height
    val scale: Float = 1.0f,
    val rotation: Float = 0f,
    val z: Int = 0,
    val label: String = "",
    val emoji: String = ""
)
