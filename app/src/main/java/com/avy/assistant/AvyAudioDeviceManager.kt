package com.avy.assistant

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Build
import android.util.Log

/**
 * Central audio-route coordinator for VICKY speech capture.
 * Android's SpeechRecognizer owns the actual capture stream; this manager only
 * requests a supported communication route and reports the devices Android exposes.
 * It never promises that a provider will honor a particular input device.
 */
object AvyAudioDeviceManager {
    private const val TAG = "VICKYAudioManager"
    private var captureRequested = false
    private var previousAudioMode: Int? = null
    private var scoRequested = false
    private var lastRouteLabel = "फोन का डिफॉल्ट माइक्रोफोन"

    data class Snapshot(
        val inputDevices: List<String>,
        val outputDevices: List<String>,
        val preferredRoute: String,
        val bluetoothMicAvailable: Boolean,
        val wiredMicAvailable: Boolean,
        val usbMicAvailable: Boolean
    )

    @Synchronized
    fun beginSpeechCapture(context: Context): String {
        captureRequested = true
        val app = context.applicationContext
        val manager = app.getSystemService(AudioManager::class.java) ?: return lastRouteLabel
        val snapshot = inspect(app)
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                // BLUETOOTH_CONNECT is a runtime permission on Android 12+.
                // Do not query Bluetooth communication endpoints until it is granted.
                val canInspectBluetooth = ContextCompat.checkSelfPermission(
                    app, Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
                val available = if (canInspectBluetooth) manager.availableCommunicationDevices else emptyList()
                val inputTypes = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { it.type }.toSet()
                val preferred = (if (canInspectBluetooth)
                    available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET && it.type in inputTypes }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO && it.type in inputTypes }
                    else null)
                    ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET && it.type in inputTypes }
                    ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET && it.type in inputTypes }
                if (preferred != null) {
                    if (manager.setCommunicationDevice(preferred)) {
                        lastRouteLabel = deviceLabel(preferred)
                        Log.i(TAG, "Communication route selected: $lastRouteLabel")
                    } else {
                        try { manager.clearCommunicationDevice() } catch (_: Exception) {}
                        lastRouteLabel = "Android का ऑटो-रूट (${snapshot.inputDevices.joinToString().ifBlank { "फोन माइक्रोफोन" }})"
                        Log.w(TAG, "Android declined communication route ${deviceLabel(preferred)}")
                    }
                } else {
                    // Clear a previously selected headset if it was disconnected.
                    try { manager.clearCommunicationDevice() } catch (_: Exception) {}
                    // Do not force speaker/earpiece. Let Android and the speech provider
                    // choose the built-in input when no external communication headset exists.
                    lastRouteLabel = if (snapshot.bluetoothMicAvailable || snapshot.wiredMicAvailable || snapshot.usbMicAvailable)
                        "बाहरी माइक्रोफोन दिखा, लेकिन communication route उपलब्ध नहीं; Android auto-route"
                    else "फोन का डिफॉल्ट माइक्रोफोन"
                }
            } else {
                val scoInput = manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                val scoOutput = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                if (scoInput && scoOutput) {
                    if (!scoRequested) {
                        if (previousAudioMode == null) previousAudioMode = manager.mode
                        manager.mode = AudioManager.MODE_IN_COMMUNICATION
                        manager.startBluetoothSco()
                        manager.isBluetoothScoOn = true
                        scoRequested = true
                    }
                    lastRouteLabel = "Bluetooth Headset (SCO अनुरोध; Android पुष्टि लंबित)"
                } else {
                    if (scoRequested) stopLegacySco(manager)
                    lastRouteLabel = when {
                        snapshot.wiredMicAvailable -> "Wired Headset (Android auto-route)"
                        snapshot.usbMicAvailable -> "USB Headset (Android auto-route)"
                        else -> "फोन का डिफॉल्ट माइक्रोफोन"
                    }
                }
            }
        } catch (security: SecurityException) {
            if (Build.VERSION.SDK_INT < 31 && scoRequested) stopLegacySco(manager)
            Log.w(TAG, "Audio route permission denied; keeping Android default route", security)
            lastRouteLabel = "Android का डिफॉल्ट ऑडियो रूट (अनुमति उपलब्ध नहीं)"
        } catch (error: Exception) {
            if (Build.VERSION.SDK_INT < 31 && scoRequested) stopLegacySco(manager)
            Log.w(TAG, "Could not select external audio route; using system default", error)
            lastRouteLabel = "Android का डिफॉल्ट ऑडियो रूट"
        }
        return lastRouteLabel
    }

    @Synchronized
    fun refreshRouteIfCapturing(context: Context): String =
        if (captureRequested) beginSpeechCapture(context) else inspect(context).preferredRoute

    @Synchronized
    fun endSpeechCapture(context: Context) {
        captureRequested = false
        val manager = context.applicationContext.getSystemService(AudioManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                manager.clearCommunicationDevice()
            } else if (scoRequested) {
                stopLegacySco(manager)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not restore previous audio route", error)
        }
        lastRouteLabel = "फोन का डिफॉल्ट माइक्रोफोन"
    }

    private fun stopLegacySco(manager: AudioManager) {
        try { manager.isBluetoothScoOn = false } catch (_: Exception) {}
        try { manager.stopBluetoothSco() } catch (_: Exception) {}
        scoRequested = false
        previousAudioMode?.let { oldMode ->
            // Avoid overwriting a mode change made by an active phone call.
            if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) manager.mode = oldMode
        }
        previousAudioMode = null
    }

    fun inspect(context: Context): Snapshot {
        val manager = context.applicationContext.getSystemService(AudioManager::class.java)
        if (manager == null) return Snapshot(emptyList(), emptyList(), "ऑडियो सेवा उपलब्ध नहीं", false, false, false)
        val inputs = try { manager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() } catch (_: Exception) { emptyList() }
        val outputs = try { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() } catch (_: Exception) { emptyList() }
        val btTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO).let { base ->
            if (Build.VERSION.SDK_INT >= 31) base + AudioDeviceInfo.TYPE_BLE_HEADSET else base
        }
        val wiredMic = inputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
        val usbMic = inputs.any { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        val bluetoothMic = inputs.any { it.type in btTypes }
        return Snapshot(
            inputs.map { deviceLabel(it) }, outputs.map { deviceLabel(it) }, lastRouteLabel,
            bluetoothMic, wiredMic, usbMic
        )
    }

    private fun deviceLabel(device: AudioDeviceInfo): String = when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Hands-Free"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones (आउटपुट)"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "फोन माइक्रोफोन"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "फोन स्पीकर"
        else -> device.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Audio Device ${device.type}"
    }
}
