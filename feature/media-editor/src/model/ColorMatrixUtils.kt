package com.ranjan.somiq.mediaeditor.model

/**
 * Builds a 4x5 row-major RGBA color matrix (20 floats) combining the chosen [MediaFilter]
 * and fine [ColorAdjustments]. Compatible with Compose ColorMatrix, Android ColorMatrix,
 * and custom pixel transforms.
 */
fun buildColorMatrixValues(
    filter: MediaFilter,
    adjustments: ColorAdjustments,
): FloatArray {
    var result = identityMatrix()

    // 1. Apply filter preset matrix
    val filterMatrix = when (filter) {
        MediaFilter.NONE -> identityMatrix()
        MediaFilter.VIVID -> saturationMatrix(1.45f).let { sat ->
            multiplyColorMatrices(contrastMatrix(1.12f), sat)
        }
        MediaFilter.WARM -> floatArrayOf(
            1.12f, 0f, 0f, 0f, 12f,
            0f, 1.03f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        )
        MediaFilter.COOL -> floatArrayOf(
            0.90f, 0f, 0f, 0f, -6f,
            0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, 1.15f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
        )
        MediaFilter.MONO -> saturationMatrix(0f)
        MediaFilter.VINTAGE -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 10f,
            0.349f, 0.686f, 0.168f, 0f, 6f,
            0.272f, 0.534f, 0.131f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f,
        )
        MediaFilter.FADE -> multiplyColorMatrices(
            floatArrayOf(
                0.88f, 0f, 0f, 0f, 22f,
                0f, 0.88f, 0f, 0f, 22f,
                0f, 0f, 0.90f, 0f, 26f,
                0f, 0f, 0f, 1f, 0f,
            ),
            saturationMatrix(0.75f)
        )
        MediaFilter.DRAMATIC -> multiplyColorMatrices(
            contrastMatrix(1.32f),
            saturationMatrix(0.85f)
        )
    }

    result = multiplyColorMatrices(filterMatrix, result)

    // 2. Apply saturation adjustment
    if (adjustments.saturation != 1f) {
        result = multiplyColorMatrices(saturationMatrix(adjustments.saturation), result)
    }

    // 3. Apply contrast adjustment
    if (adjustments.contrast != 1f) {
        result = multiplyColorMatrices(contrastMatrix(adjustments.contrast), result)
    }

    // 4. Apply brightness adjustment (-0.4..0.4 -> -102..102 offset)
    if (adjustments.brightness != 0f) {
        val offset = adjustments.brightness * 255f
        val brightnessMatrix = floatArrayOf(
            1f, 0f, 0f, 0f, offset,
            0f, 1f, 0f, 0f, offset,
            0f, 0f, 1f, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )
        result = multiplyColorMatrices(brightnessMatrix, result)
    }

    return result
}

private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

private fun saturationMatrix(sat: Float): FloatArray {
    val invSat = 1f - sat
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    return floatArrayOf(
        r + sat, g, b, 0f, 0f,
        r, g + sat, b, 0f, 0f,
        r, g, b + sat, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private fun contrastMatrix(contrast: Float): FloatArray {
    val translate = (1f - contrast) * 127.5f
    return floatArrayOf(
        contrast, 0f, 0f, 0f, translate,
        0f, contrast, 0f, 0f, translate,
        0f, 0f, contrast, 0f, translate,
        0f, 0f, 0f, 1f, 0f,
    )
}

fun multiplyColorMatrices(a: FloatArray, b: FloatArray): FloatArray {
    val out = FloatArray(20)
    for (row in 0 until 4) {
        val rowOffset = row * 5
        for (col in 0 until 4) {
            out[rowOffset + col] =
                a[rowOffset + 0] * b[0 + col] +
                a[rowOffset + 1] * b[5 + col] +
                a[rowOffset + 2] * b[10 + col] +
                a[rowOffset + 3] * b[15 + col]
        }
        out[rowOffset + 4] =
            a[rowOffset + 0] * b[4] +
            a[rowOffset + 1] * b[9] +
            a[rowOffset + 2] * b[14] +
            a[rowOffset + 3] * b[19] +
            a[rowOffset + 4]
    }
    return out
}
