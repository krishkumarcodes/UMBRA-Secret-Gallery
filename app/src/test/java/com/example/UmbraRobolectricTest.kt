package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.Album
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.StorageMode
import com.example.data.db.UmbraDatabase
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.VaultPreferences
import com.example.data.prefs.VaultSettings
import com.example.data.security.CryptoManager
import com.example.data.security.PinKeypadHelper
import com.example.data.security.ShieldScrambler
import com.example.data.vault.TrashPolicy
import com.example.data.vault.VaultFileAccess
import com.example.data.vault.VaultShieldMigrator
import com.example.data.vault.VaultSortComparators
import com.example.data.vault.VaultSortKey
import com.example.data.vault.VaultStorageManager
import com.example.ui.components.UmbraPinDialPad
import com.example.ui.screens.LockScreen
import com.example.ui.theme.UmbraTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UmbraRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: UmbraDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UmbraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun cryptoManager_pbkdf2HashAndVerify_roundTrip() {
        val salt1 = CryptoManager.generateSalt()
        val salt2 = CryptoManager.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash = CryptoManager.hashSecret("849201", salt1)
        assertTrue(CryptoManager.verifySecret("849201", salt1, hash))
        assertFalse(CryptoManager.verifySecret("849202", salt1, hash))
        assertFalse(CryptoManager.verifySecret("849201", salt2, hash))
    }

    @Test
    fun umbraDatabase_sortingFilteringFtsAndTrashPurge() = runBlocking {
        val dao = db.umbraDao()
        val now = 1_750_000_000_000L
        val albumId = dao.insertAlbum(Album(name = "Trips"))

        val activeNewest = MediaItem(
            uuid = "u1",
            originalName = "zebra_aurora.jpg",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 5_000L,
            width = 2000,
            height = 1000,
            dateTaken = now - 10_000L,
            dateImported = now,
            albumId = albumId,
            isFavorite = true,
            tags = "night,sky"
        )
        val activeOldest = MediaItem(
            uuid = "u2",
            originalName = "alpha_beach.jpg",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 20_000L,
            width = 1600,
            height = 1200,
            dateTaken = now - 90_000L,
            dateImported = now - 5_000L,
            albumId = null,
            isFavorite = false,
            tags = "coast"
        )
        val expiredTrashed = MediaItem(
            uuid = "u3",
            originalName = "aurora_old_trash.jpg",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 3_000L,
            width = 800,
            height = 800,
            dateTaken = now - 100_000L,
            dateImported = now - 100_000L,
            isTrashed = true,
            trashedAt = now - (35L * 24L * 60L * 60L * 1000L),
            tags = "aurora"
        )
        val recentTrashed = MediaItem(
            uuid = "u4",
            originalName = "recent_trash.jpg",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 2_000L,
            width = 800,
            height = 800,
            dateTaken = now - 20_000L,
            dateImported = now - 20_000L,
            isTrashed = true,
            trashedAt = now - (5L * 24L * 60L * 60L * 1000L)
        )

        dao.insertMedia(activeNewest)
        dao.insertMedia(activeOldest)
        dao.insertMedia(expiredTrashed)
        dao.insertMedia(recentTrashed)

        suspend fun loadNames(source: PagingSource<Int, MediaItem>): List<String> {
            val result = source.load(
                PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
            )
            return (result as PagingSource.LoadResult.Page).data.map { it.originalName }
        }

        assertEquals(listOf("zebra_aurora.jpg", "alpha_beach.jpg"), loadNames(dao.pagingAllActiveMedia()))
        assertEquals(listOf("alpha_beach.jpg", "zebra_aurora.jpg"), loadNames(dao.pagingAllActiveOldest()))
        assertEquals(listOf("alpha_beach.jpg", "zebra_aurora.jpg"), loadNames(dao.pagingAllActiveName()))
        assertEquals(listOf("alpha_beach.jpg", "zebra_aurora.jpg"), loadNames(dao.pagingAllActiveSize()))

        // Filtering queries
        assertEquals(listOf("zebra_aurora.jpg"), dao.observeFavorites().first().map { it.originalName })
        assertEquals(listOf("zebra_aurora.jpg"), dao.observeAlbumMedia(albumId).first().map { it.originalName })
        assertEquals(2, dao.observeTrashed().first().size)

        val stats = dao.observeAlbumsWithStats().first()
        assertEquals(1, stats.size)
        assertEquals(1, stats[0].itemCount)
        assertEquals(5_000L, stats[0].totalSize)

        // FTS4 search matches active item only (ignores trashed item with same keyword)
        val ftsMatches = dao.searchActiveMediaFts("aurora*")
        assertEquals(listOf("zebra_aurora.jpg"), ftsMatches.map { it.originalName })

        // 30-day Trash purge cutoff removes only the 35-day-old item
        val cutoff = TrashPolicy.cutoffTimestampMs(now)
        val expiredList = dao.getExpiredTrash(cutoff)
        assertEquals(listOf("aurora_old_trash.jpg"), expiredList.map { it.originalName })
        val purgedCount = dao.purgeExpiredTrash(cutoff)
        assertEquals(1, purgedCount)
        assertEquals(listOf("recent_trash.jpg"), dao.observeTrashed().first().map { it.originalName })
    }

    @Test
    fun umbraDatabase_migrations1To3_preserveDataAndRebuildFts() = runBlocking {
        val dbFile = File(context.cacheDir, "migration_test_${System.nanoTime()}.db")
        if (dbFile.exists()) dbFile.delete()

        // Create schema matching Room v1 (prior to MIGRATION_1_2 and MIGRATION_2_3)
        val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `media_items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `uuid` TEXT NOT NULL,
                `originalName` TEXT NOT NULL,
                `mime` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `extension` TEXT NOT NULL,
                `size` INTEGER NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `duration` INTEGER NOT NULL,
                `dateTaken` INTEGER NOT NULL,
                `dateImported` INTEGER NOT NULL,
                `albumId` INTEGER,
                `isFavorite` INTEGER NOT NULL,
                `isTrashed` INTEGER NOT NULL,
                `trashedAt` INTEGER,
                `hash` TEXT NOT NULL,
                `phash` INTEGER NOT NULL,
                `tags` TEXT NOT NULL,
                `dominantColor` INTEGER NOT NULL,
                `paletteJson` TEXT NOT NULL,
                `lastPlayedPosition` INTEGER NOT NULL,
                `locked` INTEGER NOT NULL,
                `encrypted` INTEGER NOT NULL,
                `gpsLat` REAL,
                `gpsLon` REAL,
                `blurScore` REAL NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_albumId` ON `media_items` (`albumId`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_isTrashed` ON `media_items` (`isTrashed`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_isFavorite` ON `media_items` (`isFavorite`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_hash` ON `media_items` (`hash`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_dateTaken` ON `media_items` (`dateTaken`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_dateImported` ON `media_items` (`dateImported`)")

        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `albums` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `coverMediaId` INTEGER,
                `backgroundType` TEXT NOT NULL,
                `backgroundRef` TEXT NOT NULL,
                `blur` REAL NOT NULL,
                `dim` REAL NOT NULL,
                `colorTag` INTEGER NOT NULL,
                `pinned` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `locked` INTEGER NOT NULL,
                `pinHash` TEXT NOT NULL,
                `pinSalt` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tags` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `media_tag_cross_ref` (
                `mediaId` INTEGER NOT NULL,
                `tagId` INTEGER NOT NULL,
                PRIMARY KEY(`mediaId`, `tagId`),
                FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_tag_cross_ref_tagId` ON `media_tag_cross_ref` (`tagId`)")
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `collage_items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `albumId` INTEGER NOT NULL,
                `mediaId` INTEGER,
                `x` REAL NOT NULL,
                `y` REAL NOT NULL,
                `scale` REAL NOT NULL,
                `rotation` REAL NOT NULL,
                `z` INTEGER NOT NULL,
                `label` TEXT NOT NULL,
                `emoji` TEXT NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_collage_items_albumId` ON `collage_items` (`albumId`)")
        raw.execSQL(
            """
            INSERT INTO `media_items` (
                `uuid`,`originalName`,`mime`,`type`,`extension`,`size`,`width`,`height`,`duration`,
                `dateTaken`,`dateImported`,`albumId`,`isFavorite`,`isTrashed`,`trashedAt`,`hash`,`phash`,
                `tags`,`dominantColor`,`paletteJson`,`lastPlayedPosition`,`locked`,`encrypted`,`gpsLat`,`gpsLon`,`blurScore`
            ) VALUES (
                'legacy-uuid-1','legacy_sunset.jpg','image/jpeg','image','jpg',4096,1920,1080,0,
                1700000000000,1700000000000,NULL,0,0,NULL,'h1',0,'travel',-15329764,'{}',0,0,0,NULL,NULL,1.0
            )
            """.trimIndent()
        )
        raw.version = 1
        raw.close()

        val migratedDb = Room.databaseBuilder(context, UmbraDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                UmbraDatabase.MIGRATION_1_2,
                UmbraDatabase.MIGRATION_2_3,
                UmbraDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()
        try {
            val active = migratedDb.umbraDao().getAllActiveMediaOnce()
            assertEquals(1, active.size)
            assertEquals("legacy_sunset.jpg", active[0].originalName)
            assertEquals(StorageMode.PLAIN, active[0].storageMode)
            assertEquals(ShieldScrambler.DEFAULT_SHIELD_REGION, active[0].shieldRegion)

            val fts = migratedDb.umbraDao().searchActiveMediaFts("sunset*")
            assertEquals(1, fts.size)
            assertEquals("legacy-uuid-1", fts[0].uuid)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun umbraDatabase_migration3To4_mapsEncryptedToAesAndUnencryptedToPlain() = runBlocking {
        val dbFile = File(context.cacheDir, "migration_3_4_${System.nanoTime()}.db")
        if (dbFile.exists()) dbFile.delete()

        val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `media_items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `uuid` TEXT NOT NULL,
                `originalName` TEXT NOT NULL,
                `mime` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `extension` TEXT NOT NULL,
                `size` INTEGER NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `duration` INTEGER NOT NULL,
                `dateTaken` INTEGER NOT NULL,
                `dateImported` INTEGER NOT NULL,
                `albumId` INTEGER,
                `isFavorite` INTEGER NOT NULL,
                `isTrashed` INTEGER NOT NULL,
                `trashedAt` INTEGER,
                `hash` TEXT NOT NULL,
                `phash` INTEGER NOT NULL,
                `tags` TEXT NOT NULL,
                `dominantColor` INTEGER NOT NULL,
                `paletteJson` TEXT NOT NULL,
                `lastPlayedPosition` INTEGER NOT NULL,
                `locked` INTEGER NOT NULL,
                `encrypted` INTEGER NOT NULL,
                `gpsLat` REAL,
                `gpsLon` REAL,
                `blurScore` REAL NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_albumId` ON `media_items` (`albumId`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_isTrashed` ON `media_items` (`isTrashed`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_isFavorite` ON `media_items` (`isFavorite`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_hash` ON `media_items` (`hash`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_dateTaken` ON `media_items` (`dateTaken`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_dateImported` ON `media_items` (`dateImported`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_type` ON `media_items` (`type`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_size` ON `media_items` (`size`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_trashedAt` ON `media_items` (`trashedAt`)")
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `albums` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `coverMediaId` INTEGER,
                `backgroundType` TEXT NOT NULL,
                `backgroundRef` TEXT NOT NULL,
                `blur` REAL NOT NULL,
                `dim` REAL NOT NULL,
                `colorTag` INTEGER NOT NULL,
                `pinned` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `locked` INTEGER NOT NULL,
                `pinHash` TEXT NOT NULL,
                `pinSalt` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        raw.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `media_tag_cross_ref` (
                `mediaId` INTEGER NOT NULL,
                `tagId` INTEGER NOT NULL,
                PRIMARY KEY(`mediaId`, `tagId`),
                FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_media_tag_cross_ref_tagId` ON `media_tag_cross_ref` (`tagId`)")
        raw.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `collage_items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `albumId` INTEGER NOT NULL,
                `mediaId` INTEGER,
                `x` REAL NOT NULL,
                `y` REAL NOT NULL,
                `scale` REAL NOT NULL,
                `rotation` REAL NOT NULL,
                `z` INTEGER NOT NULL,
                `label` TEXT NOT NULL,
                `emoji` TEXT NOT NULL
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_collage_items_albumId` ON `collage_items` (`albumId`)")
        raw.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS `media_fts` USING FTS4(`originalName` TEXT NOT NULL, `tags` TEXT NOT NULL, content=`media_items`)"
        )
        raw.execSQL(
            """
            INSERT INTO `media_items` (
                `uuid`,`originalName`,`mime`,`type`,`extension`,`size`,`width`,`height`,`duration`,
                `dateTaken`,`dateImported`,`albumId`,`isFavorite`,`isTrashed`,`trashedAt`,`hash`,`phash`,
                `tags`,`dominantColor`,`paletteJson`,`lastPlayedPosition`,`locked`,`encrypted`,`gpsLat`,`gpsLon`,`blurScore`
            ) VALUES
            ('v3-plain','plain.jpg','image/jpeg','image','jpg',2048,1000,1000,0,1700000001000,1700000001000,NULL,0,0,NULL,'hp',0,'',-1,'{}',0,0,0,NULL,NULL,1.0),
            ('v3-enc','secret.jpg','image/jpeg','image','jpg',4096,1000,1000,0,1700000002000,1700000002000,NULL,0,0,NULL,'he',0,'',-1,'{}',0,0,1,NULL,NULL,1.0)
            """.trimIndent()
        )
        raw.execSQL("INSERT INTO `media_fts`(`media_fts`) VALUES('rebuild')")
        raw.version = 3
        raw.close()

        val migratedDb = Room.databaseBuilder(context, UmbraDatabase::class.java, dbFile.absolutePath)
            .addMigrations(UmbraDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val items = migratedDb.umbraDao().getAllMediaIncludingTrashedOnce().associateBy { it.uuid }
            val plain = items.getValue("v3-plain")
            val enc = items.getValue("v3-enc")
            assertEquals(StorageMode.PLAIN, plain.storageMode)
            assertEquals(ShieldScrambler.DEFAULT_SHIELD_REGION, plain.shieldRegion)
            assertEquals("", plain.physicalName)
            assertEquals(StorageMode.AES, enc.storageMode)
            assertTrue(enc.encrypted)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun pinDialPad_composeUi_rendersScrambledDigitsAndDispatchesInput() {
        val entered = StringBuilder()
        composeRule.setContent {
            UmbraTheme(settings = VaultSettings(reduceMotion = true)) {
                UmbraPinDialPad(
                    scrambledLayout = PinKeypadHelper.FALLBACK_LAYOUT,
                    reduceMotion = true,
                    animateEntrance = false,
                    onDigit = { entered.append(it) },
                    onDelete = { if (entered.isNotEmpty()) entered.deleteCharAt(entered.length - 1) },
                    onClearAll = { entered.clear() }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Digit 7").performClick()
        composeRule.onNodeWithContentDescription("Digit 3").performClick()
        composeRule.onNodeWithContentDescription("Digit 0").performClick()
        composeRule.waitForIdle()
        assertEquals("730", entered.toString())
    }

    @Test
    fun lockScreen_composeUi_rendersPatternWithoutWallpaperAndVerifiesPin() {
        var verifiedPin: String? = null
        val customSettings = VaultSettings(
            pinEnabled = true,
            pinLength = 4,
            reduceMotion = true,
            backgroundMode = BackgroundMode.CUSTOM_IMAGE,
            customBackgroundPath = "/nonexistent/wallpaper.jpg"
        )
        composeRule.setContent {
            UmbraTheme(settings = customSettings, hasCustomImageBg = false) {
                LockScreen(
                    settings = customSettings,
                    onVerifyPin = { pin, onResult ->
                        verifiedPin = pin
                        onResult(pin == "4829", 0L)
                    },
                    onRecoveredUnlock = {},
                    onVerifyRecovery = { _, cb -> cb(false) },
                    onResetVault = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter your PIN to open UMBRA").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Digit 4").performClick()
        composeRule.onNodeWithContentDescription("Digit 8").performClick()
        composeRule.onNodeWithContentDescription("Digit 2").performClick()
        composeRule.onNodeWithContentDescription("Digit 9").performClick()
        composeRule.waitForIdle()
        assertEquals("4829", verifiedPin)
    }

    @Test
    fun vaultFileAccess_shieldShardedStorageRandomAccessAndSecureDelete() {
        val access = VaultFileAccess(context)
        access.wipeAllVaultStorage(secureDelete = false)

        val payload = ByteArray(140_000)
        Random(777L).nextBytes(payload)
        // PNG header magic signature
        payload[0] = 0x89.toByte()
        payload[1] = 0x50.toByte()
        payload[2] = 0x4E.toByte()
        payload[3] = 0x47.toByte()

        val write = access.writeNewMediaFromStreamAtomic(
            input = ByteArrayInputStream(payload),
            targetMode = StorageMode.SHIELD
        )
        assertEquals(StorageMode.SHIELD, write.storageMode)
        assertEquals(32, write.physicalName.length)
        assertFalse(write.physicalName.contains("."))
        assertTrue(write.file.absolutePath.contains("no_backup"))
        assertTrue(File(access.mediaDir, ".nomedia").exists())

        // On-disk header must NOT expose PNG magic bytes
        val diskBytes = write.file.readBytes()
        assertFalse(
            diskBytes[0] == 0x89.toByte() &&
                diskBytes[1] == 0x50.toByte() &&
                diskBytes[2] == 0x4E.toByte() &&
                diskBytes[3] == 0x47.toByte()
        )

        val item = MediaItem(
            uuid = "shield-test-1",
            originalName = "sample.png",
            mime = "image/png",
            type = MediaType.IMAGE,
            extension = "png",
            size = payload.size.toLong(),
            width = 1000,
            height = 1000,
            dateTaken = 1_750_000_000_000L,
            dateImported = 1_750_000_000_000L,
            storageMode = write.storageMode,
            shieldSeed = write.shieldSeed,
            shieldRegion = write.shieldRegion,
            physicalName = write.physicalName
        )

        val roundTrip = access.openInputStream(item).use { it.readBytes() }
        assertArrayEquals(payload, roundTrip)

        // RandomAccess across 64KB boundary
        val slice = ByteArray(64)
        val readCount = access.readRange(item, 65_510L, slice, 0, slice.size)
        assertEquals(64, readCount)
        assertArrayEquals(payload.copyOfRange(65_510, 65_574), slice)

        // Opaque cache temp + cleanup
        val camTmp = access.createOpaqueCameraFile()
        camTmp.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(camTmp.exists())
        access.clearTransientTempFiles(secureDelete = true)
        assertFalse(camTmp.exists())

        // Secure delete wipes and removes target file
        assertTrue(access.secureDeleteFile(write.file, enabled = true))
        assertFalse(write.file.exists())
    }

    @Test
    fun vaultShieldMigrator_migratesPlainToShieldAtomicallyAndDetectsMissing() = runBlocking {
        val dao = db.umbraDao()
        val access = VaultFileAccess(context)
        access.wipeAllVaultStorage(secureDelete = false)
        val prefs = VaultPreferences(context)
        val storage = VaultStorageManager(context, access)
        val migrator = VaultShieldMigrator(dao, access, storage, prefs)

        // Create legacy unsharded plain file in filesDir/vault/media
        access.ensurePrivateDir(access.legacyMediaDir)
        val legacyPayload = ByteArray(110_000)
        Random(888L).nextBytes(legacyPayload)
        val legacyFile = File(access.legacyMediaDir, "legacy-uuid-mig.jpg")
        legacyFile.writeBytes(legacyPayload)

        val plainId = dao.insertMedia(
            MediaItem(
                uuid = "legacy-uuid-mig",
                originalName = "legacy_photo.jpg",
                mime = "image/jpeg",
                type = MediaType.IMAGE,
                extension = "jpg",
                size = legacyPayload.size.toLong(),
                width = 1200,
                height = 900,
                dateTaken = 1_750_000_000_000L,
                dateImported = 1_750_000_000_000L,
                storageMode = StorageMode.PLAIN,
                physicalName = ""
            )
        )
        // Broken item whose file does not exist -> verifies rollback/preservation + integrity counter
        val missingId = dao.insertMedia(
            MediaItem(
                uuid = "missing-uuid-mig",
                originalName = "missing.jpg",
                mime = "image/jpeg",
                type = MediaType.IMAGE,
                extension = "jpg",
                size = 1024L,
                width = 100,
                height = 100,
                dateTaken = 1_750_000_000_000L,
                dateImported = 1_750_000_000_000L,
                storageMode = StorageMode.PLAIN,
                physicalName = ""
            )
        )

        migrator.migrateToMode(StorageMode.SHIELD).join()
        val migState = migrator.state.value
        assertEquals(1, migState.processed)
        assertEquals(1, migState.failedCount)
        assertEquals(1, migState.lastIntegrityReport?.missingFiles)
        assertEquals(0, migState.lastIntegrityReport?.orphanFiles)

        val migrated = dao.getMediaById(plainId)!!
        assertEquals(StorageMode.SHIELD, migrated.storageMode)
        assertEquals(32, migrated.physicalName.length)
        assertTrue(migrated.shieldSeed.isNotEmpty())
        assertFalse("Legacy unsharded file must be deleted after commit", legacyFile.exists())
        assertArrayEquals(legacyPayload, access.openInputStream(migrated).use { it.readBytes() })

        // Missing item remained safely untouched in DB
        val untouchedMissing = dao.getMediaById(missingId)!!
        assertEquals(StorageMode.PLAIN, untouchedMissing.storageMode)
        assertEquals("", untouchedMissing.physicalName)

        // Migrate back SHIELD -> PLAIN and verify bytes remain intact
        val okBack = migrator.migrateSingleItemAtomic(migrated, StorageMode.PLAIN, secureDelete = true)
        assertTrue(okBack)
        val reverted = dao.getMediaById(plainId)!!
        assertEquals(StorageMode.PLAIN, reverted.storageMode)
        assertArrayEquals(legacyPayload, access.openInputStream(reverted).use { it.readBytes() })
        access.wipeAllVaultStorage(secureDelete = false)
    }

    @Test
    fun vaultBenchmark_100PhotosAnd20Videos_plainVsShield() {
        val access = VaultFileAccess(context)
        access.wipeAllVaultStorage(secureDelete = false)

        val rng = Random(42L)
        val photoTemplate = ByteArray(120 * 1024).also { rng.nextBytes(it) }
        photoTemplate[0] = 0xFF.toByte()
        photoTemplate[1] = 0xD8.toByte()
        photoTemplate[2] = 0xFF.toByte()

        val videoTemplate = ByteArray(1024 * 1024).also { rng.nextBytes(it) }
        "ftypisom".toByteArray().copyInto(videoTemplate, destinationOffset = 4)

        fun runModeBenchmark(mode: Int): Triple<Double, Double, Long> {
            access.wipeAllVaultStorage(secureDelete = false)
            System.gc()
            val runtime = Runtime.getRuntime()
            val heapBefore = runtime.totalMemory() - runtime.freeMemory()

            val items = ArrayList<MediaItem>(120)
            val writeNs = measureNanoTime {
                for (i in 0 until 120) {
                    val isVideo = i >= 100
                    val payload = if (isVideo) videoTemplate else photoTemplate
                    val res = access.writeNewMediaFromStreamAtomic(
                        input = ByteArrayInputStream(payload),
                        targetMode = mode
                    )
                    items.add(
                        MediaItem(
                            id = i + 1L,
                            uuid = "bench-$mode-$i",
                            originalName = if (isVideo) "vid_$i.mp4" else "img_$i.jpg",
                            mime = if (isVideo) "video/mp4" else "image/jpeg",
                            type = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
                            extension = if (isVideo) "mp4" else "jpg",
                            size = res.plainSize,
                            width = 1920,
                            height = 1080,
                            dateTaken = 1_750_000_000_000L,
                            dateImported = 1_750_000_000_000L,
                            storageMode = res.storageMode,
                            shieldSeed = res.shieldSeed,
                            shieldRegion = res.shieldRegion,
                            physicalName = res.physicalName
                        )
                    )
                }
            }

            val buf = ByteArray(64 * 1024)
            val readNs = measureNanoTime {
                for ((idx, it) in items.withIndex()) {
                    access.openInputStream(it).use { stream ->
                        var total = 0L
                        while (true) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            total += r
                        }
                        val expectedLen = if (idx >= 100) videoTemplate.size.toLong() else photoTemplate.size.toLong()
                        assertEquals(expectedLen, total)
                    }
                    // Also benchmark random-access header + cross-boundary read
                    val hdr = ByteArray(16)
                    assertEquals(16, access.readRange(it, 0L, hdr, 0, 16))
                    if (idx < 100) {
                        assertEquals(0xFF.toByte(), hdr[0])
                        assertEquals(0xD8.toByte(), hdr[1])
                    } else {
                        assertEquals('f'.code.toByte(), hdr[4])
                        assertEquals('t'.code.toByte(), hdr[5])
                    }
                }
            }

            val heapAfter = runtime.totalMemory() - runtime.freeMemory()
            val deltaKb = ((heapAfter - heapBefore).coerceAtLeast(0L)) / 1024L
            return Triple(writeNs / 1_000_000.0, readNs / 1_000_000.0, deltaKb)
        }

        val (plainWriteMs, plainReadMs, plainHeapKb) = runModeBenchmark(StorageMode.PLAIN)
        val (shieldWriteMs, shieldReadMs, shieldHeapKb) = runModeBenchmark(StorageMode.SHIELD)

        println(
            "BENCHMARK_RESULT: PLAIN_120_FILES writeMs=${"%.2f".format(plainWriteMs)} " +
                "readMs=${"%.2f".format(plainReadMs)} readPerFileMs=${"%.3f".format(plainReadMs / 120.0)} heapDeltaKb=$plainHeapKb"
        )
        println(
            "BENCHMARK_RESULT: SHIELD_120_FILES writeMs=${"%.2f".format(shieldWriteMs)} " +
                "readMs=${"%.2f".format(shieldReadMs)} readPerFileMs=${"%.3f".format(shieldReadMs / 120.0)} heapDeltaKb=$shieldHeapKb"
        )
        access.wipeAllVaultStorage(secureDelete = false)
    }

    @Test
    fun mergedManifest_requestsZeroForbiddenStorageMediaCameraOrInternetPermissions() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        val forbidden = listOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.ACCESS_MEDIA_LOCATION",
            "android.permission.CAMERA",
            "android.permission.INTERNET"
        )
        forbidden.forEach { perm ->
            assertFalse("Manifest must not contain $perm", perm in requested)
        }
    }

    @Test
    fun umbraDao_equalSortKeys_matchDeterministicVaultSortComparatorsOrder() = runBlocking {
        val dao = db.umbraDao()
        val equalDate = 1_750_000_000_000L
        val inserted = (1..12).map { i ->
            val item = MediaItem(
                uuid = "tie-$i",
                originalName = "SameName.jpg",
                mime = "image/jpeg",
                type = MediaType.IMAGE,
                extension = "jpg",
                size = 4096L,
                width = 1000,
                height = 1000,
                dateTaken = equalDate,
                dateImported = equalDate
            )
            val id = dao.insertMedia(item)
            item.copy(id = id)
        }

        suspend fun loadAll(src: PagingSource<Int, MediaItem>): List<Long> {
            val res = src.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 50, placeholdersEnabled = false))
            return (res as PagingSource.LoadResult.Page).data.map { it.id }
        }

        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.NEWEST).map { it.id }, loadAll(dao.pagingAllActiveMedia()))
        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.OLDEST).map { it.id }, loadAll(dao.pagingAllActiveOldest()))
        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.NAME).map { it.id }, loadAll(dao.pagingAllActiveName()))
        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.SIZE).map { it.id }, loadAll(dao.pagingAllActiveSize()))
        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.DATE_IMPORTED).map { it.id }, loadAll(dao.pagingAllActiveImported()))
        assertEquals(VaultSortComparators.sort(inserted, VaultSortKey.TYPE).map { it.id }, loadAll(dao.pagingAllActiveType()))
    }

    @Test
    fun appResources_appNameIsUmbra() {
        assertEquals("UMBRA", context.getString(R.string.app_name))
    }

    private fun assertArrayEquals(expected: ByteArray, actual: ByteArray) {
        assertTrue("Expected array length ${expected.size}, got ${actual.size}", expected.contentEquals(actual))
    }
}
