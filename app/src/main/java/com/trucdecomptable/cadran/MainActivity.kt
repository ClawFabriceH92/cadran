package com.trucdecomptable.cadran

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.trucdecomptable.cadran.update.UpdateManager
import com.trucdecomptable.cadran.util.Diag
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Écran d'ambiance paysage : page WebView (format « Ciel », mode concentration)
 * + ce que le navigateur ne donne pas : capteur de lumière, luminosité de la
 * fenêtre, réveil sur notification, présence et mise à jour.
 */
class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var web: WebView
    private lateinit var pill: TextView
    private lateinit var sensorManager: SensorManager
    private var lightSensor: Sensor? = null

    @Volatile private var lux = 240f
    @Volatile private var present = true
    @Volatile private var keepBrightUntil = 0L
    private var lastTouch = SystemClock.elapsedRealtime()
    private var currentBrightness = -1f
    private var pageReady = false
    private var lastPushAt = 0L
    private var dernierEtatMaj: UpdateManager.State = UpdateManager.State.Idle
    private var focusMode = false
    private var pillDesired = false
    private var pillKind = ""
    private var pillClick: (() -> Unit)? = null
    private var tickCount = 0

    private val handler = Handler(Looper.getMainLooper())
    private val net = Executors.newSingleThreadScheduledExecutor()
    private var presenceFuture: java.util.concurrent.ScheduledFuture<*>? = null

    companion object {
        private const val TAG = "Cadran"
        const val DIM_AFTER_MS = 45_000L      // inactivité avant tamisé
        const val WAKE_ON_NOTIF_MS = 10_000L  // notification : plein régime
        const val DIM = 0.05f
        const val NORMAL = 0.80f
        const val PEAK = 1.0f
        const val PRESENCE_URL = "http://192.168.0.191:666/presence"

        /** Renseigné par le service d'écoute des notifications. */
        @Volatile var notificationHandler: ((String, String) -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF060A12.toInt())

        web = WebView(this).apply {
            setBackgroundColor(0)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                    pushState(force = true)
                }
            }
            loadUrl("file:///android_asset/cadran.html")
        }
        web.addJavascriptInterface(Bridge(), "Native")
        root.addView(web, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        pill = TextView(this).apply {
            setTextColor(0xFF16171B.toInt())
            textSize = 13f
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xF2F4EFE6.toInt())
            }
            elevation = dp(6).toFloat()
            visibility = View.GONE
        }
        root.addView(pill, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.RIGHT).apply {
            setMargins(dp(12), dp(12), dp(16), dp(16))
        })
        setContentView(root)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        notificationHandler = { title, body ->
            keepBrightUntil = SystemClock.elapsedRealtime() + WAKE_ON_NOTIF_MS
            pushJs("window.Cadran && Cadran.notify(${JSONObject.quote(title)}, ${JSONObject.quote(body)})")
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { UpdateManager.state.collect { renderUpdate(it) } }
            }
        }
        // premier contrôle puis toutes les 30 min (le manager garde un plancher d'1 h)
        handler.postDelayed(object : Runnable {
            override fun run() {
                UpdateManager.checkAtLaunch(this@MainActivity, skippedVersion = "")
                handler.postDelayed(this, 30 * 60_000L)
            }
        }, 8_000L)
        handler.postDelayed(object : Runnable {
            override fun run() { tickBrightness(); handler.postDelayed(this, 500) }
        }, 500)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    /** Appelé par la page quand le mode concentration change (double tap). */
    inner class Bridge {
        @android.webkit.JavascriptInterface
        fun focus(on: Boolean) {
            runOnUiThread {
                focusMode = on
                applyPillVisibility()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lastTouch = SystemClock.elapsedRealtime()
        lightSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        presenceFuture?.cancel(false)
        presenceFuture = net.scheduleWithFixedDelay({ pollPresence() }, 0, 15, TimeUnit.SECONDS)
        if (!hasNotifAccess()) {
            showPill("Autoriser l'accès aux notifications", "notif") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        } else {
            hidePill("notif")
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        presenceFuture?.cancel(false)
        presenceFuture = null
        setBrightness(NORMAL)
    }

    override fun onDestroy() {
        notificationHandler = null
        handler.removeCallbacksAndMessages(null)
        net.shutdownNow()
        super.onDestroy()
    }

    /** Le bouton Retour ne quitte pas l'écran : Home sert à en sortir. */
    @Deprecated("Kiosk")
    override fun onBackPressed() { /* volontairement ignoré */ }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lastTouch = SystemClock.elapsedRealtime()
        keepBrightUntil = 0L
        return super.dispatchTouchEvent(ev)
    }

    /* ---------------- capteur de lumière ---------------- */

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_LIGHT) return
        val v = event.values[0]
        val delta = abs(v - lux)
        if (delta > 5f && delta / maxOf(lux, 1f) > 0.08f) {
            lux = v
            pushState()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /* ---------------- état poussé dans la page ---------------- */

    private fun pushState(force: Boolean = false) {
        if (!pageReady) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPushAt < 400) return
        lastPushAt = now
        val json = JSONObject().put("lux", lux.toDouble()).put("present", present)
        pushJs("window.Cadran && Cadran.setState($json)")
    }

    private fun pushJs(js: String) {
        web.post { runCatching { web.evaluateJavascript(js, null) } }
    }

    /* ---------------- présence sur le réseau ---------------- */

    private fun pollPresence() {
        val result = runCatching {
            val conn = URL(PRESENCE_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 2500
            conn.readTimeout = 2500
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (json != null && json.has("present")) json.optBoolean("present", true)
            else body.trim() == "1" || body.trim().equals("true", ignoreCase = true)
        }.getOrNull()
        if (result != null && result != present) {
            present = result
            Diag.record("presence", if (result) "Fabrice présent" else "Fabrice absent")
            pushState(force = true)
        }
    }

    /* ---------------- luminosité : tamisé -> réveil ---------------- */

    private fun tickBrightness() {
        val now = SystemClock.elapsedRealtime()
        val target = when {
            now < keepBrightUntil -> PEAK
            now - lastTouch > DIM_AFTER_MS -> DIM
            else -> NORMAL
        }
        setBrightness(target)
        // l'autorisation d'accès aux notifications peut être accordée pendant
        // que l'écran reste ouvert : on la relit toutes les ~5 s
        tickCount++
        if (tickCount % 10 == 0 && pillKind == "notif" && hasNotifAccess()) hidePill("notif")
    }

    private fun setBrightness(value: Float) {
        if (abs(value - currentBrightness) < 0.005f) return
        currentBrightness = value
        val attrs = window.attributes
        attrs.screenBrightness = value
        window.attributes = attrs
    }

    /* ---------------- notifications ---------------- */

    private fun hasNotifAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    /* ---------------- mise à jour ---------------- */

    private fun showPill(text: String, kind: String, onClick: (() -> Unit)?) {
        pill.text = text
        pillKind = kind
        pillClick = onClick
        pillDesired = true
        pill.isClickable = onClick != null
        pill.setOnClickListener { pillClick?.invoke() }
        applyPillVisibility()
    }

    private fun hidePill(kind: String) {
        if (pillKind == kind) pillDesired = false
        applyPillVisibility()
    }

    private fun applyPillVisibility() {
        pill.visibility = if (pillDesired && !focusMode) View.VISIBLE else View.GONE
    }

    private fun renderUpdate(state: UpdateManager.State) {
        dernierEtatMaj = state
        when (state) {
            is UpdateManager.State.Available -> showPill("Mise à jour ${state.version} disponible", "update") {
                if (!UpdateManager.canInstall(this)) UpdateManager.openInstallSettings(this)
                else UpdateManager.download(this)
            }
            is UpdateManager.State.Downloading ->
                showPill("Mise à jour ${state.version} : ${(state.progress * 100).roundToInt()} %", "update", null)
            is UpdateManager.State.ReadyToInstall -> showPill("Installer la mise à jour ${state.version}", "update") {
                if (!UpdateManager.canInstall(this)) UpdateManager.openInstallSettings(this)
                else UpdateManager.install(this)
            }
            is UpdateManager.State.Failed -> showPill("Mise à jour : échec, réessayer", "update") {
                UpdateManager.checkNow(this)
            }
            else -> {
                hidePill("update")
                if (!hasNotifAccess()) {
                    showPill("Autoriser l'accès aux notifications", "notif") {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
            }
        }
        Log.d(TAG, "update state: $state")
    }
}
