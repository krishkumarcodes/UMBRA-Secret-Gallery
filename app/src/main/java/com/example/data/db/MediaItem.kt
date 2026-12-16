package com.example.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.security.ShieldScrambler

object StorageMode {
    const val PLAIN = 0
    const val SHIELD = 1
    const val AES = 2
}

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
        Index(value = ["trashedAt"]),
        Index(value = ["storageMode"])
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
    val blurScore: Float = 1.0f, // higher = sharper
    val storageMode: Int = StorageMode.PLAIN,
    val shieldSeed: ByteArray = ByteArray(0),
    val shieldRegion: Int = ShieldScrambler.DEFAULT_SHIELD_REGION,
    val physicalName: String = ""
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MediaItem) return false
        return id == other.id &&
            uuid == other.uuid &&
            originalName == other.originalName &&
            mime == other.mime &&
            type == other.type &&
            extension == other.extension &&
            size == other.size &&
            width == other.width &&
            height == other.height &&
            duration == other.duration &&
            dateTaken == other.dateTaken &&
            dateImported == other.dateImported &&
            albumId == other.albumId &&
            isFavorite == other.isFavorite &&
            isTrashed == other.isTrashed &&
            trashedAt == other.trashedAt &&
            hash == other.hash &&
            phash == other.phash &&
            tags == other.tags &&
            dominantColor == other.dominantColor &&
            paletteJson == other.paletteJson &&
            lastPlayedPosition == other.lastPlayedPosition &&
            locked == other.locked &&
            encrypted == other.encrypted &&
            gpsLat == other.gpsLat &&
            gpsLon == other.gpsLon &&
            blurScore == other.blurScore &&
            storageMode == other.storageMode &&
            shieldSeed.contentEquals(other.shieldSeed) &&
            shieldRegion == other.shieldRegion &&
            physicalName == other.physicalName
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + uuid.hashCode()
        result = 31 * result + originalName.hashCode()
        result = 31 * result + mime.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + extension.hashCode()
        result = 31 * result + size.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + duration.hashCode()
        result = 31 * result + dateTaken.hashCode()
        result = 31 * result + dateImported.hashCode()
        result = 31 * result + (albumId?.hashCode() ?: 0)
        result = 31 * result + isFavorite.hashCode()
        result = 31 * result + isTrashed.hashCode()
        result = 31 * result + (trashedAt?.hashCode() ?: 0)
        result = 31 * result + hash.hashCode()
        result = 31 * result + phash.hashCode()
        result = 31 * result + tags.hashCode()
        result = 31 * result + dominantColor
        result = 31 * result + paletteJson.hashCode()
        result = 31 * result + lastPlayedPosition.hashCode()
        result = 31 * result + locked.hashCode()
        result = 31 * result + encrypted.hashCode()
        result = 31 * result + (gpsLat?.hashCode() ?: 0)
        result = 31 * result + (gpsLon?.hashCode() ?: 0)
        result = 31 * result + blurScore.hashCode()
        result = 31 * result + storageMode
        result = 31 * result + shieldSeed.contentHashCode()
        result = 31 * result + shieldRegion
        result = 31 * result + physicalName.hashCode()
        return result
    }
}

@Fts4(contentEntity = MediaItem::class)
@Entity(tableName = "media_fts")
data class MediaFts(
    val originalName: String,
    val tags: String
)

object MediaType {
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val OTHER = "other"
}
