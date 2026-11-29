package io.github.axis75.prowlcat

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Accessibility service: keeps the ledge map up to date and hosts the [PetEngine].
 *
 * Scans of the accessibility tree run on a background thread (they make many cross-process calls),
 * are debounced while the screen is busy, and never run while the screen is off or the pet is put away.
 */
class PetService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var wm: WindowManager
    private lateinit var pm: PowerManager
    private lateinit var prefs: SharedPreferences
    private lateinit var scanner: LedgeScanner
    private var engine: PetEngine? = null
    private var dp = 1f

    private val main = Handler(Looper.getMainLooper())
    private lateinit var scanThread: HandlerThread
    private lateinit var scanHandler: Handler

    // --- scan scheduling (main thread only) ---
    private var scanScheduledFor = 0L        // uptime the pending trigger fires at, 0 = none
    private var firstUnscannedEventAt = 0L   // oldest event not yet covered by a scan, 0 = none
    private var scanInFlight = false
    private var rescanWanted = false
    private var lastScanAt = 0L
    private var scanCount = 0L
    private var scanMsTotal = 0L

    // Screen position of overlay-space (0,0). Written on the scan thread, read on main.
    @Volatile private var originX = 0
    @Volatile private var originY = 0
    @Volatile private var originSource = "default"

    private val scanTrigger = Runnable { scanScheduledFor = 0; startScan() }

    /** Every 2 s: watchdog for the animation, and a fallback scan if nothing has triggered one. */
    private val heartbeat = object : Runnable {
        override fun run() {
            val e = engine
            if (e != null && pm.isInteractive) {
                if (!e.isRunning) e.start()
                if (SystemClock.uptimeMillis() - lastScanAt > IDLE_SCAN_MS) scheduleScan(0)
            }
            main.postDelayed(this, if (pm.isInteractive) 2000 else 10_000)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> engine?.stop()
                Intent.ACTION_SCREEN_ON -> { engine?.start(); scheduleScan(0) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        pm = getSystemService(PowerManager::class.java)
        dp = resources.displayMetrics.density
        scanner = LedgeScanner(dp)
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(this)
        scanThread = HandlerThread("ledge-scan").also { it.start() }
        scanHandler = Handler(scanThread.looper)
        CrashLog.event(this, "service connected")
        running = this

        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
        })
        // Turning the service (back) on always brings the pet out.
        prefs.edit().putBoolean(KEY_HIDDEN, false).apply()
        showPet()
        main.post(heartbeat)
    }

    // ---------- pet on / off ----------

    private fun showPet() {
        if (engine != null) return
        val species = Species.byId(prefs.getString(KEY_CHARACTER, null))
        val e = PetEngine(this, wm, dp, species,
            onTap = { engine?.brain?.poke() },
            onLongPress = {
                // Long-press opens the app screen, where the pet can be put away or the service stopped.
                // (A system-bound accessibility service is allowed to start activities from the background.)
                engine?.hitTarget?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            })
        // Spawn in the middle of the screen; it drops onto the nearest ledge below.
        val size = screenSize()
        e.brain.x = size.x / 2f; e.brain.y = size.y / 2f
        e.attach()
        e.setShowLedges(prefs.getBoolean(KEY_SHOW_LEDGES, false))
        e.start()
        engine = e
        scheduleScan(0)
    }

    private fun hidePet() {
        engine?.detach()
        engine = null
    }

    // ---------- scanning ----------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (engine == null || !pm.isInteractive) return
        val now = SystemClock.uptimeMillis()
        if (firstUnscannedEventAt == 0L) firstUnscannedEventAt = now
        // Trailing debounce: wait for a quiet spell, but never let the map get more than MAX_STALE_MS old.
        val due = minOf(now + DEBOUNCE_MS, firstUnscannedEventAt + MAX_STALE_MS)
        scheduleScan(due - now)
    }

    private fun scheduleScan(delayMs: Long) {
        val at = SystemClock.uptimeMillis() + delayMs.coerceAtLeast(0)
        if (scanScheduledFor != 0L) main.removeCallbacks(scanTrigger)
        scanScheduledFor = at
        main.postAtTime(scanTrigger, at)
    }

    private fun startScan() {
        val e = engine ?: return
        if (scanInFlight) { rescanWanted = true; return }
        scanInFlight = true
        firstUnscannedEventAt = 0L
        val size = screenSize()
        val panes = e.petWindowPanes()
        val manual = (prefs.getInt(KEY_Y_OFFSET, 0) * dp).toInt()
        scanHandler.post {
            val t0 = SystemClock.elapsedRealtimeNanos()
            val result = runCatching {
                val ws = windows
                calibrateOrigin(ws, panes, size)
                // A positive manual offset moves the pet down.
                scanner.scan(ws, originX, originY - manual, size.x, size.y)
            }.getOrNull()   // windows can change under us mid-scan; just try again next time
            val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000
            main.post {
                scanCount++; scanMsTotal += ms
                scanInFlight = false
                lastScanAt = SystemClock.uptimeMillis()
                if (result != null) {
                    val debug = if (prefs.getBoolean(KEY_SHOW_LEDGES, false))
                        "origin=($originX,$originY) from $originSource  manual=${manual / dp}dp  ledges=${result.size}\n" +
                        "last scan ${ms}ms / ${scanner.lastNodeCount} nodes   avg ${scanMsTotal / scanCount}ms over $scanCount scans   " +
                        "fps≈${engine?.recentFps ?: 0}" else ""
                    engine?.setLedges(result, size.x.toFloat(), size.y.toFloat(), debug)
                }
                if (rescanWanted) { rescanWanted = false; scheduleScan(DEBOUNCE_MS) }
            }
        }
    }

    /**
     * Find where overlay-space (0,0) is on screen, in the same coordinates as node bounds, by locating
     * our own pet window in the window list. Only trusted when the window hasn't moved recently.
     */
    private fun calibrateOrigin(ws: List<AccessibilityWindowInfo>, panes: List<PaneInfo>, size: Point) {
        val now = SystemClock.uptimeMillis()
        val r = Rect()
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            w.getBoundsInScreen(r)
            for (p in panes) {
                // only trust a pane that hasn't moved recently (its reported bounds could be stale)
                if (r.width() == p.width && r.height() == p.height && now - p.movedAt >= 500) {
                    originX = r.left - p.lpX; originY = r.top - p.lpY; originSource = "pet window"; return
                }
            }
            if (r.width() == size.x && r.height() == size.y) {   // the debug window, when shown
                originX = r.left; originY = r.top; originSource = "debug window"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Point =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        else Point().also { wm.defaultDisplay.getRealSize(it) }

    // ---------- prefs / lifecycle ----------

    override fun onSharedPreferenceChanged(p: SharedPreferences, key: String?) {
        when (key) {
            KEY_SHOW_LEDGES -> { engine?.setShowLedges(p.getBoolean(KEY_SHOW_LEDGES, false)); scheduleScan(0) }
            KEY_Y_OFFSET -> scheduleScan(0)
            KEY_HIDDEN -> if (p.getBoolean(KEY_HIDDEN, false)) hidePet() else showPet()
            KEY_CHARACTER -> if (engine != null) { hidePet(); showPet() }
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        CrashLog.event(this, "service unbound (turned off, or stopped by the system)")
        return super.onUnbind(intent)
    }

    /** Called from the app's "Stop service" button: turns this accessibility service off. */
    fun stopFromApp() {
        CrashLog.event(this, "stopped from the app")
        hidePet()
        disableSelf()
    }

    override fun onDestroy() {
        running = null
        CrashLog.event(this, "service destroyed")
        main.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(this)
        hidePet()
        if (::scanThread.isInitialized) scanThread.quitSafely()
        super.onDestroy()
    }

    companion object {
        /** The connected service, if any (the app and service share a process). */
        @Volatile var running: PetService? = null; private set
        const val PREFS = "prowlcat"
        const val KEY_SHOW_LEDGES = "show_ledges"
        const val KEY_Y_OFFSET = "y_offset_dp"
        const val KEY_HIDDEN = "hidden"
        const val KEY_CHARACTER = "character"
        private const val DEBOUNCE_MS = 300L     // wait for this much quiet after screen changes
        private const val MAX_STALE_MS = 1000L   // ...but rescan at least this often while things keep changing
        private const val IDLE_SCAN_MS = 2000L   // fallback rescan when no events arrive
    }
}
