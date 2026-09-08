package com.example.quickcontact

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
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
    val statusMessage: String = "",
    val showConfirmationDialog: Boolean = false,
    val pendingFailureReason: String = ""
)

data class CallOutcome(
    val duration: Long,
    val subscriptionId: Int?,
    val subscriptionComponentName: String?,
    val disconnectCause: Int? = null
)

class AutoRedialManager(private val context: Context) {

    companion object {
        var instance: AutoRedialManager? = null
        private const val TAG = "AutoRedialManager"
    }

    private val _state = MutableStateFlow(AutoRedialState())
    val state: StateFlow<AutoRedialState> = _state.asStateFlow()

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var countdownJob: Job? = null
    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var dialStartTime: Long = 0L
    private var isSessionActive = false
    private var hasGoneOffhook = false

    private var lastUsedSubscriptionId: Int? = null
    private var lastUsedPhoneAccountHandle: PhoneAccountHandle? = null

    private var telephonyCallback: Any? = null
    private var phoneStateListener: PhoneStateListener? = null

    init {
        instance = this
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
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register call state listener: ${e.message}")
        }
    }

    fun startDialSession(fullNumber: String) {
        cancelRedial()
        isSessionActive = true
        hasGoneOffhook = false
        dialStartTime = System.currentTimeMillis()
        lastUsedSubscriptionId = null
        lastUsedPhoneAccountHandle = null

        _state.value = AutoRedialState(
            isActive = false,
            phoneNumber = fullNumber,
            currentAttempt = 1,
            maxAttempts = 5,
            isCountingDown = false,
            remainingSeconds = 0,
            statusMessage = "",
            showConfirmationDialog = false,
            pendingFailureReason = ""
        )

        performDial(fullNumber)
    }

    private fun performDial(number: String) {
        try {
            dialStartTime = System.currentTimeMillis()
            hasGoneOffhook = false
            val intent = Intent(Intent.ACTION_CALL).apply {
                data = Uri.parse("tel:${Uri.encode(number)}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK

                // Auto-select the same SIM for redialing attempts
                lastUsedPhoneAccountHandle?.let { handle ->
                    putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
                lastUsedSubscriptionId?.let { subId ->
                    putExtra("android.telephony.extra.SUBSCRIPTION_INDEX", subId)
                    putExtra("subscription_id", subId)
                    putExtra("subscription", subId)
                    putExtra("com.android.phone.extra.slot", subId - 1)
                    putExtra("simSlot", subId - 1)
                    putExtra("sim_slot", subId - 1)
                }
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error performing dial: ${e.message}")
            _state.value = _state.value.copy(
                statusMessage = "Unable to dial: ${e.message}"
            )
        }
    }

    private fun handleCallStateChange(newState: Int) {
        if (!isSessionActive) {
            lastState = newState
            return
        }

        when (newState) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                hasGoneOffhook = true
                countdownJob?.cancel()
                AutoRedialService.stopService(context)

                val attempt = _state.value.currentAttempt
                if (attempt > 1) {
                    _state.value = _state.value.copy(
                        isActive = true,
                        isCountingDown = false,
                        remainingSeconds = 0,
                        statusMessage = "Attempt $attempt in progress..."
                    )
                    // Notify user with beep & vibration that redial attempt is connected/active
                    AlertHelper.notifyCallConnected(context)
                }
            }

            TelephonyManager.CALL_STATE_IDLE -> {
                if (lastState == TelephonyManager.CALL_STATE_OFFHOOK || hasGoneOffhook) {
                    hasGoneOffhook = false
                    val sinceTime = dialStartTime
                    val totalCallDurationMs = System.currentTimeMillis() - sinceTime

                    // Inspect the actual call result and used SIM from CallLog
                    scope.launch {
                        delay(1200L) // Allow system Telecom to commit CallLog entry
                        val outcome = getLatestOutgoingCallInfo(sinceTime)
                        val duration = outcome?.duration
                        val disconnectCause = outcome?.disconnectCause
                        Log.d(TAG, "Call ended. Duration: $duration s, DisconnectCause: $disconnectCause, ElapsedMs: $totalCallDurationMs, SIM: ${outcome?.subscriptionId}")

                        // Remember the SIM used in attempt 1 for subsequent redials
                        if (outcome?.subscriptionId != null) {
                            lastUsedSubscriptionId = outcome.subscriptionId
                            lastUsedPhoneAccountHandle = resolvePhoneAccountHandle(
                                outcome.subscriptionId.toString(),
                                outcome.subscriptionComponentName
                            )
                        }

                        if (duration != null && duration > 0L) {
                            // Call was answered and connected
                            isSessionActive = false
                            AutoRedialService.stopService(context)
                            AlertHelper.notifyCallConnected(context)
                            _state.value = AutoRedialState(
                                isActive = false,
                                statusMessage = "Call connected successfully ($duration s)."
                            )
                        } else {
                            // Check if call was manually ended by user before connection:
                            // In Android Telecom: DisconnectCause.CANCELED = 1, DisconnectCause.LOCAL = 2
                            val isUserCancelled = (disconnectCause == 1 || disconnectCause == 2)

                            if (isUserCancelled) {
                                // User cancelled the call intentionally -> DO NOT trigger Auto Redial
                                Log.d(TAG, "Call was terminated by user. Suppressing auto-redial.")
                                isSessionActive = false
                                AutoRedialService.stopService(context)
                                _state.value = AutoRedialState(
                                    isActive = false,
                                    statusMessage = "Call cancelled by user."
                                )
                            } else {
                                // Call failed due to unreachable, busy, closed phone, or network drop
                                val current = _state.value.currentAttempt.coerceAtLeast(1)
                                if (current == 1) {
                                    // First attempt failed -> Ask user permission via popup dialog before starting Auto Redial
                                    isSessionActive = false
                                    AutoRedialService.stopService(context)
                                    _state.value = _state.value.copy(
                                        isActive = false,
                                        isCountingDown = false,
                                        showConfirmationDialog = true,
                                        pendingFailureReason = "Line is busy, closed, or out of service",
                                        statusMessage = "Call failed (unreachable/busy). Awaiting redial confirmation..."
                                    )
                                } else if (current < _state.value.maxAttempts) {
                                    // Subsequent redial attempts already confirmed -> continue countdown
                                    startCountdown(_state.value.phoneNumber, current + 1)
                                } else {
                                    isSessionActive = false
                                    AutoRedialService.stopService(context)
                                    _state.value = AutoRedialState(
                                        isActive = false,
                                        statusMessage = "Auto Redial stopped: 5 attempts failed."
                                    )
                                }
                            }
                        }
                    }
                }
            }

            TelephonyManager.CALL_STATE_RINGING -> {
                // Incoming call
            }
        }

        lastState = newState
    }

    fun confirmAndStartRedial() {
        val number = _state.value.phoneNumber
        _state.value = _state.value.copy(
            showConfirmationDialog = false,
            isActive = true
        )
        isSessionActive = true
        startCountdown(number, 2)
    }

    fun dismissConfirmationDialog() {
        cancelRedial()
    }

    private suspend fun getLatestOutgoingCallInfo(sinceTime: Long): CallOutcome? = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "READ_CALL_LOG permission not granted")
            return@withContext null
        }

        for (retry in 0..2) {
            if (retry > 0) delay(800L)
            try {
                val cursor = context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(
                        CallLog.Calls.NUMBER,
                        CallLog.Calls.DURATION,
                        CallLog.Calls.TYPE,
                        CallLog.Calls.DATE,
                        "subscription_id",
                        "subscription_component_name",
                        "disconnect_cause"
                    ),
                    "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?",
                    arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), (sinceTime - 10_000L).toString()),
                    "${CallLog.Calls.DATE} DESC"
                )
                cursor?.use {
                    if (it.moveToFirst()) {
                        val durationCol = it.getColumnIndex(CallLog.Calls.DURATION)
                        val subIdCol = it.getColumnIndex("subscription_id")
                        val compNameCol = it.getColumnIndex("subscription_component_name")
                        val discCauseCol = it.getColumnIndex("disconnect_cause")

                        val duration = if (durationCol != -1) it.getLong(durationCol) else 0L
                        val subId = if (subIdCol != -1 && !it.isNull(subIdCol)) it.getInt(subIdCol) else null
                        val compName = if (compNameCol != -1 && !it.isNull(compNameCol)) it.getString(compNameCol) else null
                        val disconnectCause = if (discCauseCol != -1 && !it.isNull(discCauseCol)) it.getInt(discCauseCol) else null

                        return@withContext CallOutcome(duration, subId, compName, disconnectCause)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying CallLog: ${e.message}")
            }
        }
        return@withContext null
    }

    private fun resolvePhoneAccountHandle(subscriptionIdStr: String?, componentNameStr: String?): PhoneAccountHandle? {
        if (telecomManager == null) return null
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val accounts = telecomManager.callCapablePhoneAccounts
                // Find matching ID in callCapablePhoneAccounts
                subscriptionIdStr?.let { id ->
                    accounts.find { it.id == id }?.let { return it }
                }
            }
            // Fallback: construct directly from componentName and subscriptionId
            if (componentNameStr != null && subscriptionIdStr != null) {
                val component = ComponentName.unflattenFromString(componentNameStr)
                if (component != null) {
                    return PhoneAccountHandle(component, subscriptionIdStr)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving PhoneAccountHandle: ${e.message}")
        }
        return null
    }

    private fun startCountdown(number: String, nextAttempt: Int) {
        countdownJob?.cancel()
        hasGoneOffhook = false

        _state.value = _state.value.copy(
            isActive = true,
            isCountingDown = true,
            currentAttempt = nextAttempt,
            remainingSeconds = 10,
            statusMessage = "Line busy / unreachable. Redialing attempt $nextAttempt in 10s..."
        )

        AutoRedialService.startService(context, number, nextAttempt, 10)

        countdownJob = scope.launch {
            for (sec in 10 downTo 1) {
                _state.value = _state.value.copy(
                    isActive = true,
                    isCountingDown = true,
                    currentAttempt = nextAttempt,
                    remainingSeconds = sec,
                    statusMessage = "Line busy / unreachable. Redialing attempt $nextAttempt in ${sec}s..."
                )
                AutoRedialService.updateCountdown(context, nextAttempt, sec)
                delay(1000L)
            }

            // Countdown finished -> dial next attempt
            _state.value = _state.value.copy(
                isActive = true,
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
        isSessionActive = false
        hasGoneOffhook = false
        lastUsedSubscriptionId = null
        lastUsedPhoneAccountHandle = null
        AutoRedialService.stopService(context)
        _state.value = AutoRedialState(isActive = false, statusMessage = "")
    }

    fun cleanup() {
        cancelRedial()
        if (instance == this) {
            instance = null
        }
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
