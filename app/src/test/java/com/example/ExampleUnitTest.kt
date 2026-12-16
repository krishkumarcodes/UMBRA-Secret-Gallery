package com.example

import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.EditFilter
import com.example.data.vault.EditorColorMath
import com.example.data.vault.FilenameValidator
import com.example.data.vault.TagRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun editorColorMath_identityAndIntensityInterpolation() {
        val identity = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NONE, 1f)
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 0.001f)
        assertEquals(1f, identity[6], 0.001f)
        assertEquals(1f, identity[12], 0.001f)
        assertEquals(1f, identity[18], 0.001f)

        val zeroIntensity = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NOIR, 0f)
        for (i in 0 until 20) {
            assertEquals(identity[i], zeroIntensity[i], 0.001f)
        }

        val fullNoir = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NOIR, 1f)
        assertTrue(fullNoir[1] > 0.2f) // monochrome mixes luminance across channels
    }
}
