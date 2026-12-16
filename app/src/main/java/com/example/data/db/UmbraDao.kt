package com.example.data.db

import androidx.compose.runtime.Immutable
import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Immutable
data class AlbumWithStats(
    val id: Long,
    val name: String,
    val description: String,
    val coverMediaId: Long?,
    val backgroundType: String,
    val backgroundRef: String,
    val blur: Float,
    val dim: Float,
    val colorTag: Int,
    val pinned: Boolean,
    val sortOrder: Int,
    val locked: Boolean,
    val pinHash: String,
    val pinSalt: String,
    val createdAt: Long,
    val itemCount: Int,
    val totalSize: Long,
    val latestDate: Long?
)

@Dao
interface UmbraDao {

    // Media Queries
    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateTaken DESC, id DESC")
    fun observeAllActiveMedia(): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateTaken DESC, id DESC")
    fun pagingAllActiveMedia(): PagingSource<Int, MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateTaken ASC, id ASC")
    fun pagingAllActiveOldest(): PagingSource<Int, MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY LOWER(originalName) ASC, id DESC")
    fun pagingAllActiveName(): PagingSource<Int, MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY size DESC, id DESC")
    fun pagingAllActiveSize(): PagingSource<Int, MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateImported DESC, id DESC")
    fun pagingAllActiveImported(): PagingSource<Int, MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY type ASC, dateTaken DESC, id DESC")
    fun pagingAllActiveType(): PagingSource<Int, MediaItem>

    @Query(
        """
        SELECT m.* FROM media_items m
        INNER JOIN media_fts f ON m.id = f.rowid
        WHERE m.isTrashed = 0 AND media_fts MATCH :query
        ORDER BY m.dateTaken DESC, m.id DESC
        """
    )
    suspend fun searchActiveMediaFts(query: String): List<MediaItem>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 AND isFavorite = 1 ORDER BY dateTaken DESC, id DESC")
    fun observeFavorites(): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 ORDER BY trashedAt DESC, id DESC")
    fun observeTrashed(): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 AND albumId = :albumId ORDER BY dateTaken DESC, id DESC")
    fun observeAlbumMedia(albumId: Long): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateImported DESC, id DESC LIMIT :limit")
    fun observeRecentMedia(limit: Int): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    fun observeMediaById(id: Long): Flow<MediaItem?>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaById(id: Long): MediaItem?

    @Query("SELECT * FROM media_items WHERE hash = :hash AND isTrashed = 0 LIMIT 1")
    suspend fun findByHash(hash: String): MediaItem?

    @Query("SELECT * FROM media_items WHERE isTrashed = 0")
    suspend fun getAllActiveMediaOnce(): List<MediaItem>

    @Query("SELECT * FROM media_items")
    suspend fun getAllMediaIncludingTrashedOnce(): List<MediaItem>

    @Query("SELECT COUNT(*) FROM media_items WHERE isTrashed = 0")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_items WHERE isTrashed = 0 AND type = 'image'")
    fun observePhotoCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_items WHERE isTrashed = 0 AND type = 'video'")
    fun observeVideoCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_items WHERE isTrashed = 0 AND isFavorite = 1")
    fun observeFavoriteCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_items WHERE isTrashed = 1")
    fun observeTrashCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(size), 0) FROM media_items")
    fun observeTotalStorageBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(item: MediaItem): Long

    @Update
    suspend fun updateMedia(item: MediaItem)

    @Delete
    suspend fun deleteMedia(item: MediaItem)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteMediaByIds(ids: List<Long>)

    @Query("UPDATE media_items SET isTrashed = 1, trashedAt = :timestamp WHERE id IN (:ids)")
    suspend fun moveToTrash(ids: List<Long>, timestamp: Long)

    @Query("UPDATE media_items SET isTrashed = 0, trashedAt = NULL WHERE id IN (:ids)")
    suspend fun restoreFromTrash(ids: List<Long>)

    @Query("DELETE FROM media_items WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun purgeExpiredTrash(cutoffMs: Long): Int

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun getExpiredTrash(cutoffMs: Long): List<MediaItem>

    @Query("UPDATE media_items SET albumId = :albumId WHERE id IN (:ids)")
    suspend fun moveMediaToAlbum(ids: List<Long>, albumId: Long?)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavorites(ids: List<Long>, favorite: Boolean)

    @Query("UPDATE media_items SET lastPlayedPosition = :positionMs WHERE id = :mediaId")
    suspend fun updatePlaybackPosition(mediaId: Long, positionMs: Long)

    @Query("UPDATE media_items SET originalName = :newName WHERE id = :mediaId")
    suspend fun renameMedia(mediaId: Long, newName: String)

    @Query("UPDATE media_items SET tags = :tags WHERE id = :mediaId")
    suspend fun updateMediaTags(mediaId: Long, tags: String)

    // Shield & Storage Migration Queries
    @Query(
        """
        SELECT * FROM media_items
        WHERE storageMode != :targetMode OR physicalName = ''
        ORDER BY id ASC
        LIMIT :limit
        """
    )
    suspend fun getMediaNeedingStorageMigration(targetMode: Int, limit: Int): List<MediaItem>

    @Query("SELECT COUNT(*) FROM media_items WHERE storageMode != :targetMode OR physicalName = ''")
    suspend fun countMediaNeedingStorageMigration(targetMode: Int): Int

    @Query("SELECT COUNT(*) FROM media_items")
    suspend fun countAllMediaRows(): Int

    @Query("SELECT physicalName FROM media_items WHERE physicalName != ''")
    suspend fun getAllPhysicalNames(): List<String>

    @Query(
        """
        UPDATE media_items
        SET storageMode = :storageMode,
            shieldSeed = :shieldSeed,
            shieldRegion = :shieldRegion,
            physicalName = :physicalName,
            encrypted = :encrypted,
            size = :size
        WHERE id = :id
        """
    )
    suspend fun updateMediaStorageFields(
        id: Long,
        storageMode: Int,
        shieldSeed: ByteArray,
        shieldRegion: Int,
        physicalName: String,
        encrypted: Boolean,
        size: Long
    )

    @androidx.room.Transaction
    suspend fun commitStorageMigrationRow(
        id: Long,
        storageMode: Int,
        shieldSeed: ByteArray,
        shieldRegion: Int,
        physicalName: String,
        encrypted: Boolean,
        size: Long
    ) {
        updateMediaStorageFields(id, storageMode, shieldSeed, shieldRegion, physicalName, encrypted, size)
    }

    // Album Queries
    @Query(
        """
        SELECT a.*,
            (SELECT COUNT(*) FROM media_items m WHERE m.albumId = a.id AND m.isTrashed = 0) AS itemCount,
            (SELECT COALESCE(SUM(m.size), 0) FROM media_items m WHERE m.albumId = a.id AND m.isTrashed = 0) AS totalSize,
            (SELECT MAX(m.dateTaken) FROM media_items m WHERE m.albumId = a.id AND m.isTrashed = 0) AS latestDate
        FROM albums a
        ORDER BY a.pinned DESC, a.sortOrder ASC, a.createdAt DESC, a.id DESC
        """
    )
    fun observeAlbumsWithStats(): Flow<List<AlbumWithStats>>

    @Query("SELECT * FROM albums ORDER BY pinned DESC, sortOrder ASC, createdAt DESC, id DESC")
    suspend fun getAllAlbumsOnce(): List<Album>

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    fun observeAlbumById(id: Long): Flow<Album?>

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    suspend fun getAlbumById(id: Long): Album?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbum(album: Album): Long

    @Update
    suspend fun updateAlbum(album: Album)

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbumById(albumId: Long)

    @Query("UPDATE media_items SET albumId = NULL WHERE albumId = :albumId")
    suspend fun detachMediaFromAlbum(albumId: Long)

    // Collage Queries
    @Query("SELECT * FROM collage_items WHERE albumId = :albumId ORDER BY z ASC, id ASC")
    fun observeCollageItems(albumId: Long): Flow<List<CollageItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollageItem(item: CollageItem): Long

    @Update
    suspend fun updateCollageItem(item: CollageItem)

    @Query("DELETE FROM collage_items WHERE id = :id")
    suspend fun deleteCollageItem(id: Long)

    @Query("DELETE FROM collage_items WHERE albumId = :albumId")
    suspend fun clearCollageForAlbum(albumId: Long)

    // Tags
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAllTags(): Flow<List<Tag>>

    @Query(
        """
        SELECT t.name FROM tags t
        INNER JOIN media_tag_cross_ref c ON t.id = c.tagId
        INNER JOIN media_items m ON c.mediaId = m.id
        WHERE m.isTrashed = 0
        GROUP BY t.id
        ORDER BY COUNT(c.mediaId) DESC, t.name ASC
        LIMIT :limit
        """
    )
    fun observeTopTagNames(limit: Int = 8): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: Tag): Long

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): Tag?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMediaTagCrossRef(crossRef: MediaTagCrossRef)

    @Query("DELETE FROM media_tag_cross_ref WHERE mediaId = :mediaId")
    suspend fun clearTagsForMedia(mediaId: Long)

    @Query("DELETE FROM media_items")
    suspend fun wipeAllMedia()

    @Query("DELETE FROM albums")
    suspend fun wipeAllAlbums()

    @Query("DELETE FROM collage_items")
    suspend fun wipeAllCollage()

    @Query("DELETE FROM tags")
    suspend fun wipeAllTags()
}
