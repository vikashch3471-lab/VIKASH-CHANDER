package com.avy.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.provider.ContactsContract
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.content.pm.PackageManager
import android.Manifest
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.telecom.TelecomManager
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.widget.Toast
import java.util.Locale

/**
 * Opt-in, visible foreground microphone service. Recognition is restarted after
 * each phrase; Android/device speech providers may still stop or throttle it.
 */
class AvyListeningService : Service(), TextToSpeech.OnInitListener {
    private var recognizer: SpeechRecognizer? = null
    private var sherpaEngine: SherpaWakeWordEngine? = null
    @Volatile private var awaitingCommandFromKws = false
    @Volatile private var sherpaRunning = false
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isStopping = false
    private var isSpeaking = false
    private var isProcessingCommand = false
    private var recognizerReady = false
    private var recognizerErrorCount = 0
    // Sherpa-ONNX handles the offline wake phrase; Android SpeechRecognizer handles the command after wake.
    private var awaitingCommandUntilMs = 0L
    private var externalMicInUse = false
    private var phoneCallActive = false
    private var usingOnDeviceRecognizer = false
    // A foreground screen (currently Search Voice) may temporarily borrow the mic.
    // While paused, the background recognizer must not restart itself.
    private var foregroundMicRequested = false
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (captureIsActive()) AvyAudioDeviceManager.refreshRouteIfCapturing(this@AvyListeningService)
            publishAudioEnvironment("ऑडियो डिवाइस जुड़ा")
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (captureIsActive()) AvyAudioDeviceManager.refreshRouteIfCapturing(this@AvyListeningService)
            publishAudioEnvironment("ऑडियो डिवाइस हटाया गया")
        }
    }
    private val callStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AvyIncomingCallService.ACTION_CALL_STATE) return
            phoneCallActive = intent.getBooleanExtra(AvyIncomingCallService.EXTRA_CALL_ACTIVE, false)
            val ringing = intent.getBooleanExtra(AvyIncomingCallService.EXTRA_CALL_RINGING, false)
            if (phoneCallActive) {
                handler.removeCallbacks(listenRunnable)
                try { recognizer?.cancel() } catch (_: Exception) {}
                sherpaEngine?.stop()
                sherpaRunning = false
                awaitingCommandFromKws = false
                AvyAudioDeviceManager.endSpeechCapture(this@AvyListeningService)
                Log.i(TAG, "Pausing VICKY microphone while a call is connected/dialing")
            } else if (ringing) {
                // Best-effort voice answer/reject while ringing. Android/OEM may still
                // reserve or suppress microphone capture; notification controls remain available.
                if (!isStopping && !externalMicInUse) scheduleListening(500)
                Log.i(TAG, "Incoming call is ringing; keeping VICKY command listening best-effort")
            } else if (!isStopping && !externalMicInUse) {
                scheduleListening(1400)
            }
            val route = intent.getIntExtra(AvyIncomingCallService.EXTRA_AUDIO_ROUTE, -1)
            if (route != -1) Log.i(TAG, "Android Telecom selected call audio route=$route")
        }
    }
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val recordingCallback = if (Build.VERSION.SDK_INT >= 29) object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            // Do not infer an external microphone owner from configs.size: Android speech
            // providers can expose multiple recording configurations for one VICKY session.
            // isClientSilenced is the public signal that this capture is actually muted by
            // Android's microphone arbitration (for example, another app has priority).
            val externalActive = configs.any { it.isClientSilenced }
            if (externalActive != externalMicInUse) {
                externalMicInUse = externalActive
                if (externalActive) {
                    handler.removeCallbacks(listenRunnable)
                    try { recognizer?.cancel() } catch (_: Exception) {}
                    sherpaEngine?.stop()
                    sherpaRunning = false
                    awaitingCommandFromKws = false
                    AvyAudioDeviceManager.endSpeechCapture(this@AvyListeningService)
                    Log.i(TAG, "Pausing VICKY while a supported external app records audio")
                } else if (!isStopping && !phoneCallActive) {
                    scheduleListening(900)
                }
            }
        }
    } else null
    private var pendingSpeech: String? = null
    private val startupTimeout = Runnable {
        if (!isStopping && !recognizerReady) {
            Log.e(TAG, "SpeechRecognizer did not become ready within startup timeout")
            sendStatus(false, "वॉइस सेवा शुरू हुई, लेकिन फोन का Speech Recognizer जवाब नहीं दे रहा। Google ऐप/स्पीच सर्विस और इंटरनेट जाँचें, फिर दोबारा शुरू करें।")
            stopListeningService()
        }
    }
    private val selectedLocale: String by lazy { getSharedPreferences("avy_settings", MODE_PRIVATE).getString("speech_locale", "hi-IN") ?: "hi-IN" }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        createNotificationChannel()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "RECORD_AUDIO permission missing when AvyListeningService started")
            sendStatus(false, "माइक्रोफोन अनुमति नहीं मिली। VICKY को अनुमति देकर फिर शुरू करें।")
            stopSelf()
            return
        }
        val openApp = PendingIntent.getActivity(
            this, 4108, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 4109, Intent(this, AvyListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("VICKY वॉइस सेवा")
            .setContentText("Hey Vicky कहें। ऑफलाइन वेक-वर्ड सुनना चालू है।")
            .setContentIntent(openApp)
            .addAction(android.R.drawable.ic_media_pause, "सुनना बंद करें", stopIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            // Do not report success yet: SpeechRecognizer still has to initialize.
        } catch (e: SecurityException) {
            Log.e(TAG, "Foreground microphone service permission failure", e)
            sendStatus(false, "Android ने माइक्रोफोन सर्विस शुरू करने से रोका: ${e.message ?: "अनुमति जाँचें"}")
            stopSelf()
            return
        } catch (e: RuntimeException) {
            Log.e(TAG, "Foreground service failed to start", e)
            sendStatus(false, "बैकग्राउंड सर्विस शुरू नहीं हुई: ${e.message ?: "सिस्टम त्रुटि"}")
            stopSelf()
            return
        }
        if (Build.VERSION.SDK_INT >= 29 && recordingCallback != null) {
            try { audioManager.registerAudioRecordingCallback(recordingCallback, handler) }
            catch (e: Exception) { Log.w(TAG, "Audio recording observer unavailable", e) }
        }
        try {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
            val filter = IntentFilter(AvyIncomingCallService.ACTION_CALL_STATE)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(callStateReceiver, filter, RECEIVER_NOT_EXPORTED)
            else registerReceiver(callStateReceiver, filter)
            publishAudioEnvironment("ऑडियो मोड जाँचा गया")
        } catch (e: Exception) {
            Log.w(TAG, "Audio environment observer unavailable", e)
        }
        tts = TextToSpeech(this, this)
        try {
            sherpaEngine = SherpaWakeWordEngine(
                service = this,
                onWakeWord = { handler.post { beginCommandListening() } },
                onError = { error -> handler.post {
                    sherpaRunning = false
                    Log.e(TAG, "Sherpa wake-word engine error: $error")
                    sendStatus(false, "ऑफलाइन Hey Vicky इंजन शुरू नहीं हुआ: $error")
                } },
            )
            handler.postDelayed({ startSherpaListening() }, 700)
        } catch (e: Exception) {
            Log.e(TAG, "Sherpa initialization failed", e)
            sendStatus(false, "Sherpa इंजन शुरू नहीं हुआ: ${e.message ?: e.javaClass.simpleName}")
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_FOR_FOREGROUND_MIC -> {
                pauseForForegroundMicInternal()
                return START_STICKY
            }
            ACTION_RESUME_BACKGROUND_MIC -> {
                resumeBackgroundMicInternal()
                return START_STICKY
            }
        }
        if (intent?.action == ACTION_STOP) {
            stopListeningService()
            return START_NOT_STICKY
        }
        // If the user opens VICKY and taps Start while this service is already
        // alive, report its real state instead of leaving the button disabled.
        if (sherpaRunning || recognizerReady) sendStatus(true, "VICKY बैकग्राउंड वॉइस मोड पहले से चालू है।")
        return START_STICKY
    }

    private fun pauseForForegroundMicInternal() {
        if (isStopping || foregroundMicRequested) return
        foregroundMicRequested = true
        handler.removeCallbacks(listenRunnable)
        AvyAudioDeviceManager.endSpeechCapture(this)
        sherpaEngine?.stop()
        sherpaRunning = false
        handler.removeCallbacks(startupTimeout)
        try { recognizer?.cancel() } catch (e: Exception) { Log.w(TAG, "Could not cancel background recognizer for foreground mic", e) }
        recognizerReady = false
        Log.i(TAG, "Background microphone yielded to foreground Search Voice")
    }

    private fun resumeBackgroundMicInternal() {
        if (isStopping || !foregroundMicRequested) return
        foregroundMicRequested = false
        Log.i(TAG, "Background microphone resumed after foreground Search Voice")
        if (!externalMicInUse && !phoneCallActive && !isSpeaking && !isProcessingCommand) scheduleListening(650)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "VICKY Voice Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun scheduleListening(delay: Long = 500) {
        if (!isStopping && !foregroundMicRequested) {
            handler.removeCallbacks(listenRunnable)
            handler.postDelayed(listenRunnable, delay)
        }
    }

    private val listenRunnable = Runnable {
        if (!isStopping && !foregroundMicRequested && !isSpeaking && !isProcessingCommand && !externalMicInUse && !phoneCallActive) startSherpaListening()
        else if (!isStopping && !foregroundMicRequested) scheduleListening(700)
    }

    private fun startSherpaListening() {
        if (isStopping || foregroundMicRequested || isSpeaking || isProcessingCommand || externalMicInUse || phoneCallActive) return
        if (sherpaRunning) return
        try {
            recognizerReady = false
            awaitingCommandFromKws = false
            AvyAudioDeviceManager.beginSpeechCapture(this)
            sherpaEngine?.start()
            sherpaRunning = sherpaEngine?.isRunning() == true
            if (sherpaRunning) sendStatus(true, "Hey Vicky ऑफलाइन वेक-वर्ड चालू है।")
            else sendStatus(false, "Sherpa माइक्रोफोन शुरू नहीं हो पाया। लॉग देखें।")
        } catch (e: Exception) {
            sherpaRunning = false
            Log.e(TAG, "Could not start Sherpa KWS", e)
            sendStatus(false, "Hey Vicky इंजन शुरू नहीं हुआ: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Called by the KWS engine after releasing AudioRecord; ASR now owns the mic for the command. */
    fun onSherpaWakeWordDetected() {
        sherpaRunning = false
        sherpaEngine?.stop()
        AvyAudioDeviceManager.endSpeechCapture(this)
        awaitingCommandFromKws = true
        awaitingCommandUntilMs = android.os.SystemClock.elapsedRealtime() + 10_000L
        Log.i(TAG, "Sherpa released microphone; starting command recognition")
    }

    private fun beginCommandListening() {
        if (isStopping || foregroundMicRequested || externalMicInUse || phoneCallActive) {
            awaitingCommandFromKws = false
            scheduleListening(900)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            sendStatus(false, "वेक-वर्ड पहचान लिया, लेकिन फोन का Speech Recognizer उपलब्ध नहीं है।")
            awaitingCommandFromKws = false
            scheduleListening(1500)
            return
        }
        try {
            if (recognizer == null) recognizer = createAvyRecognizer()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLocale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, selectedLocale)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "जी, बोलिए")
            }
            AvyAudioDeviceManager.beginSpeechCapture(this)
            recognizer?.startListening(intent)
            handler.postDelayed({
                if (awaitingCommandFromKws && !recognizerReady && !isStopping) {
                    try { recognizer?.cancel() } catch (_: Exception) {}
                    awaitingCommandFromKws = false
                    AvyAudioDeviceManager.endSpeechCapture(this)
                    scheduleListening(500)
                }
            }, 9000)
        } catch (e: Exception) {
            Log.e(TAG, "Command recognizer start failed", e)
            awaitingCommandFromKws = false
            AvyAudioDeviceManager.endSpeechCapture(this)
            scheduleListening(900)
        }
    }

    private fun recreateRecognizer() {
        if (isStopping) return
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        recognizerReady = false
        try {
            recognizer = createAvyRecognizer()
            handler.removeCallbacks(startupTimeout)
            handler.postDelayed(startupTimeout, 12000)
            scheduleListening(900)
        } catch (e: Exception) {
            Log.e(TAG, "Could not recreate SpeechRecognizer", e)
            sendStatus(false, "वॉइस रिकग्निशन दोबारा शुरू नहीं हो पाया: ${e.message ?: e.javaClass.simpleName}")
            scheduleListening(3000)
        }
    }

    private fun createAvyRecognizer(): SpeechRecognizer {
        val candidate = try {
            if (Build.VERSION.SDK_INT >= 31 && !forceSystemRecognizer &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                usingOnDeviceRecognizer = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                usingOnDeviceRecognizer = false
                SpeechRecognizer.createSpeechRecognizer(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "On-device recognizer unavailable; falling back to system recognizer", e)
            usingOnDeviceRecognizer = false
            SpeechRecognizer.createSpeechRecognizer(this)
        }
        return candidate.also { it.setRecognitionListener(recognitionListener) }
    }

    private var forceSystemRecognizer = false

    private fun fallbackToSystemRecognizer(reason: String) {
        if (!usingOnDeviceRecognizer || forceSystemRecognizer || isStopping) return
        Log.w(TAG, "Falling back to system recognizer: $reason")
        forceSystemRecognizer = true
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        recreateRecognizer()
        sendStatus(true, "इस फोन में हिंदी Offline मॉडल उपलब्ध नहीं मिला। सिस्टम Speech Recognizer पर स्विच किया जा रहा है।")
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            recognizerReady = true
            handler.removeCallbacks(startupTimeout)
            recognizerErrorCount = 0
            sendStatus(true, "Hey Vicky पहचान के बाद कमांड सुन रहा हूँ।")
        }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            Log.w(TAG, "SpeechRecognizer error=$error")
            recognizerReady = false
            if (awaitingCommandFromKws) {
                awaitingCommandFromKws = false
                AvyAudioDeviceManager.endSpeechCapture(this@AvyListeningService)
                scheduleListening(700)
                return
            }
            if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                fallbackToSystemRecognizer("Hindi language model unavailable")
                return
            }
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                sendStatus(false, "Android ने Speech Recognizer को माइक्रोफोन अनुमति नहीं दी। VICKY की ऐप अनुमति जाँचें।")
                stopListeningService()
                return
            }
            recognizerErrorCount++
            // SpeechRecognizer providers can enter a broken binder state after repeated errors.
            // Recreate it instead of repeatedly calling startListening on a failed instance.
            if (recognizerErrorCount >= 3) {
                sendStatus(true, "वॉइस सेवा फिर से कनेक्ट हो रही है (त्रुटि $error)। कृपया VICKY को खुला/सक्रिय रखें।")
            }
            if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || recognizerErrorCount >= 3) {
                recreateRecognizer()
            } else {
                scheduleListening(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 900 else 1800)
            }
        }
        override fun onResults(results: Bundle?) {
            recognizerReady = false
            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank() && awaitingCommandFromKws) {
                awaitingCommandFromKws = false
                awaitingCommandUntilMs = 0L
                AvyAudioDeviceManager.endSpeechCapture(this@AvyListeningService)
                isProcessingCommand = true
                handleCommand(spoken)
            } else {
                AvyAudioDeviceManager.endSpeechCapture(this@AvyListeningService)
                scheduleListening(500)
            }
        }
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleCommand(raw: String) {
        val normalized = raw.lowercase(Locale("hi", "IN"))
        try {
            when {
                normalized.contains("अलार्म") || normalized.contains("जगा") || normalized.contains("alarm") -> {
                    say(AvyTimeCommands.setAlarm(this, raw)); return
                }
                normalized.contains("टाइमर") || normalized.contains("मिनट का") || normalized.contains("सेकंड का") || normalized.contains("घंटे का") || normalized.contains("timer") -> {
                    say(AvyTimeCommands.setTimer(this, raw)); return
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Alarm/timer command failed", e)
            say("अलार्म या टाइमर सेट नहीं हो पाया। फोन की Clock ऐप जाँचें।")
            return
        }
        if (AvyPhoneActions.isUpiSafeModeCommand(raw)) {
            AvyPhoneActions.openUpiSafeModeSettings(this)
            say("UPI सुरक्षित मोड के लिए Android Settings में VICKY Accessibility को बंद करें।")
            return
        }
        if (AvyPhoneActions.isAccessibilityCommand(raw) && !AvyPhoneActions.accessibilityEnabled(this)) {
            say("फोन कंट्रोल के लिए VICKY ऐप खोलें और Accessibility अनुमति चालू करें।")
            return
        }
        if (AvyPhoneActions.handle(this, raw)) {
            say("जी, कमांड पूरी कर रहा हूँ।")
            return
        }
        val c = raw.lowercase(Locale("hi", "IN")).trim()
        when {
            c.contains("कॉल उठाओ") || c.contains("कॉल रिसीव") || c.contains("फोन उठाओ") ||
                c.contains("answer call") || c.contains("pick up call") -> {
                val done = AvyIncomingCallService.answerCurrentCall()
                say(if (done) "कॉल उठा रहा हूँ।" else "अभी कोई आने वाली कॉल उपलब्ध नहीं है या VICKY Default Phone App नहीं है।")
            }
            c.contains("कॉल काटो") || c.contains("कॉल अस्वीकार") || c.contains("reject call") -> {
                val done = AvyIncomingCallService.rejectCurrentCall()
                say(if (done) "कॉल अस्वीकार कर दी।" else "अभी कोई आने वाली कॉल उपलब्ध नहीं है।")
            }
            c.contains("समय") || c.contains("टाइम") -> {
                val time = java.text.SimpleDateFormat("h:mm a", Locale("hi", "IN")).format(java.util.Date())
                say("अभी समय है $time")
            }
            c.contains("यूट्यूब") || c.contains("youtube") -> openUrl("https://www.youtube.com", "यूट्यूब खोल रहा हूँ")
            c.contains("फेसबुक") || c.contains("facebook") -> launch("com.facebook.katana", "फेसबुक")
            c.contains("गूगल") || c.contains("सर्च") || c.contains("खोजो") -> {
                val q = raw.replace(Regex("(?i)गूगल पर|गूगल में|सर्च करो|खोजो|खोज कर|सर्च"), "").trim()
                openUrl("https://www.google.com/search?q=" + Uri.encode(q.ifBlank { raw }), "खोज रहा हूँ")
            }
            c.contains("व्हाट्सएप") || c.contains("whatsapp") -> launch("com.whatsapp", "व्हाट्सऐप")
            c.contains("क्रोम") || c.contains("ब्राउज़र") -> launch("com.android.chrome", "ब्राउज़र")
            c.contains("मैप") || c.contains("रास्ता") -> openUrl("https://maps.google.com", "मैप खोल रहा हूँ")
            c.contains("सेल्फी") || c.contains("फ्रंट कैमरा") -> openCamera(front = true)
            c.contains("बैक कैमरा") || c.contains("पिक्चर लो") || c.contains("फोटो लो") || c.contains("कैमरा") || c.contains("फोटो") -> openCamera(front = false)
            c.contains("म्यूजिक") || c.contains("गाना") -> openUrl("https://music.youtube.com", "म्यूजिक खोल रहा हूँ")
            c.contains("सेटिंग") -> {
                try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); say("सेटिंग खोल रहा हूँ") }
                catch (_: Exception) { say("सेटिंग नहीं खुल पाई") }
            }
            c.contains("कॉल") || c.contains("फोन लगाओ") || c.contains("call") -> {
                val number = Regex("[+]?[0-9०-९][0-9०-९\\s-]{7,}").find(raw)?.value
                    ?.replace(Regex("[\\s-]"), "")
                    ?.map { ch -> if (ch in '०'..'९') ('0'.code + (ch.code - '०'.code)).toChar() else ch }
                    ?.joinToString("")
                val contactQuery = raw.lowercase(Locale("hi", "IN"))
                    .replace(Regex("(?i)hey\\s*vicky"), " ")
                    .replace(Regex("विकी|विक्की|वीकी|एवी|अवी|अभी"), " ")
                    .replace(Regex("को\\s*(कॉल|फोन)\\s*(लगाओ|करो)?"), " ")
                    .replace(Regex("(कॉल|फोन)\\s*(लगाओ|करो|मिलाओ|करना)"), " ")
                    .replace(Regex("\\b(call|phone|dial)\\b"), " ")
                    .replace(Regex("[,।!?]"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val resolvedNumber = number ?: findContactNumber(contactQuery)
                if (!resolvedNumber.isNullOrBlank()) {
                    try {
                        val telUri = Uri.fromParts("tel", resolvedNumber, null)
                        if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                            // Explicit user voice command + granted CALL_PHONE permission:
                            // place the call directly through Android Telecom.
                            val telecomManager = getSystemService(TelecomManager::class.java)
                            telecomManager.placeCall(telUri, Bundle())
                            say("कॉल लगा रहा हूँ।")
                        } else {
                            // Never silently bypass Android's runtime permission.
                            startActivity(Intent(Intent.ACTION_DIAL, telUri)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            say("सीधी कॉल की अनुमति अभी नहीं मिली है। डायलर खुल गया है। VICKY सेटिंग में कॉल अनुमति दें, फिर दोबारा बोलें।")
                        }
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Direct call permission denied", e)
                        try {
                            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", resolvedNumber, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            say("Android ने सीधी कॉल रोकी है। डायलर खोल दिया है।")
                        } catch (dialError: Exception) {
                            Log.e(TAG, "Dialer fallback failed", dialError)
                            say("फोन का डायलर नहीं खुल पाया।")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Call launch failed", e)
                        say("कॉल शुरू नहीं हो पाई। फोन की अनुमति और नेटवर्क जाँचें।")
                    }
                } else {
                    say("यह संपर्क नहीं मिला। संपर्क अनुमति जाँचें या नंबर बोलें।")
                }
            }
            else -> {
                say("Gemini से पूछ रहा हूँ")
                GeminiBrain.ask(this, raw) { answer -> handler.post {
                    isProcessingCommand = false
                    if (!isStopping) say(answer) else Unit
                    if (!isStopping && answer.isBlank()) scheduleListening(500)
                } }
            }
        }
    }

    /**
     * Resolve a spoken contact name using the user's contacts, only when READ_CONTACTS
     * has already been granted. TelecomManager.placeCall is used only with CALL_PHONE permission;
     * otherwise Android's dialer is opened as a safe fallback.
     */
    private fun findContactNumber(name: String): String? {
        if (name.isBlank()) return null
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "READ_CONTACTS permission not granted")
            return null
        }
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI
            .buildUpon().appendPath(name).build()
        return try {
            contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                ),
                null, null, null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val firstNumber = cursor.getString(0)
                // If the name matches multiple contacts, do not guess silently.
                if (cursor.moveToNext()) {
                    Log.w(TAG, "Ambiguous contact name: $name")
                    null
                } else firstNumber
            }
        } catch (e: Exception) {
            Log.e(TAG, "Contact lookup failed", e)
            null
        }
    }

    /**
     * Opens the system camera UI. The user still confirms capture in the camera app;
     * Android/OEMs may ignore the front-camera hint. VICKY never takes a covert photo.
     */
    private fun openCamera(front: Boolean) {
        try {
            val intent = Intent("android.media.action.IMAGE_CAPTURE").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("android.intent.extras.CAMERA_FACING", if (front) 1 else 0)
                putExtra("android.intent.extras.LENS_FACING_FRONT", front)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", front)
            }
            say(if (front) "सेल्फी कैमरा खोल रहा हूँ" else "बैक कैमरा खोल रहा हूँ")
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Camera launch failed", e)
            say("कैमरा नहीं खुल पाया। कैमरा अनुमति और ऐप जाँचें।")
        }
    }

    private fun openUrl(url: String, message: String) {
        say(message)
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { say("लिंक नहीं खुल पाया") }
    }

    private fun launch(pkg: String, label: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) say("$label ऐप नहीं मिला")
        else { say("$label खोल रहा हूँ"); startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun say(text: String) {
        if (text.isBlank() || isStopping) {
            isProcessingCommand = false
            scheduleListening(500)
            return
        }
        isSpeaking = true
        val engine = tts
        if (engine == null) {
            pendingSpeech = text
            return
        }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "VICKY_BG_${System.nanoTime()}")
        if (result == TextToSpeech.ERROR) {
            isSpeaking = false
            isProcessingCommand = false
            scheduleListening(900)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { isSpeaking = true }
                override fun onDone(utteranceId: String?) {
                    handler.post {
                        isSpeaking = false
                        isProcessingCommand = false
                        scheduleListening(650)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handler.post {
                        isSpeaking = false
                        isProcessingCommand = false
                        scheduleListening(900)
                    }
                }
            })
            tts?.setLanguage(Locale.forLanguageTag(selectedLocale))
            // Lower pitch/rate gives a deeper delivery. Actual male timbre depends
            // on the Hindi voice installed by the phone's TTS engine.
            tts?.setPitch(0.78f)
            tts?.setSpeechRate(0.92f)
            val hindiVoices = tts?.voices.orEmpty().filter { it.locale.language == "hi" }
            val maleCandidate: Voice? = hindiVoices.firstOrNull {
                it.name.contains("male", ignoreCase = true) || it.name.contains("masculine", ignoreCase = true)
            }
            if (maleCandidate != null) tts?.voice = maleCandidate
            pendingSpeech?.let { message ->
                pendingSpeech = null
                handler.post { say(message) }
            }
        } else {
            isSpeaking = false
            isProcessingCommand = false
            scheduleListening(1200)
        }
    }

    private fun captureIsActive(): Boolean = !isStopping && !foregroundMicRequested && (recognizerReady || sherpaRunning) && !externalMicInUse && !phoneCallActive

    private fun publishAudioEnvironment(reason: String) {
        val snapshot = AvyAudioDeviceManager.inspect(this)
        val outputs = try { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() } catch (_: Exception) { emptyList() }
        val inputs = try { audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() } catch (_: Exception) { emptyList() }
        val isBluetooth: (AudioDeviceInfo) -> Boolean = {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= 31 && (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        val bluetoothOutput = outputs.any(isBluetooth)
        val bluetoothInput = inputs.any(isBluetooth)
        val wiredOutput = outputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        val wiredInput = inputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        val speaker = outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        Log.i(TAG, "$reason: mode=${audioManager.mode}, bluetoothOut=$bluetoothOutput, bluetoothMic=$bluetoothInput, wiredOut=$wiredOutput, wiredMic=$wiredInput, speakerAvailable=$speaker, selectedRoute=${snapshot.preferredRoute}, inputs=${snapshot.inputDevices}")
    }

    private fun sendStatus(ok: Boolean, message: String) {
        getSharedPreferences("avy_settings", MODE_PRIVATE).edit()
            .putBoolean("background_listening_active", ok).apply()
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_OK, ok).putExtra(EXTRA_MESSAGE, message))
    }

    private fun stopListeningService() {
        isStopping = true
        AvyAudioDeviceManager.endSpeechCapture(this)
        sherpaRunning = false
        sherpaEngine?.release()
        awaitingCommandFromKws = false
        awaitingCommandUntilMs = 0L
        getSharedPreferences("avy_settings", MODE_PRIVATE).edit()
            .putBoolean("background_listening_active", false)
            .putBoolean("background_listening_opt_in", false).apply()
        sendStatus(false, "बैकग्राउंड सुनना बंद कर दिया गया है।")
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.cancel() } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isStopping = true
        AvyAudioDeviceManager.endSpeechCapture(this)
        sherpaRunning = false
        sherpaEngine?.release()
        sherpaEngine = null
        if (activeInstance === this) activeInstance = null
        if (Build.VERSION.SDK_INT >= 29 && recordingCallback != null) {
            try { audioManager.unregisterAudioRecordingCallback(recordingCallback) } catch (_: Exception) {}
        }
        try { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) } catch (_: Exception) {}
        try { unregisterReceiver(callStateReceiver) } catch (_: Exception) {}
        getSharedPreferences("avy_settings", MODE_PRIVATE).edit()
            .putBoolean("background_listening_active", false).apply()
        sendStatus(false, "बैकग्राउंड वॉइस सेवा बंद हो गई है।")
        handler.removeCallbacksAndMessages(null)
        externalMicInUse = false
        phoneCallActive = false
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile private var activeInstance: AvyListeningService? = null

        /** Runtime truth, not a persisted preference that may become stale after process death. */
        fun isRunning(): Boolean = activeInstance != null

        /** Temporarily hands the microphone to a foreground Activity in this process. */
        fun pauseForForegroundMic() {
            activeInstance?.let { service ->
                if (Looper.myLooper() == Looper.getMainLooper()) service.pauseForForegroundMicInternal()
                else service.handler.post { service.pauseForForegroundMicInternal() }
            }
        }

        /** Returns microphone ownership to the background listener after foreground capture. */
        fun resumeBackgroundMic() {
            activeInstance?.let { service ->
                if (Looper.myLooper() == Looper.getMainLooper()) service.resumeBackgroundMicInternal()
                else service.handler.post { service.resumeBackgroundMicInternal() }
            }
        }

        const val ACTION_STOP = "com.avy.assistant.STOP_LISTENING"
        const val ACTION_STATUS = "com.avy.assistant.LISTENING_STATUS"
        const val ACTION_PAUSE_FOR_FOREGROUND_MIC = "com.avy.assistant.PAUSE_FOR_FOREGROUND_MIC"
        const val ACTION_RESUME_BACKGROUND_MIC = "com.avy.assistant.RESUME_BACKGROUND_MIC"
        const val EXTRA_OK = "ok"
        const val EXTRA_MESSAGE = "message"
        private const val TAG = "VICKYListeningService"
        private const val CHANNEL_ID = "vicky_voice_channel"
        private const val NOTIFICATION_ID = 4107
    }
}
