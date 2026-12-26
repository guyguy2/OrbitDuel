package com.happypuppy.orbitduel

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.happypuppy.orbitduel.ui.AppBuildInfo
import com.happypuppy.orbitduel.ui.PixelSafeInsets
import kotlin.math.max

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var firstFrameRendered: Boolean = false

    @Volatile
    private var cachedSystemReducedMotion: Boolean = false

    private val pixelSafeInsets = PixelSafeInsets()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)
        pixelSafeInsets.density = resources.displayMetrics.density
        configureEdgeToEdgeSystemBars()
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }
        initialize(
            OrbitDuelGdxGame(
                buildInfo = readBuildInfo(),
                pixelSafeInsets = pixelSafeInsets,
                onOpenRateApp = { openPlayStore() },
                onOpenPrivacyPolicy = { openPrivacyPolicy() },
                onFirstFrameRendered = { firstFrameRendered = true },
            ),
            config,
        )
        installSafeAreaInsetsListener()
    }

    override fun onResume() {
        super.onResume()
        cachedSystemReducedMotion = readSystemReducedMotion()
        pixelSafeInsets.density = resources.displayMetrics.density
        window?.decorView?.requestApplyInsets()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureEdgeToEdgeSystemBars()
            window?.decorView?.requestApplyInsets()
        }
    }

    private fun installSafeAreaInsetsListener() {
        val decor = window?.decorView ?: return
        decor.setOnApplyWindowInsetsListener { view, insets ->
            updateSafeInsets(insets)
            view.onApplyWindowInsets(insets)
        }
        decor.rootWindowInsets?.let { updateSafeInsets(it) }
        decor.requestApplyInsets()
    }

    private fun updateSafeInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            val gestures = insets.getInsets(WindowInsets.Type.systemGestures())
            pixelSafeInsets.leftPx = max(cutout.left, gestures.left)
            pixelSafeInsets.rightPx = max(cutout.right, gestures.right)
            pixelSafeInsets.topPx = cutout.top
            pixelSafeInsets.bottomPx = max(cutout.bottom, gestures.bottom)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            pixelSafeInsets.leftPx = cutout?.safeInsetLeft ?: 0
            pixelSafeInsets.rightPx = cutout?.safeInsetRight ?: 0
            pixelSafeInsets.topPx = cutout?.safeInsetTop ?: 0
            pixelSafeInsets.bottomPx = cutout?.safeInsetBottom ?: 0
        }
    }

    private fun configureEdgeToEdgeSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                )
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                )
        }
    }

    private fun openPlayStore() {
        openUrl(
            primaryUrl = "market://details?id=$packageName",
            fallbackUrl = "https://play.google.com/store/apps/details?id=$packageName",
        )
    }

    private fun openPrivacyPolicy() {
        openUrl(
            primaryUrl = PRIVACY_POLICY_URL,
            fallbackUrl = PRIVACY_POLICY_URL,
        )
    }

    private fun openUrl(primaryUrl: String, fallbackUrl: String) {
        runOnUiThread {
            val primaryIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(primaryUrl),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(primaryIntent)
            } catch (_: ActivityNotFoundException) {
                val fallbackIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(fallbackUrl),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(fallbackIntent)
                } catch (_: ActivityNotFoundException) {
                    // No Play Store or browser installed; ignore safely.
                }
            }
        }
    }

    private fun readBuildInfo(): AppBuildInfo {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        val vName = pkgInfo.versionName ?: "1.0.0"
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        cachedSystemReducedMotion = readSystemReducedMotion()
        return AppBuildInfo(
            versionName = vName,
            versionCode = vCode,
            systemReducedMotion = cachedSystemReducedMotion,
            systemReducedMotionProvider = { cachedSystemReducedMotion },
        )
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
        const val PRIVACY_POLICY_URL = "https://guyguy2.github.io/OrbitDuel/privacy.html"
    }
}
