package ink.paper.util

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings

data class BatteryState(val percent: Int, val charging: Boolean)
data class NetworkState(
    val wifiEnabled: Boolean,
    val wifiConnected: Boolean,
    val bluetooth: Boolean,
    val wifiSsid: String? = null,
    val bluetoothName: String? = null
)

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
        return NetworkState(
            wifiEnabled = wifi,
            wifiConnected = connected,
            bluetooth = bt,
            wifiSsid = if (connected) wifiSsid(context) else null,
            bluetoothName = if (bt) bluetoothName(context) else null
        )
    }

    @Suppress("DEPRECATION")
    private fun wifiSsid(context: Context): String? {
        // SSID is location-sensitive since Android 8.1; without the runtime
        // permission the framework returns "<unknown ssid>".
        if (Build.VERSION.SDK_INT >= 27 &&
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return null
        val raw = runCatching { manager.connectionInfo?.ssid }.getOrNull() ?: return null
        if (raw.isEmpty() || raw == "<unknown ssid>") return null
        return raw.trim('"')
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun bluetoothName(context: Context): String? {
        if (Build.VERSION.SDK_INT < 18) return null
        if (Build.VERSION.SDK_INT >= 31 && !canUseBluetooth(context)) return null
        return ConnectedBluetooth.name(context)
    }

    /** Kept separate so API 17 never verifies references to API 18 classes. */
    @android.annotation.TargetApi(18)
    private object ConnectedBluetooth {
        @android.annotation.SuppressLint("MissingPermission")
        fun name(context: Context): String? {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: return null
            val profiles = intArrayOf(
                BluetoothProfile.A2DP,
                BluetoothProfile.HEADSET,
                BluetoothProfile.GATT
            )
            for (profile in profiles) {
                val device = runCatching {
                    manager.getConnectedDevices(profile).firstOrNull()
                }.getOrNull() ?: continue
                val name = runCatching { device.name }.getOrNull()
                if (!name.isNullOrBlank()) return name
            }
            return null
        }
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
