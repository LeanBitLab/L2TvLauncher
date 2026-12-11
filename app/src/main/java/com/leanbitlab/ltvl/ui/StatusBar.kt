package com.leanbitlab.ltvl.ui

import android.app.usage.NetworkStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.Weather
import com.leanbitlab.ltvl.system.NotificationService
import com.leanbitlab.ltvl.system.WeatherReceiver
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Weather, TV inputs, notification bell, network and data usage chips left of the clock. */
class StatusBar(private val activity: LauncherActivity, private val bar: LinearLayout) {
    private val app = activity.application as LtvApp
    private val prefs = app.prefs
    private val weather = chip { app.packageManager.getLaunchIntentForPackage("org.breezyweather")?.let { activity.tryStart(it) } }
    private val inputs = chip { showInputs() }
    private val bell = chip { showNotifications() }
    private val network = chip { activity.tryStart(Intent(Settings.ACTION_WIFI_SETTINGS)) }
    private val data = chip { dataClicked() }
    private var inputList: List<Pair<String, String>> = emptyList() // id to label
    private var usage: Long? = null // null: no usage access
    private var started = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: android.net.Network) = post()
        override fun onLost(n: android.net.Network) = post()
        override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) = post()
        private fun post() { bar.post { if (started) refresh() } }
    }
    private val weatherReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    init {
        // Chips go before the clock, which is the last child.
        listOf(weather, inputs, bell, network, data).forEachIndexed { i, chip -> bar.addView(chip, i, params()) }
    }

    fun start() {
        started = true
        runCatching {
            val cm = ContextCompat.getSystemService(app, ConnectivityManager::class.java)!!
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        }
        ContextCompat.registerReceiver(activity, weatherReceiver, IntentFilter(WeatherReceiver.ACTION_STORED), ContextCompat.RECEIVER_NOT_EXPORTED)
        NotificationService.onChange = { bar.post { if (started) refresh() } }
        refresh()
    }

    fun stop() {
        started = false
        runCatching { ContextCompat.getSystemService(app, ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
        activity.unregisterReceiver(weatherReceiver)
        NotificationService.onChange = null
    }

    /** After a preference or a system state changed. */
    fun refresh() {
        listOf(weather, inputs, bell, network, data).forEach { it.decorate() }
        val warnings = prefs.showWeatherWarnings
        val parsed = if (prefs.showWeather) WeatherReceiver.latest(app)?.let { Weather.parse(it) } else null
        show(weather, parsed?.text(prefs.fahrenheit, warnings))

        val count = NotificationService.active().size
        show(bell, if (prefs.showNotifications && !(prefs.autoHideNotifications && count == 0))
            activity.getString(R.string.notification_bell) + if (count > 0) " $count" else "" else null)

        show(network, if (prefs.showNetwork) networkLabel() else null)
        show(inputs, if (prefs.showInputs && inputList.isNotEmpty()) activity.getString(R.string.inputs) else null)
        show(data, if (prefs.showData) dataLabel() else null)
        activity.scope.launch {
            val list = if (prefs.showInputs) withContext(app.iconDispatcher) { loadInputs() } else emptyList()
            val bytes = if (prefs.showData) withContext(app.iconDispatcher) { dataUsage(prefs.dataPeriod) } else null
            if (list != inputList || bytes != usage) {
                inputList = list
                usage = bytes
                show(inputs, if (prefs.showInputs && list.isNotEmpty()) activity.getString(R.string.inputs) else null)
                show(data, if (prefs.showData) dataLabel() else null)
            }
        }
    }

    private fun show(view: TextView, text: String?) {
        view.text = text
        view.visibility = if (text == null) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun networkLabel(): String = runCatching {
        // shortcut: first physical network with internet wins, not the system's default one
        val cm = ContextCompat.getSystemService(app, ConnectivityManager::class.java)!!
        var label: String? = null
        var vpn = false
        for (n in cm.allNetworks) {
            val c = cm.getNetworkCapabilities(n) ?: continue
            if (!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpn = true
            else if (label == null) label = when {
                c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" + wifiBars()
                c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
                else -> null
            }
        }
        (label ?: activity.getString(R.string.offline)) + if (vpn) " VPN" else ""
    }.getOrDefault(activity.getString(R.string.offline))

    @Suppress("DEPRECATION")
    private fun wifiBars(): String {
        val rssi = ContextCompat.getSystemService(app, WifiManager::class.java)?.connectionInfo?.rssi ?: return ""
        return " " + "▂▄▆█".take(WifiManager.calculateSignalLevel(rssi, 5))
    }

    private fun dataLabel(): String? {
        val bytes = usage
        if (bytes == null) return if (Build.VERSION.SDK_INT >= 23) activity.getString(R.string.grant_usage_access) else null
        val period = prefs.dataPeriod
        val name = activity.getString(when (period) { "weekly" -> R.string.weekly; "monthly" -> R.string.monthly; else -> R.string.daily })
        return "$name: ${formatBytes(bytes)}"
    }

    private fun dataClicked() {
        if (usage == null) {
            activity.tryStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        prefs.dataPeriod = when (prefs.dataPeriod) { "daily" -> "weekly"; "weekly" -> "monthly"; else -> "daily" }
        refresh()
    }

    /** Bytes since the start of the period, or null when usage access is missing (or below Android 6). */
    private fun dataUsage(period: String): Long? {
        if (Build.VERSION.SDK_INT < 23) return null
        val manager = ContextCompat.getSystemService(app, NetworkStatsManager::class.java) ?: return null
        val start = Calendar.getInstance()
        when (period) {
            "weekly" -> start.set(Calendar.DAY_OF_WEEK, start.firstDayOfWeek)
            "monthly" -> start.set(Calendar.DAY_OF_MONTH, 1)
        }
        listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { start.set(it, 0) }
        var total = 0L
        for (type in listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_ETHERNET)) {
            try {
                val bucket = manager.querySummaryForDevice(type, null, start.timeInMillis, System.currentTimeMillis())
                total += bucket.rxBytes + bucket.txBytes
            } catch (_: SecurityException) {
                return null
            } catch (_: Exception) {
                // a transport this device lacks (no SIM, no ethernet): counts as zero
            }
        }
        return total
    }

    private fun formatBytes(bytes: Long): String {
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < 4) { value /= 1024; unit++ }
        return (if (unit == 0) "%.0f" else "%.1f").format(value) + " " + listOf("B", "KB", "MB", "GB", "TB")[unit]
    }

    private fun loadInputs(): List<Pair<String, String>> = runCatching {
        val manager = app.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        manager.tvInputList.filter { it.isPassthroughInput }.map { it.id to (it.loadLabel(app)?.toString() ?: it.id) }
    }.getOrDefault(emptyList())

    private fun showInputs() = menu(activity, activity.getString(R.string.inputs), inputList.map { (id, label) ->
        label to {
            activity.tryStart(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)))
        }
    })

    private fun showNotifications() {
        val service = NotificationService.instance
        if (service == null) {
            activity.tryStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            return
        }
        val entries = mutableListOf<Pair<CharSequence, () -> Unit>>()
        val list = NotificationService.active()
        if (list.isNotEmpty()) entries += activity.getString(R.string.clear_all) to { service.cancelAllNotifications() }
        for (n in list) {
            val extras = n.notification.extras
            val text = extras?.getCharSequence("android.title") ?: n.packageName
            entries += text to { runCatching { service.cancelNotification(n.key) } }
        }
        if (entries.isEmpty()) entries += activity.getString(R.string.no_notifications) to {}
        menu(activity, activity.getString(R.string.notification_bell), entries)
    }

    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginEnd = (16 * activity.resources.displayMetrics.density).toInt() }

    private fun chip(onClick: () -> Unit) = TextView(activity).apply {
        val density = resources.displayMetrics.density
        isFocusable = true
        isClickable = true
        visibility = android.view.View.GONE
        textSize = 16f
        setTextColor(Color.WHITE)
        setShadowLayer(4f, 0f, 2f, 0x80000000.toInt())
        setPadding((12 * density).toInt(), (4 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
        setOnClickListener { onClick() }
        decorate()
    }

    /** The focus ring follows the accent colour, so it is rebuilt after a style change. */
    private fun TextView.decorate() {
        val density = resources.displayMetrics.density
        fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
            cornerRadius = 14 * density
            setColor(fill)
            setStroke(density.toInt().coerceAtLeast(1), stroke)
        }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(0x4D000000, cardStyle(prefs).accent))
            addState(intArrayOf(), shape(0x4D000000, 0x1FFFFFFF))
        }
    }
}
