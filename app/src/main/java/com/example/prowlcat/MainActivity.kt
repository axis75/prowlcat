package com.example.prowlcat

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val prefs = getSharedPreferences(CatService.PREFS, MODE_PRIVATE)
        val full = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }
        status = TextView(this).apply { textSize = 17f; setTypeface(typeface, Typeface.BOLD) }
        root.addView(status)
        root.addView(TextView(this).apply {
            textSize = 15f
            setPadding(0, pad / 2, 0, pad / 2)
            text = "Tap the cat to make it walk, run or jump. Long-press it to put it away.\n\n" +
                "If the accessibility toggle is greyed out (Android 13+ sideloaded apps): App info → ⋮ → " +
                "\"Allow restricted settings\".\n\n" +
                "If the cat keeps disappearing, set Battery to \"Unrestricted\" in App info."
        })
        root.addView(Button(this).apply {
            text = "Bring the cat back"
            setOnClickListener { prefs.edit().putBoolean(CatService.KEY_HIDDEN, false).apply(); refresh() }
        }, full)
        root.addView(Button(this).apply {
            text = "Open accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, full)
        root.addView(Button(this).apply {
            text = "Open app info (battery, restricted settings)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }, full)
        root.addView(CheckBox(this).apply {
            text = "Show detected ledges (debug)"
            isChecked = prefs.getBoolean(CatService.KEY_SHOW_LEDGES, false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(CatService.KEY_SHOW_LEDGES, on).apply() }
        })
        val offLabel = TextView(this).apply { setPadding(0, pad, 0, 0) }
        fun label(v: Int) { offLabel.text = "Vertical fine-tune: ${if (v > 0) "+" else ""}$v dp (+ moves the cat down)" }
        val cur = prefs.getInt(CatService.KEY_Y_OFFSET, 0)
        label(cur)
        root.addView(offLabel)
        root.addView(SeekBar(this).apply {
            max = 80; progress = cur + 40
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    label(p - 40); prefs.edit().putInt(CatService.KEY_Y_OFFSET, p - 40).apply()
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
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        // Opening the app brings a put-away cat back out.
        getSharedPreferences(CatService.PREFS, MODE_PRIVATE).edit().putBoolean(CatService.KEY_HIDDEN, false).apply()
        refresh()
    }

    private fun refresh() {
        val me = ComponentName(this, CatService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        val hidden = getSharedPreferences(CatService.PREFS, MODE_PRIVATE).getBoolean(CatService.KEY_HIDDEN, false)
        status.text = when {
            !enabled -> "Service: OFF (enable it in accessibility settings)"
            hidden -> "Service: on. Cat is put away."
            else -> "Service: on. Cat is out."
        } + "   (v" + packageManager.getPackageInfo(packageName, 0).versionName + ")"
        log.text = CrashLog.read(this)
    }
}
