package com.example.calleridoverlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.calleridoverlay.databinding.ActivityFakeCallBinding
import com.google.android.material.animation.AnimationUtils

class FakeCallActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFakeCallBinding
    private var receiverRegistered = false
    private var isAnimatingOut = false

    private val callUiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_UPDATE_OVERLAY -> {
                    bindIdentity(intent)
                    updateCallState(intent.getIntExtra(EXTRA_CALL_STATE, Call.STATE_NEW))
                    updateControlStates(
                        isMuted = intent.getBooleanExtra(EXTRA_IS_MUTED, false),
                        isSpeakerOn = intent.getBooleanExtra(EXTRA_IS_SPEAKER_ON, false)
                    )
                }

                ACTION_DISMISS_OVERLAY -> {
                    binding.callTimerText.text = getString(R.string.call_state_ended)
                    animateOutAndFinish()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityFakeCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()
        bindButtons()
        bindIdentity(intent)
        updateControlStates(MyInCallService.isMuted(), MyInCallService.isSpeakerOn())
        updateCallState(MyInCallService.currentCallState())
        playEntryAnimation()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bindIdentity(intent)
        updateCallState(intent.getIntExtra(EXTRA_CALL_STATE, MyInCallService.currentCallState()))
        updateControlStates(MyInCallService.isMuted(), MyInCallService.isSpeakerOn())
    }

    override fun onStart() {
        super.onStart()
        registerCallUiReceiver()
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(callUiReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = systemBars.bottom
            )
            windowInsets
        }
    }

    private fun bindButtons() {
        binding.muteButtonLayout.setOnClickListener {
            MyInCallService.setMuted(!MyInCallService.isMuted())
            updateControlStates(MyInCallService.isMuted(), MyInCallService.isSpeakerOn())
        }
        binding.speakerButtonLayout.setOnClickListener {
            MyInCallService.setSpeaker(!MyInCallService.isSpeakerOn())
            updateControlStates(MyInCallService.isMuted(), MyInCallService.isSpeakerOn())
        }
        binding.endCallButton.setOnClickListener {
            binding.callTimerText.text = getString(R.string.call_state_ending)
            MyInCallService.endCurrentCall()
        }
        binding.moreButton.setOnClickListener {
            // Placeholder for more options
        }
    }

    private fun bindIdentity(intent: Intent?) {
        val fakeName = intent?.getStringExtra(EXTRA_FAKE_NAME).orEmpty()
        val fakeNumber = intent?.getStringExtra(EXTRA_FAKE_NUMBER).orEmpty()

        binding.fakeNameText.text = fakeName.ifBlank {
            getString(R.string.fake_name_fallback)
        }
        binding.fakeNumberText.text = fakeNumber.ifBlank {
            getString(R.string.unknown_caller)
        }
    }

    private fun updateCallState(state: Int) {
        val stateStr = when (state) {
            Call.STATE_CONNECTING -> getString(R.string.call_state_connecting)
            Call.STATE_DIALING -> getString(R.string.call_state_dialing)
            Call.STATE_ACTIVE -> "00:02" // Placeholder timer as in screenshot
            Call.STATE_HOLDING -> getString(R.string.call_state_on_hold)
            Call.STATE_RINGING -> getString(R.string.call_state_ringing)
            Call.STATE_DISCONNECTING -> getString(R.string.call_state_ending)
            Call.STATE_DISCONNECTED -> getString(R.string.call_state_ended)
            else -> "00:00"
        }
        
        binding.callTimerText.text = stateStr

        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            binding.root.postDelayed({ animateOutAndFinish() }, 350L)
        }
    }

    private fun updateControlStates(isMuted: Boolean, isSpeakerOn: Boolean) {
        applyToggleStyle(binding.muteIcon, binding.muteText, isMuted)
        applyToggleStyle(binding.speakerIcon, binding.speakerText, isSpeakerOn)
    }

    private fun applyToggleStyle(icon: ImageView, text: TextView, enabled: Boolean) {
        val alpha = if (enabled) 1.0f else 0.4f
        icon.alpha = alpha
        text.alpha = alpha
    }

    private fun playEntryAnimation() {
        binding.identityLayout.alpha = 0f
        binding.identityLayout.translationY = 50f
        binding.identityLayout.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(400L)
            .setInterpolator(AnimationUtils.FAST_OUT_SLOW_IN_INTERPOLATOR)
            .start()
            
        binding.controlsCard.alpha = 0f
        binding.controlsCard.animate()
            .alpha(1f)
            .setDuration(600L)
            .start()
    }

    private fun animateOutAndFinish() {
        if (isFinishing || isDestroyed || isAnimatingOut) {
            return
        }

        isAnimatingOut = true
        binding.root.animate()
            .alpha(0f)
            .setDuration(300L)
            .withEndAction { finish() }
            .start()
    }

    private fun registerCallUiReceiver() {
        if (receiverRegistered) {
            return
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_UPDATE_OVERLAY)
            addAction(ACTION_DISMISS_OVERLAY)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(callUiReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(callUiReceiver, filter)
        }
        receiverRegistered = true
    }

    companion object {
        const val EXTRA_FAKE_NAME = "extra_fake_name"
        const val EXTRA_FAKE_NUMBER = "extra_fake_number"
        const val EXTRA_CALL_STATE = "extra_call_state"
        const val EXTRA_IS_MUTED = "extra_is_muted"
        const val EXTRA_IS_SPEAKER_ON = "extra_is_speaker_on"
        const val ACTION_UPDATE_OVERLAY = "com.example.calleridoverlay.action.UPDATE_OVERLAY"
        const val ACTION_DISMISS_OVERLAY = "com.example.calleridoverlay.action.DISMISS_OVERLAY"

        fun createLaunchIntent(
            context: Context,
            fakeName: String,
            fakeNumber: String,
            callState: Int
        ): Intent {
            return Intent(context, FakeCallActivity::class.java).apply {
                putExtra(EXTRA_FAKE_NAME, fakeName)
                putExtra(EXTRA_FAKE_NUMBER, fakeNumber)
                putExtra(EXTRA_CALL_STATE, callState)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
        }

        fun createUpdateIntent(
            context: Context,
            fakeName: String,
            fakeNumber: String,
            callState: Int,
            isMuted: Boolean,
            isSpeakerOn: Boolean
        ): Intent {
            return Intent(ACTION_UPDATE_OVERLAY).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_FAKE_NAME, fakeName)
                putExtra(EXTRA_FAKE_NUMBER, fakeNumber)
                putExtra(EXTRA_CALL_STATE, callState)
                putExtra(EXTRA_IS_MUTED, isMuted)
                putExtra(EXTRA_IS_SPEAKER_ON, isSpeakerOn)
            }
        }

        fun createDismissIntent(context: Context): Intent {
            return Intent(ACTION_DISMISS_OVERLAY).setPackage(context.packageName)
        }
    }
}
