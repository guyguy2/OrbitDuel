package com.happypuppy.orbitduel

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class R8AndEdgeToEdgeGuardTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun proguardRulesAvoidBlanketLibgdxKeepWildcards() {
        val proguardRules = File(resolveAppDir(), "proguard-rules.pro").readText()
        val activeLines = proguardRules.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")

        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.backends.android.**",
            !activeLines.contains("com.badlogic.gdx.backends.android.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.graphics.**",
            !activeLines.contains("com.badlogic.gdx.graphics.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.utils.**",
            !activeLines.contains("com.badlogic.gdx.utils.**"),
        )
        assertTrue(
            "proguard-rules.pro must not suppress all libGDX warnings with -dontwarn com.badlogic.gdx.**",
            !activeLines.contains("-dontwarn com.badlogic.gdx.**"),
        )
        assertTrue(
            "proguard-rules.pro must preserve JNI native methods and descriptors",
            activeLines.contains("-keepclasseswithmembernames,includedescriptorclasses") &&
                activeLines.contains("native <methods>;"),
        )
    }

    @Test
    fun api35StylesOmitDeprecatedBarColorsAndUseAlwaysCutout() {
        val stylesV35File = File(resolveAppDir(), "src/main/res/values-v35/styles.xml")
        assertTrue("values-v35/styles.xml must exist", stylesV35File.exists())
        val stylesV35Xml = stylesV35File.readText()

        assertTrue(
            "values-v35/styles.xml must override OrbitDuelTheme.Base",
            stylesV35Xml.contains("OrbitDuelTheme.Base"),
        )
        assertTrue(
            "values-v35/styles.xml must set windowBackground",
            stylesV35Xml.contains("android:windowBackground"),
        )
        assertTrue(
            "values-v35/styles.xml must set always cutout mode",
            stylesV35Xml.contains("always"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated statusBarColor",
            !stylesV35Xml.contains("android:statusBarColor"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated navigationBarColor",
            !stylesV35Xml.contains("android:navigationBarColor"),
        )
    }

    @Test
    fun androidManifestDeclaresGameCategoryAndSmallestScreenSize() {
        val manifestFile = File(resolveAppDir(), "src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())
        val manifestXml = manifestFile.readText()

        assertTrue(
            "AndroidManifest.xml must declare android:appCategory=\"game\" for Android 16 large-screen orientation lock",
            manifestXml.contains("android:appCategory=\"game\""),
        )
        assertTrue(
            "AndroidManifest.xml configChanges must include smallestScreenSize",
            manifestXml.contains("smallestScreenSize"),
        )
    }

    @Test
    fun androidLauncherCachesSystemReducedMotionAndReadsWindowInsets() {
        val launcherSrc = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/orbitduel/AndroidLauncher.kt",
        ).readText()

        assertTrue(
            "AndroidLauncher must cache systemReducedMotion instead of passing ::readSystemReducedMotion per frame",
            launcherSrc.contains("cachedSystemReducedMotion") &&
                !launcherSrc.contains("systemReducedMotionProvider = ::readSystemReducedMotion"),
        )
        assertTrue(
            "AndroidLauncher must read displayCutout and systemGestures insets",
            launcherSrc.contains("setOnApplyWindowInsetsListener") &&
                launcherSrc.contains("displayCutout()") &&
                launcherSrc.contains("systemGestures()"),
        )
    }

    @Test
    fun renderLoopAvoidsKnownPerFrameAllocations() {
        val appDir = resolveAppDir()
        val arenaSrc = File(appDir, "src/main/java/com/happypuppy/orbitduel/render/ArenaRenderer.kt").readText()
        val modalsSrc = File(appDir, "src/main/java/com/happypuppy/orbitduel/ui/OrbitHudAndModals.kt").readText()

        assertTrue(
            "ArenaRenderer must use indexed loops over sim lists instead of allocating iterators",
            !arenaSrc.contains("for (ast in sim.asteroids)") &&
                !arenaSrc.contains("for (d in sim.drones)") &&
                !arenaSrc.contains("for (p in sim.projectiles)") &&
                !arenaSrc.contains("for (ex in sim.explosions)") &&
                !arenaSrc.contains("for (beam in sim.beams)") &&
                !arenaSrc.contains("for (bl in sim.blinkEffects)"),
        )
        assertTrue(
            "OrbitHudAndModals must not allocate Color(...), listOf(...), or String.format(...) per frame",
            !modalsSrc.contains("Color(0.11f") &&
                !modalsSrc.contains("val lines = listOf(") &&
                !modalsSrc.contains("String.format("),
        )
    }
}
