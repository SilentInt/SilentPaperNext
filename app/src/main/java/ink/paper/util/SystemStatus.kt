package ink.paper.util

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings

data class BatteryState(val percent: Int, val charging: Boolean)
data class NetworkState(val wifiEnabled: Boolean, val wifiConnected: Boolean, val bluetooth: Boolean)

object SystemStatus {

    fun battery(context: Context): BatteryState {
        val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            (status == BatteryManager.BATTERY_STATUS_FULL && plugged != 0)
        return BatteryState(pct, charging)
    }

    @Suppress("DEPRECATION")
    fun network(context: Context): NetworkState {
        val wifi = runCatching {
            (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
        }.getOrDefault(false)
        val connected = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI)?.isConnected == true
        }.getOrDefault(false)
        val bt = runCatching { BluetoothAdapter.getDefaultAdapter()?.isEnabled == true }.getOrDefault(false)
        return NetworkState(wifi, connected, bt)
    }

    fun openWifiSettings(context: Context) {
        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
    }

    @Suppress("DEPRECATION")
    fun toggleWifi(context: Context) {
        if (Build.VERSION.SDK_INT >= 29) {
            openWifiSettings(context)
            return
        }
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wm.isWifiEnabled = !wm.isWifiEnabled
        }
    }

    fun openBluetoothSettings(context: Context) {
        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
    }

    fun canUseBluetooth(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @android.annotation.SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun toggleBluetooth(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 31 && !canUseBluetooth(context)) return false
        return runCatching {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
            if (adapter.isEnabled) adapter.disable() else adapter.enable()
            true
        }.getOrDefault(false)
    }
}
