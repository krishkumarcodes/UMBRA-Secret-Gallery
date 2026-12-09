package com.example

import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.FilenameValidator
import com.example.data.vault.TagRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun filenameValidator_preservesExtensionAndRejectsIllegalNames() {
        val sample = MediaItem(
            id = 1L,
            uuid = "u1",
            originalName = "sunset_photo.JPG",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 1024L,
            width = 1080,
            height = 1920,
            dateTaken = 1_000L,
            dateImported = 1_000L,
            hash = "abc"
        )
        val (base, ext) = FilenameValidator.splitBaseAndExtension(sample)
        assertEquals("sunset_photo", base)
        assertEquals("JPG", ext)
        assertEquals("evening.JPG", FilenameValidator.buildValidatedName("  evening ", ext))
        assertNull(FilenameValidator.buildValidatedName("bad/name", ext))
        assertNull(FilenameValidator.buildValidatedName("..", ext))
    }

    @Test
    fun tagRules_normalizesAndDeduplicates() {
        val cleaned = TagRules.normalizeTagList(listOf("  Vacation ", "vacation", "a,b", "", "Nature"))
        assertEquals(listOf("vacation", "ab", "nature"), cleaned)
    }
}
