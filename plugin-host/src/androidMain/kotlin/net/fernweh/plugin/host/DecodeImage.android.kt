package net.fernweh.plugin.host

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace

/** Platform decoding (PNG, lossless WebP decode exactly); no premultiplication or colour conversion. */
actual fun decodeImage(bytes: ByteArray): DecodedImage? {
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPremultiplied = false
        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return DecodedImage(bitmap.width, bitmap.height, pixels)
    } finally {
        bitmap.recycle()
    }
}
