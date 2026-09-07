package com.example.quickcontact

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AutoRedialState(
    val isActive: Boolean = false,
    val phoneNumber: String = "",
    val currentAttempt: Int = 0,
    val maxAttempts: Int = 5,
    val isCountingDown: Boolean = false,
    val remainingSeconds: Int = 0,
    val statusMessage: String = ""
)

class AutoRedialManager(private val context: Context) {

    private val _state = MutableStateFlow(AutoRedialState())
    val state: StateFlow<AutoRedialState> = _state.asStateFlow()

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var countdownJob: Job? = null
    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var callOffhookTime: Long = 0L
    private var isConnectedNotified = false

    private var telephonyCallback: Any? = null
    private var phoneStateListener: PhoneStateListener? = null

    init {
        registerCallStateListener()
    }

    private fun registerCallStateListener() {
        if (telephonyManager == null) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleCallStateChange(state)
                    }
                }
                telephonyCallback = callback
                telephonyManager.registerTelephonyCallback(context.mainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleCallStateChange(state)
                    }
                }
                phoneStateListener = listener
                @Suppress("DEPRECATION")
                telephonyManager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            }
        } catch (_: SecurityException) {
            // Permission might be requested at runtime
        }
    }

    fun startDialSession(fullNumber: String) {
        cancelRedial()
        _state.value = AutoRedialState(
            isActive = true,
            phoneNumber = fullNumber,
            currentAttempt = 1,
            maxAttempts = 5,
            isCountingDown = false,
            remainingSeconds = 0,
            statusMessage = "Dialing attempt 1 of 5..."
        )
        isConnectedNotified = false
        callOffhookTime = 0L
        performDial(fullNumber)
    }

    private fun performDial(number: String) {
        try {
            val intent = Intent(Intent.ACTION_CALL).apply {
                data = Uri.parse("tel:${Uri.encode(number)}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                statusMessage = "Unable to make direct call: ${e.message}"
            )
        }
    }

    private fun handleCallStateChange(newState: Int) {
        val currentState = _state.value
        if (!currentState.isActive) {
            lastState = newState
            return
        }

        when (newState) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                // Call dialed or answered
                callOffhookTime = System.currentTimeMillis()
                // Cancel any pending countdown
                countdownJob?.cancel()

                _state.value = currentState.copy(
                    isCountingDown = false,
                    remainingSeconds = 0,
                    statusMessage = "Call in progress (Attempt ${currentState.currentAttempt}/${currentState.maxAttempts})..."
                )

                // Trigger connected alert once off-hook is established
                if (!isConnectedNotified) {
                    isConnectedNotified = true
                    AlertHelper.notifyCallConnected(context)
                }
            }

            TelephonyManager.CALL_STATE_IDLE -> {
                // Call has ended, was busy, or rejected
                if (lastState == TelephonyManager.CALL_STATE_OFFHOOK) {
                    val callDuration = System.currentTimeMillis() - callOffhookTime

                    // If user was in an actual long call (> 25 seconds of talk), consider session successfully completed
                    if (callDuration > 25_000L) {
                        _state.value = AutoRedialState(
                            isActive = false,
                            statusMessage = "Call completed successfully."
                        )
                    } else {
                        // Busy line, unanswered, or quick disconnect: trigger Auto Redial if attempts remain
                        if (currentState.currentAttempt < currentState.maxAttempts) {
                            startCountdown(currentState.phoneNumber, currentState.currentAttempt + 1)
                        } else {
                            _state.value = AutoRedialState(
                                isActive = false,
                                statusMessage = "Auto Redial completed (5 attempts reached)."
                            )
                        }
                    }
                }
            }

            TelephonyManager.CALL_STATE_RINGING -> {
                // Incoming call during session (not typical for outgoing)
            }
        }

        lastState = newState
    }

    private fun startCountdown(number: String, nextAttempt: Int) {
        countdownJob?.cancel()
        isConnectedNotified = false
        callOffhookTime = 0L

        countdownJob = scope.launch {
            for (sec in 30 downTo 1) {
                _state.value = _state.value.copy(
                    isCountingDown = true,
                    currentAttempt = nextAttempt,
                    remainingSeconds = sec,
                    statusMessage = "Busy line. Redialing attempt $nextAttempt in ${sec}s..."
                )
                delay(1000L)
            }

            // Time's up -> dial next attempt
            _state.value = _state.value.copy(
                isCountingDown = false,
                remainingSeconds = 0,
                statusMessage = "Dialing attempt $nextAttempt of ${_state.value.maxAttempts}..."
            )
            performDial(number)
        }
    }

    fun cancelRedial() {
        countdownJob?.cancel()
        countdownJob = null
        _state.value = AutoRedialState(isActive = false, statusMessage = "")
    }

    fun cleanup() {
        countdownJob?.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (telephonyCallback as? TelephonyCallback)?.let {
                telephonyManager?.unregisterTelephonyCallback(it)
            }
        } else {
            phoneStateListener?.let {
                @Suppress("DEPRECATION")
                telephonyManager?.listen(it, PhoneStateListener.LISTEN_NONE)
            }
        }
    }
}
