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
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.Place
import com.leanbitlab.ltvl.data.Weather
import com.leanbitlab.ltvl.data.currentTempC
import com.leanbitlab.ltvl.system.NotificationService
import com.leanbitlab.ltvl.system.WeatherReceiver
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Weather, TV inputs, notification bell, network and data usage chips left of the clock. */
class StatusBar(private val activity: LauncherActivity, private val left: LinearLayout, private val right: LinearLayout) {
    private val app = activity.application as LtvApp
    private val prefs = app.prefs
    private val clock = right.findViewById<TextView>(R.id.clock).apply { box(iconOnly = false) }
    private val settings = chip(R.drawable.ic_status_settings, R.string.settings) { activity.toggleDrawer() }
    val weather: TextView = chip { app.packageManager.getLaunchIntentForPackage("org.breezyweather")?.let { activity.tryStart(it) } }
    private val inputs = chip(R.drawable.ic_status_tv, R.string.inputs) { showInputs() }
    private val bell = chip(R.drawable.ic_status_bell, R.string.notification_bell) { showNotifications() }
    private val network = chip(R.drawable.ic_status_wifi, R.string.network_indicator) { activity.tryStart(Intent(if (vpnActive) Settings.ACTION_VPN_SETTINGS else Settings.ACTION_WIFI_SETTINGS)) }
    private val data = chip(R.drawable.ic_status_data, R.string.data_usage) { dataClicked() }
    private val speed = chip(0, R.string.network_speed) {}
    private var lastBytes = 0L
    private var lastTime = 0L
    private var ticking = false
    private val tick = object : Runnable {
        override fun run() {
            val now = android.os.SystemClock.elapsedRealtime()
            val bytes = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
            val rate = if (lastTime == 0L || bytes < lastBytes) 0L else (bytes - lastBytes) * 1000 / (now - lastTime).coerceAtLeast(1)
            lastBytes = bytes
            lastTime = now
            show(speed, formatBytes(rate) + "/s")
            if (started && prefs.showNetworkSpeed) left.postDelayed(this, 1000) else ticking = false
        }
    }
    private var inputList: List<Pair<String, String>> = emptyList() // id to label
    /** The period and its bytes. Null: not loaded yet. No bytes: no usage access. */
    private var usage: Pair<String, Long?>? = null
    private var loading: Job? = null
    private var started = false

    /** Kept from the callback: newer Android returns nothing from ConnectivityManager.allNetworks to an app. */
    private val networks = HashMap<android.net.Network, NetworkCapabilities>()

    private val main = Handler(Looper.getMainLooper())

    private val callback = object : ConnectivityManager.NetworkCallback() {
        // Before Android 8 a network that is already connected may report only this.
        override fun onAvailable(n: android.net.Network) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return
            val c = ContextCompat.getSystemService(app, ConnectivityManager::class.java)?.getNetworkCapabilities(n) ?: return
            post { networks[n] = c }
        }
        override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) = post { networks[n] = c }
        override fun onLost(n: android.net.Network) = post { networks.remove(n) }
        private fun post(change: () -> Unit) { main.post { change(); if (started) showNetwork() } } // signal changes are frequent: not a full refresh
    }
    private val weatherReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    init {
        // As in the Flutter app: settings and status icons on the left, weather beside the clock on the right.
        listOf(settings, inputs, bell, network, data, speed).forEach { left.addView(it, params()) }
        right.addView(weather, 0, params())
        settings.visibility = android.view.View.VISIBLE
        settings.setOnLongClickListener {
            activity.tryStart(Intent(Settings.ACTION_SETTINGS))
            true // or a failure opens the drawer as well
        }
    }

    private var bellQueued = false
    private var lastWeatherTry = 0L
    private var triedPlace: Place? = null

    /** The built-in weather: the cached temperature, refreshed after 30 minutes (5 after a failure). */
    private fun builtinWeather(): Weather? {
        val place = prefs.place ?: return null
        val cache = prefs.weatherCache
        val now = System.currentTimeMillis()
        if (Weather.due(cache?.second, now, place != triedPlace, lastWeatherTry)) {
            lastWeatherTry = now
            triedPlace = place
            activity.scope.launch {
                val temp = withContext(app.netDispatcher) { currentTempC(place) }
                if (temp != null && prefs.place == place) {
                    prefs.weatherCache = temp to System.currentTimeMillis()
                    if (started) refresh()
                }
            }
        }
        return cache?.let { Weather(it.first, null) }
    }

    fun focusFirst() { settings.requestFocusFromTouch() }

    fun start() {
        started = true
        networks.clear() // the registration below replays every current network
        settling = true
        main.postDelayed(settled, 1000)
        runCatching {
            val cm = ContextCompat.getSystemService(app, ConnectivityManager::class.java)!!
            cm.registerNetworkCallback(NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), callback)
        }
        ContextCompat.registerReceiver(activity, weatherReceiver, IntentFilter(WeatherReceiver.ACTION_STORED), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Busy apps post many times a second: at most two updates a second, and not a full refresh.
        NotificationService.onChange = {
            if (!bellQueued) {
                bellQueued = true
                main.postDelayed({ bellQueued = false; if (started) updateBell() }, 500)
            }
        }
        refresh()
    }

    fun stop() {
        started = false
        loading?.cancel()
        main.removeCallbacks(settled)
        left.removeCallbacks(tick)
        ticking = false
        runCatching { ContextCompat.getSystemService(app, ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
        activity.unregisterReceiver(weatherReceiver)
        NotificationService.onChange = null
    }

    /** After a preference or a system state changed. */
    fun refresh() {
        listOf(settings, weather, inputs, bell, network, data, speed, clock).forEach { it.decorate() }
        // Below a big clock the small one comes and goes, so the weather takes the corner and stays there.
        val at = if (prefs.appsAtBottom) 1 else 0
        if (right.indexOfChild(weather) != at) {
            right.removeView(weather)
            right.addView(weather, at, params().apply { if (at == 1) { marginStart = marginEnd; marginEnd = 0 } })
        }
        val warnings = prefs.showWeatherWarnings
        val parsed = if (prefs.showWeather) WeatherReceiver.latest(app)?.let { (json, at) -> Weather.parse(json, at) } else null
        show(weather, if (prefs.showWeather) (parsed ?: builtinWeather())?.text(activity, activity.locale, prefs.fahrenheit, warnings) else null)

        updateBell()
        showNetwork()
        show(inputs, if (prefs.showInputs && inputList.isNotEmpty()) "" else null)
        show(data, if (prefs.showData) dataLabel() else null)
        if (prefs.showNetworkSpeed) {
            if (!ticking) { ticking = true; lastTime = 0L; left.post(tick) }
        } else {
            left.removeCallbacks(tick) // a queued tick would show the chip again
            ticking = false
            show(speed, null)
        }
        loading?.cancel() // an older answer must not replace a newer one
        loading = activity.scope.launch {
            val list = if (prefs.showInputs) withContext(app.iconDispatcher) { loadInputs() } else emptyList()
            val period = prefs.dataPeriod
            val used = if (prefs.showData) withContext(app.iconDispatcher) { period to dataUsage(period) } else null
            if (list != inputList || used != usage) {
                inputList = list
                usage = used
                show(inputs, if (prefs.showInputs && list.isNotEmpty()) "" else null)
                show(data, if (prefs.showData) dataLabel() else null)
            }
        }
    }

    /** Just after [start] Android has not named the networks yet: that is not "Offline". */
    private var settling = false
    private val settled = Runnable { settling = false; if (started) showNetwork() }

    private fun showNetwork() {
        if (prefs.showNetwork && settling && networks.values.none {
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }) return
        show(network, if (prefs.showNetwork) networkText() else null)
    }

    private fun updateBell() {
        val count = NotificationService.active(prefs).size
        show(bell, if (prefs.showNotifications && !(prefs.autoHideNotifications && count == 0)) (if (count > 0) "$count" else "") else null)
    }

    private fun show(view: TextView, text: String?) {
        view.text = text
        (view.tag as? String)?.let { view.contentDescription = if (text.isNullOrEmpty()) it else "$it, $text" }
        // Drawable padding with no text beside the icon would leave the chip lopsided.
        view.compoundDrawablePadding = if (text.isNullOrEmpty()) 0 else (6 * view.resources.displayMetrics.density).toInt()
        view.box(iconOnly = text.isNullOrEmpty())
        view.visibility = if (text == null) android.view.View.GONE else android.view.View.VISIBLE
    }

    /** Sets the network icon and returns the text beside it: "" normally, "Offline" or "VPN" otherwise. */
    private fun networkText(): String {
        val online = networks.values.filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        vpnActive = online.any { it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
        // The order in which Android itself prefers them.
        val icon = listOf(
            NetworkCapabilities.TRANSPORT_ETHERNET to R.drawable.ic_status_ethernet,
            NetworkCapabilities.TRANSPORT_WIFI to R.drawable.ic_status_wifi,
            NetworkCapabilities.TRANSPORT_CELLULAR to R.drawable.ic_status_cellular,
        ).firstOrNull { (type, _) -> online.any { it.hasTransport(type) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } }?.second
        network.setCompoundDrawablesRelativeWithIntrinsicBounds(icon ?: R.drawable.ic_status_wifi, 0, 0, 0)
        network.compoundDrawablesRelative[0].mutate().alpha = if (icon == null) 128 else 255 // the text stays readable
        return if (icon == null) activity.getString(R.string.offline) else if (vpnActive) "VPN" else ""
    }

    private var vpnActive = false

    private fun dataLabel(): String? {
        if (Build.VERSION.SDK_INT < 23) return null
        val (period, bytes) = usage ?: return ""
        if (bytes == null) return activity.getString(R.string.grant_usage_access)
        val name = activity.getString(when (period) { "weekly" -> R.string.weekly; "monthly" -> R.string.monthly; else -> R.string.daily })
        return "$name: ${formatBytes(bytes)}"
    }

    private fun dataClicked() {
        if ((usage ?: return).second == null) {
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
        // Honour Settings > Inputs (API 24+): skip hidden inputs, use the user's custom name.
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
        manager.tvInputList.filter { it.isPassthroughInput && !(modern && it.isHidden(app)) }.map {
            val custom = if (modern) it.loadCustomLabel(app)?.toString()?.trim() else null
            it.id to (custom?.takeIf(String::isNotEmpty) ?: it.loadLabel(app)?.toString() ?: it.id)
        }
    }.getOrDefault(emptyList())

    private fun showInputs() {
        val manager = app.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        // The input's own icon (HDMI, composite...), if the system gives one.
        val icons = inputList.map { (id, _) ->
            runCatching { manager?.getTvInputInfo(id)?.loadIcon(app) }.getOrNull()
        }
        val size = (32 * activity.resources.displayMetrics.density).toInt()
        menu(activity, activity.getString(R.string.inputs),
            inputList.map { (id, label) -> label as CharSequence to { activity.tryStart(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id))) } },
            icons = inputList.indices.map { i -> icons[i]?.constantState?.newDrawable()?.mutate()?.also { it.setBounds(0, 0, size, size) } })
    }

    private fun showNotifications() {
        val service = NotificationService.instance
        if (service == null) {
            activity.tryStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            return
        }
        val entries = mutableListOf<Pair<CharSequence, () -> Unit>>()
        val list = NotificationService.active(prefs)
        if (list.isNotEmpty()) entries += activity.getString(R.string.clear_all) to { NotificationService.instance?.cancelAllNotifications() } // access may be revoked while the menu is open
        for (n in list) {
            val extras = n.notification.extras
            val text = extras?.getCharSequence("android.title") ?: n.packageName
            entries += text to {
                menu(activity, text, listOf(
                    activity.getString(R.string.dismiss) to { runCatching { service.cancelNotification(n.key) } },
                    activity.getString(R.string.block_notifications) to { prefs.blockNotifications(n.packageName, true); refresh() },
                ))
            }
        }
        if (entries.isEmpty()) entries += activity.getString(R.string.no_notifications) to {}
        menu(activity, activity.getString(R.string.notification_bell), entries)
    }

    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginEnd = (16 * activity.resources.displayMetrics.density).toInt() }

    private fun chip(icon: Int = 0, description: Int = 0, onClick: () -> Unit) = TextView(activity).apply {
        if (icon != 0) {
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        }
        if (description != 0) {
            contentDescription = activity.getString(description)
            tag = contentDescription // show() adds the current value to it
        }
        isFocusable = true
        isClickable = true
        visibility = android.view.View.GONE
        textSize = 16f
        setTextColor(Color.WHITE)
        setShadowLayer(4f, 0f, 2f, 0x80000000.toInt())
        box(iconOnly = true)
        setOnClickListener { onClick() }
        decorate()
    }

    /** A 24dp icon alone gets the same margin on all sides, a 36dp square. Text gets a little more at its sides, at the same height. */
    private fun TextView.box(iconOnly: Boolean) {
        val density = resources.displayMetrics.density
        val side = ((if (iconOnly) 6 else 10) * density).toInt()
        val top = (6 * density).toInt()
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (36 * density).toInt()
        setPadding(side, top, side, top)
    }

    /** The focus colour and the corners follow the style, so it is rebuilt after a change. */
    private fun TextView.decorate() {
        val style = cardStyle(prefs)
        val density = resources.displayMetrics.density
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedBox(style.accent, density, style.boxCornerDp))
            addState(intArrayOf(), GradientDrawable().apply {
                cornerRadius = style.boxCornerDp * density
                setColor(0x8C000000.toInt()) // white text stays readable on a white picture
                setStroke(density.toInt().coerceAtLeast(1), 0x1FFFFFFF)
            })
        }
    }
}
