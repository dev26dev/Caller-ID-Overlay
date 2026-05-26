package com.example.calleridoverlay

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log

class MyCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()

        runCatching {
            respondToCall(callDetails, response)
        }.onFailure { throwable ->
            Log.w(TAG, "Call screening response failed.", throwable)
        }
    }

    companion object {
        private const val TAG = "MyCallScreeningSvc"
    }
}
