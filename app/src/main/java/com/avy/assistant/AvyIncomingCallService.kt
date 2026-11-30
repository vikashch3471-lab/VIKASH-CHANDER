package com.avy.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.CallAudioState
import android.util.Log

/**
 * Incoming-call controls available only while VICKY is selected as the user's
 * default phone app. Android owns the call UI/telecom state; VICKY does not
 * secretly answer calls.
 */
class AvyIncomingCallService : InCallService() {
    private val trackedCalls = mutableSetOf<Call>()
    private val callbacks = mutableMapOf<Call, Call.Callback>()

    private fun refreshSelectedCall() {
        // Prefer a ringing call for answer/reject; otherwise track the newest live call.
        activeCall = trackedCalls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: trackedCalls.lastOrNull { it.state != Call.STATE_DISCONNECTED }
    }

    private fun publishCallState(active: Boolean, ringing: Boolean = false, audioState: CallAudioState? = null) {
        val intent = Intent(ACTION_CALL_STATE).setPackage(packageName)
            .putExtra(EXTRA_CALL_ACTIVE, active)
            .putExtra(EXTRA_CALL_RINGING, ringing)
        audioState?.let {
            intent.putExtra(EXTRA_AUDIO_ROUTE, it.route)
            intent.putExtra(EXTRA_SUPPORTED_AUDIO_ROUTES, it.supportedRouteMask)
            intent.putExtra(EXTRA_MUTED, it.isMuted)
        }
        sendBroadcast(intent)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        // Do not force a route: Android/Telecom owns Bluetooth, wired and speaker routing.
        publishCallState(
            trackedCalls.any { it.state != Call.STATE_RINGING && it.state != Call.STATE_DISCONNECTED },
            trackedCalls.any { it.state == Call.STATE_RINGING },
            audioState
        )
        Log.i("VICKYCall", "Telecom audio route=${audioState.route}, supported=${audioState.supportedRouteMask}")
    }
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        trackedCalls.add(call)
        refreshSelectedCall()
        if (call.state == Call.STATE_RINGING) showIncomingCall(call)
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                refreshSelectedCall()
                if (state == Call.STATE_RINGING) showIncomingCall(call)
                if (state == Call.STATE_DISCONNECTED) {
                    trackedCalls.remove(call)
                    callbacks.remove(call)?.let { try { call.unregisterCallback(it) } catch (_: Exception) {} }
                    refreshSelectedCall()
                    if (trackedCalls.none { it.state == Call.STATE_RINGING }) dismissIncomingCall()
                }
                publishCallState(
                    trackedCalls.any { it.state != Call.STATE_RINGING && it.state != Call.STATE_DISCONNECTED },
                    trackedCalls.any { it.state == Call.STATE_RINGING }
                )
            }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        publishCallState(
            call.state != Call.STATE_RINGING,
            call.state == Call.STATE_RINGING
        )
    }

    override fun onCallRemoved(call: Call) {
        trackedCalls.remove(call)
        callbacks.remove(call)?.let { try { call.unregisterCallback(it) } catch (_: Exception) {} }
        refreshSelectedCall()
        publishCallState(
            trackedCalls.any { it.state != Call.STATE_RINGING && it.state != Call.STATE_DISCONNECTED },
            trackedCalls.any { it.state == Call.STATE_RINGING }
        )
        if (trackedCalls.none { it.state == Call.STATE_RINGING }) dismissIncomingCall()
        super.onCallRemoved(call)
    }

    override fun onDestroy() {
        callbacks.forEach { (call, callback) ->
            try { call.unregisterCallback(callback) } catch (_: Exception) {}
        }
        callbacks.clear()
        trackedCalls.clear()
        activeCall = null
        dismissIncomingCall()
        super.onDestroy()
    }

    private fun showIncomingCall(call: Call) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "VICKY Incoming Calls", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val answer = PendingIntent.getBroadcast(
            this, 7801, Intent(this, AvyCallActionReceiver::class.java).setAction(ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val reject = PendingIntent.getBroadcast(
            this, 7802, Intent(this, AvyCallActionReceiver::class.java).setAction(ACTION_REJECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle("VICKY • आने वाली कॉल")
            .setContentText("कॉल का जवाब दें या अस्वीकार करें")
            .setCategory(Notification.CATEGORY_CALL)
            .setPriority(Notification.PRIORITY_MAX)
            .setOngoing(true)
            .addAction(android.R.drawable.sym_action_call, "कॉल उठाएँ", answer)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "काटें", reject)
            .build()
        manager.notify(CALL_NOTIFICATION, notification)
    }

    private fun dismissIncomingCall() {
        getSystemService(NotificationManager::class.java).cancel(CALL_NOTIFICATION)
    }

    companion object {
        private const val CHANNEL = "avy_incoming_calls"
        private const val CALL_NOTIFICATION = 7803
        const val ACTION_CALL_STATE = "com.avy.assistant.action.CALL_STATE"
        const val EXTRA_CALL_ACTIVE = "call_active"
        const val EXTRA_CALL_RINGING = "call_ringing"
        const val EXTRA_AUDIO_ROUTE = "audio_route"
        const val EXTRA_SUPPORTED_AUDIO_ROUTES = "supported_audio_routes"
        const val EXTRA_MUTED = "muted"
        const val ACTION_ANSWER = "com.avy.assistant.action.ANSWER_CALL"
        const val ACTION_REJECT = "com.avy.assistant.action.REJECT_CALL"
        @Volatile internal var activeCall: Call? = null

        fun answerCurrentCall(): Boolean {
            val call = activeCall ?: return false
            if (call.state != Call.STATE_RINGING) return false
            return try { call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY); true }
            catch (e: Exception) { Log.e("VICKYCall", "Voice answer failed", e); false }
        }

        fun rejectCurrentCall(): Boolean {
            val call = activeCall ?: return false
            if (call.state != Call.STATE_RINGING) return false
            return try { call.reject(false, null); true }
            catch (e: Exception) { Log.e("VICKYCall", "Voice reject failed", e); false }
        }

        internal fun handleAction(context: Context, action: String?) {
            val call = activeCall ?: return
            try {
                when (action) {
                    ACTION_ANSWER -> if (call.state == Call.STATE_RINGING) call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
                    ACTION_REJECT -> if (call.state == Call.STATE_RINGING) call.reject(false, null)
                }
                context.getSystemService(NotificationManager::class.java).cancel(CALL_NOTIFICATION)
            } catch (e: Exception) {
                Log.e("VICKYCall", "Call action failed", e)
            }
        }
    }
}

class AvyCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AvyIncomingCallService.handleAction(context, intent.action)
    }
}
