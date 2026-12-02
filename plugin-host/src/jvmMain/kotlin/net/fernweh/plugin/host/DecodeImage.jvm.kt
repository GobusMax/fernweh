package net.fernweh.plugin.host

import java.io.ByteArrayInputStream
import java.io.IOException
import javax.imageio.ImageIO

/** ImageIO decoding; WebP needs a reader on the classpath (TwelveMonkeys in tests). */
actual fun decodeImage(bytes: ByteArray): DecodedImage? {
    val image = try {
        ImageIO.read(ByteArrayInputStream(bytes))
    } catch (_: IOException) {
        null
    } ?: return null
    return DecodedImage(image.width, image.height, image.getRGB(0, 0, image.width, image.height, null, 0, image.width))
}
