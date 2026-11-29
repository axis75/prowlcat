package io.github.axis75.prowlcat

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var petButton: Button
    private lateinit var stopButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val prefs = getSharedPreferences(PetService.PREFS, MODE_PRIVATE)
        val full = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        // Our own title instead of the system title bar (see layoutEdgeToEdge)
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name); textSize = 26f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(0x20, 0x21, 0x24)); setPadding(0, 0, 0, pad / 2)
        })
        status = TextView(this).apply { textSize = 17f; setTypeface(typeface, Typeface.BOLD) }
        root.addView(status)
        root.addView(TextView(this).apply {
            textSize = 15f
            setPadding(0, pad / 2, 0, pad / 2)
            text = "Tap your pet to make it walk, run or jump (birds fly). Long-press it to open this screen.\n\n" +
                "If the accessibility toggle is greyed out (Android 13+ sideloaded apps): App info → ⋮ → " +
                "\"Allow restricted settings\".\n\n" +
                "If your pet keeps disappearing, set Battery to \"Unrestricted\" in App info."
        })
        root.addView(TextView(this).apply { text = "Character"; setTypeface(typeface, Typeface.BOLD); setPadding(0, pad / 2, 0, 0) })
        val current = Species.byId(prefs.getString(PetService.KEY_CHARACTER, null))
        root.addView(RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            for (sp in Species.ALL) addView(RadioButton(this@MainActivity).apply {
                text = sp.label; id = View.generateViewId(); isChecked = sp == current
                setOnClickListener { prefs.edit().putString(PetService.KEY_CHARACTER, sp.id).apply(); refresh() }
            })
        })
        petButton = Button(this).apply {
            isAllCaps = false
            setOnClickListener {
                val hidden = prefs.getBoolean(PetService.KEY_HIDDEN, false)
                prefs.edit().putBoolean(PetService.KEY_HIDDEN, !hidden).apply(); refresh()
            }
        }
        root.addView(petButton, full)
        stopButton = Button(this).apply {
            isAllCaps = false
            text = "Stop service"
            setOnClickListener {
                PetService.running?.stopFromApp()
                postDelayed({ refresh() }, 500)
            }
        }
        root.addView(stopButton, full)
        root.addView(Button(this).apply {
            isAllCaps = false
            text = "Open accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, full)
        root.addView(Button(this).apply {
            isAllCaps = false
            text = "Open app info (battery, restricted settings)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }, full)
        root.addView(CheckBox(this).apply {
            text = "Show detected ledges (debug)"
            isChecked = prefs.getBoolean(PetService.KEY_SHOW_LEDGES, false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(PetService.KEY_SHOW_LEDGES, on).apply() }
        })
        val offLabel = TextView(this).apply { setPadding(0, pad, 0, 0) }
        fun label(v: Int) { offLabel.text = "Vertical fine-tune: ${if (v > 0) "+" else ""}$v dp (+ moves the pet down)" }
        val cur = prefs.getInt(PetService.KEY_Y_OFFSET, 0)
        label(cur)
        root.addView(offLabel)
        root.addView(SeekBar(this).apply {
            max = 80; progress = cur + 40
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    label(p - 40); prefs.edit().putInt(PetService.KEY_Y_OFFSET, p - 40).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }, full)
        root.addView(TextView(this).apply {
            text = "Service log (newest first)"; setTypeface(typeface, Typeface.BOLD); setPadding(0, pad, 0, 0)
        })
        log = TextView(this).apply { textSize = 11f; typeface = Typeface.MONOSPACE; setTextIsSelectable(true) }
        root.addView(log)
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        layoutEdgeToEdge(scroll, root, pad)
    }

    /**
     * Android 15 makes apps that target API 35 edge-to-edge: content is drawn behind the status and
     * navigation bars, and the app must keep its own content clear of them. Rather than depend on how
     * each Android version treats a system title bar, this screen has no title bar, goes edge-to-edge on
     * every version, and pads itself by the bar sizes the system reports.
     */
    @Suppress("DEPRECATION")
    private fun layoutEdgeToEdge(scroll: ScrollView, root: LinearLayout, pad: Int) {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)   // dark icons on our light background
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        scroll.setBackgroundColor(Color.rgb(0xF6, 0xF5, 0xF8))
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val l: Int; val t: Int; val r: Int; val b: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                l = i.left; t = i.top; r = i.right; b = i.bottom
            } else {
                l = insets.systemWindowInsetLeft; t = insets.systemWindowInsetTop
                r = insets.systemWindowInsetRight; b = insets.systemWindowInsetBottom
            }
            // Top: the scroll view itself stops below the status bar, so nothing scrolls up under it.
            // Bottom: the content scrolls under the navigation bar but its end stays clear of it.
            scroll.setPadding(l, t, r, 0)
            root.setPadding(pad, pad, pad, pad + b)
            insets
        }
        scroll.requestApplyInsets()
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val me = ComponentName(this, PetService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        val prefs = getSharedPreferences(PetService.PREFS, MODE_PRIVATE)
        val hidden = prefs.getBoolean(PetService.KEY_HIDDEN, false)
        val pet = Species.byId(prefs.getString(PetService.KEY_CHARACTER, null)).label
        status.text = when {
            !enabled -> "Service: OFF (enable it in accessibility settings)"
            hidden -> "Service: on. $pet is put away."
            else -> "Service: on. $pet is out."
        } + "   (v" + packageManager.getPackageInfo(packageName, 0).versionName + ")"
        petButton.text = if (hidden) "Bring $pet back" else "Put $pet away"
        petButton.isEnabled = enabled
        stopButton.isEnabled = PetService.running != null
        stopButton.text = if (PetService.running != null) "Stop service" else "Service stopped (turn on in accessibility settings)"
        log.text = CrashLog.read(this)
    }
}
