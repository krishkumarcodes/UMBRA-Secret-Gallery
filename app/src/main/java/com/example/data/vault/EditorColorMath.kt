package com.example.data.vault

import kotlin.math.roundToInt

enum class EditFilter(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    NOIR("Noir"),
    FADE("Fade")
}

/**
 * Single source of truth for photo editor color adjustments and filter presets.
 * Produces identical 4x5 row-major ColorMatrix float arrays for both Compose GPU previews
 * and Android Canvas full-resolution export.
 */
object EditorColorMath {

    private val IDENTITY = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    /** Maps centered slider value (-100..100, default 0) to contrast factor (0.35..1.85). */
    fun contrastFactorFromSlider(sliderValue: Float): Float {
        val v = sliderValue.coerceIn(-100f, 100f) / 100f
        return if (v >= 0f) 1f + v * 0.85f else 1f + v * 0.65f
    }

    /** Maps centered slider value (-100..100, default 0) to saturation factor (0.0..2.0). */
    fun saturationFactorFromSlider(sliderValue: Float): Float {
        val v = sliderValue.coerceIn(-100f, 100f) / 100f
        return (1f + v).coerceIn(0f, 2f)
    }

    /**
     * Builds the final 20-float ColorMatrix:
     * 1. Saturation (-100..100 -> 0..2)
     * 2. Contrast (-100..100 -> 0.35..1.85) + Brightness (-100..100)
     * 3. Preset filter blended from Identity by [filterIntensity] (0..1)
     */
    fun buildColorMatrixArray(
        brightnessSlider: Float,
        contrastSlider: Float,
        saturationSlider: Float,
        filter: EditFilter,
        filterIntensity: Float = 1f
    ): FloatArray {
        val result = IDENTITY.copyOf()

        // 1. Saturation matrix (ITU-R BT.709 luminance weights matching android.graphics.ColorMatrix)
        val sat = saturationFactorFromSlider(saturationSlider)
        if (sat != 1f) {
            val invSat = 1f - sat
            val r = 0.213f * invSat
            val g = 0.715f * invSat
            val b = 0.072f * invSat
            postMultiply(
                result,
                floatArrayOf(
                    r + sat, g, b, 0f, 0f,
                    r, g + sat, b, 0f, 0f,
                    r, g, b + sat, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }

        // 2. Contrast & Brightness
        val contrast = contrastFactorFromSlider(contrastSlider)
        val brightnessPx = brightnessSlider.coerceIn(-100f, 100f) * 1.65f
        val translate = brightnessPx + (1f - contrast) * 128f
        if (contrast != 1f || translate != 0f) {
            postMultiply(
                result,
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }

        // 3. Filter preset blended by intensity (0..1)
        val intensity = filterIntensity.coerceIn(0f, 1f)
        if (filter != EditFilter.NONE && intensity > 0.001f) {
            val target = presetMatrixFor(filter)
            val blended = FloatArray(20) { i ->
                IDENTITY[i] + (target[i] - IDENTITY[i]) * intensity
            }
            postMultiply(result, blended)
        }

        return result
    }

    private fun presetMatrixFor(filter: EditFilter): FloatArray = when (filter) {
        EditFilter.NONE -> IDENTITY
        EditFilter.VIVID -> floatArrayOf(
            1.16f, -0.04f, -0.04f, 0f, 4f,
            -0.04f, 1.16f, -0.04f, 0f, 4f,
            -0.02f, -0.04f, 1.22f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
        EditFilter.WARM -> floatArrayOf(
            1.12f, 0.03f, 0f, 0f, 10f,
            0f, 1.04f, 0f, 0f, 4f,
            0f, -0.02f, 0.88f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f
        )
        EditFilter.COOL -> floatArrayOf(
            0.90f, 0f, 0.04f, 0f, -6f,
            0f, 0.99f, 0.02f, 0f, 0f,
            0.02f, 0.04f, 1.16f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f
        )
        EditFilter.NOIR -> floatArrayOf(
            0.24f, 0.78f, 0.08f, 0f, -12f,
            0.24f, 0.78f, 0.08f, 0f, -12f,
            0.24f, 0.78f, 0.08f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f
        )
        EditFilter.FADE -> floatArrayOf(
            0.86f, 0.02f, 0.02f, 0f, 22f,
            0.02f, 0.86f, 0.02f, 0f, 20f,
            0.02f, 0.02f, 0.88f, 0f, 24f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /** Multiplies `dst = next * dst` for 4x5 row-major color matrices. */
    private fun postMultiply(dst: FloatArray, next: FloatArray) {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val rOff = row * 5
            val a0 = next[rOff]
            val a1 = next[rOff + 1]
            val a2 = next[rOff + 2]
            val a3 = next[rOff + 3]
            val a4 = next[rOff + 4]
            for (col in 0 until 4) {
                out[rOff + col] =
                    a0 * dst[col] +
                    a1 * dst[5 + col] +
                    a2 * dst[10 + col] +
                    a3 * dst[15 + col]
            }
            out[rOff + 4] =
                a0 * dst[4] +
                a1 * dst[9] +
                a2 * dst[14] +
                a3 * dst[19] +
                a4
        }
        System.arraycopy(out, 0, dst, 0, 20)
    }

    fun formatSignedSlider(value: Float): String {
        val rounded = value.roundToInt()
        return when {
            rounded > 0 -> "+$rounded"
            else -> "$rounded"
        }
    }
}
