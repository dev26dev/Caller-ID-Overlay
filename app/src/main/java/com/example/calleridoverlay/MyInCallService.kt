package com.example.calleridoverlay

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log

class MyInCallService : InCallService() {

    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val shownCallIds = mutableSetOf<Int>()

    override fun onCreate() {
        super.onCreate()
        activeService = this
    }

    override fun onDestroy() {
        if (activeService === this) {
            activeService = null
        }
        currentCall = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        if (isOutgoingCall(call)) {
            currentCall = call
        }

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                if (isOutgoingCall(call)) {
                    currentCall = call
                    maybeShowOverlay(call)
                    broadcastOverlayState(call)
                }
                if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
                    dismissOverlay()
                }
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                if (isOutgoingCall(call)) {
                    currentCall = call
                    maybeShowOverlay(call)
                    broadcastOverlayState(call)
                }
            }
        }

        callbacks[call] = callback
        call.registerCallback(callback)

        if (isOutgoingCall(call)) {
            maybeShowOverlay(call)
            broadcastOverlayState(call)
        }
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let(call::unregisterCallback)
        shownCallIds.remove(call.identityHash())
        if (currentCall == call) {
            currentCall = null
        }
        dismissOverlay()
        super.onCallRemoved(call)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        currentCall?.let { call ->
            if (isOutgoingCall(call)) {
                broadcastOverlayState(call)
            }
        }
    }

    private fun maybeShowOverlay(call: Call) {
        if (!isOutgoingCall(call)) {
            return
        }

        val callId = call.identityHash()
        if (!shownCallIds.add(callId)) {
            return
        }

        val fakeName = Prefs.getFakeName(this).ifBlank {
            getString(R.string.fake_name_fallback)
        }
        val fakeNumber = Prefs.getFakeNumber(this).ifBlank {
            call.details?.handle?.schemeSpecificPart.orEmpty().ifBlank {
                getString(R.string.unknown_number)
            }
        }

        runCatching {
            startActivity(
                FakeCallActivity.createLaunchIntent(
                    context = this,
                    fakeName = fakeName,
                    fakeNumber = fakeNumber,
                    callState = call.state
                )
            )
        }.onFailure { throwable ->
            shownCallIds.remove(callId)
            Log.w(TAG, "Unable to launch fake caller UI.", throwable)
        }
    }

    private fun broadcastOverlayState(call: Call) {
        val fakeName = Prefs.getFakeName(this).ifBlank {
            getString(R.string.fake_name_fallback)
        }
        val fakeNumber = Prefs.getFakeNumber(this).ifBlank {
            call.details?.handle?.schemeSpecificPart.orEmpty().ifBlank {
                getString(R.string.unknown_number)
            }
        }
        sendBroadcast(
            FakeCallActivity.createUpdateIntent(
                context = this,
                fakeName = fakeName,
                fakeNumber = fakeNumber,
                callState = call.state,
                isMuted = isMuted(),
                isSpeakerOn = isSpeakerOn()
            )
        )
    }

    private fun dismissOverlay() {
        sendBroadcast(FakeCallActivity.createDismissIntent(this))
    }

    private fun isOutgoingCall(call: Call): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            call.details?.callDirection == Call.Details.DIRECTION_OUTGOING
        } else {
            call.state != Call.STATE_RINGING
        }
    }

    private fun Call.identityHash(): Int = System.identityHashCode(this)

    companion object {
        private const val TAG = "MyInCallService"

        @Volatile
        private var activeService: MyInCallService? = null

        @Volatile
        private var currentCall: Call? = null

        fun setMuted(enabled: Boolean) {
            activeService?.setMuted(enabled)
        }

        fun isMuted(): Boolean {
            return activeService?.callAudioState?.isMuted == true
        }

        fun setSpeaker(enabled: Boolean) {
            activeService?.setAudioRoute(
                if (enabled) {
                    CallAudioState.ROUTE_SPEAKER
                } else {
                    CallAudioState.ROUTE_EARPIECE
                }
            )
        }

        fun isSpeakerOn(): Boolean {
            return (activeService?.callAudioState?.route ?: 0) and CallAudioState.ROUTE_SPEAKER != 0
        }

        fun endCurrentCall() {
            currentCall?.disconnect()
        }

        fun currentCallState(): Int {
            return currentCall?.state ?: Call.STATE_NEW
        }
    }
}
