package com.happypuppy.orbitduel

import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconAssetsTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun storeIcon512IsValidOpaquePng() {
        val repoRoot = resolveAppDir().parentFile
        val iconFile = File(repoRoot, "docs/store-assets/icon_512.png")
        assertTrue("icon_512.png must exist at ${iconFile.path}", iconFile.exists())

        DataInputStream(FileInputStream(iconFile)).use { input ->
            val signature = ByteArray(8)
            input.readFully(signature)
            val expectedSig = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            )
            assertTrue("icon_512.png must have PNG magic signature", signature.contentEquals(expectedSig))

            val ihdrLength = input.readInt()
            assertEquals("IHDR chunk length must be 13", 13, ihdrLength)
            val chunkType = ByteArray(4)
            input.readFully(chunkType)
            assertEquals("IHDR", String(chunkType, Charsets.US_ASCII))

            val width = input.readInt()
            val height = input.readInt()
            val bitDepth = input.readUnsignedByte()
            val colorType = input.readUnsignedByte()

            assertEquals("Store icon width must be 512px", 512, width)
            assertEquals("Store icon height must be 512px", 512, height)
            assertEquals("Store icon bit depth must be 8", 8, bitDepth)
            assertEquals("Store icon must be opaque RGB (colorType=2, no alpha)", 2, colorType)
        }
    }

    @Test
    fun adaptiveIconXmlsWireAllThreeLayers() {
        val appDir = resolveAppDir()
        for (fileName in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val xml = File(appDir, "src/main/res/mipmap-anydpi/$fileName").readText()
            assertTrue("$fileName must reference ic_launcher_background", xml.contains("@drawable/ic_launcher_background"))
            assertTrue("$fileName must reference ic_launcher_foreground", xml.contains("@drawable/ic_launcher_foreground"))
            assertTrue("$fileName must reference ic_launcher_monochrome", xml.contains("@drawable/ic_launcher_monochrome"))
        }
        assertTrue(
            "ic_launcher_background.xml must exist",
            File(appDir, "src/main/res/drawable/ic_launcher_background.xml").exists(),
        )
        assertTrue(
            "ic_splash.xml must exist",
            File(appDir, "src/main/res/drawable/ic_splash.xml").exists(),
        )
    }

    @Test
    fun foregroundAndMonochromeGeometryStayWithinAdaptiveSafeZone() {
        val appDir = resolveAppDir()
        val vertexRegex = Regex("""([ML])\s*([0-9]+(?:\.[0-9]+)?)\s*,\s*([0-9]+(?:\.[0-9]+)?)""")
        val safeRadius = 33.0 // 66dp diameter centered inside 108dp canvas

        for (fileName in listOf("ic_launcher_foreground.xml", "ic_launcher_monochrome.xml")) {
            val xml = File(appDir, "src/main/res/drawable/$fileName").readText()
            var maxRadius = 0.0
            var worstPoint = ""
            var count = 0
            for (match in vertexRegex.findAll(xml)) {
                val x = match.groupValues[2].toDouble()
                val y = match.groupValues[3].toDouble()
                val r = hypot(x - 54.0, y - 54.0)
                if (r > maxRadius) {
                    maxRadius = r
                    worstPoint = "($x, $y)"
                }
                count++
            }
            assertTrue("$fileName must contain vector path vertices", count > 0)
            assertTrue(
                "$fileName vertex $worstPoint exceeds 66dp adaptive safe zone (r=${"%.2f".format(maxRadius)} > $safeRadius)",
                maxRadius <= safeRadius,
            )
        }
    }

    @Test
    fun simPackageHasNoAndroidOrGdxImports() {
        val appDir = resolveAppDir()
        val simDir = File(appDir, "src/main/java/com/happypuppy/orbitduel/sim")
        assertTrue("sim directory must exist", simDir.isDirectory)
        val forbidden = listOf("import android.", "import com.badlogic.gdx.")
        simDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val content = file.readText()
            for (prefix in forbidden) {
                assertTrue("${file.name} must not contain '$prefix'", !content.contains(prefix))
            }
        }
    }
}
