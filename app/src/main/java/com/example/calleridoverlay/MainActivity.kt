package com.example.calleridoverlay

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.transition.AutoTransition
import androidx.transition.Fade
import androidx.transition.TransitionManager
import com.example.calleridoverlay.databinding.ActivityMainBinding
import com.example.calleridoverlay.databinding.ViewDialKeyBinding
import com.google.android.material.snackbar.Snackbar
import java.util.Date

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val contactsRepository by lazy { LocalContactsRepository(this) }
    private val contactsAdapter by lazy {
        ContactsAdapter(
            onItemClick = { contact ->
                setDialedNumber(contact.phoneNumber)
                showTab(ScreenTab.DIAL)
            },
            onCallClick = { contact ->
                setDialedNumber(contact.phoneNumber)
                attemptCall(contact.phoneNumber)
            },
            onDeleteClick = { contact ->
                deleteContact(contact)
            }
        )
    }
    private val recentsAdapter by lazy {
        RecentCallsAdapter(
            onItemClick = { item ->
                setDialedNumber(item.phoneNumber)
                showTab(ScreenTab.DIAL)
            },
            onCallClick = { item ->
                setDialedNumber(item.phoneNumber)
                attemptCall(item.phoneNumber)
            }
        )
    }

    private var dialedNumber = ""
    private var pendingCallNumber: String? = null

    private val defaultDialerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateDialerStatus()
            continuePendingCallIfPossible()
        }

    private val callPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                continuePendingCallIfPossible()
            } else {
                Snackbar.make(binding.root, R.string.call_permission_denied, Snackbar.LENGTH_LONG)
                    .show()
            }
        }

    private val callLogPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                loadRecentCalls()
            } else {
                renderRecentCalls(emptyList())
                binding.recentsEmptyText.visibility = View.VISIBLE
                binding.recentsEmptyText.text = getString(R.string.recents_permission_required)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()
        setupLists()
        bindInitialState()
        bindListeners()
        handleDialIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDialIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        updateDialerStatus()
        refreshContacts()
        if (binding.recentsContent.visibility == View.VISIBLE && hasPermission(Manifest.permission.READ_CALL_LOG)) {
            loadRecentCalls()
        }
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

    private fun setupLists() {
        binding.contactsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.contactsRecyclerView.adapter = contactsAdapter

        binding.recentsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.recentsRecyclerView.adapter = recentsAdapter
    }

    private fun bindInitialState() {
        val fakeName = Prefs.getFakeName(this)
        val fakeNumber = Prefs.getFakeNumber(this)

        binding.fakeNameEditText.setText(fakeName)
        binding.fakeNumberEditText.setText(fakeNumber)
        binding.fakeNameEditText.setSelection(fakeName.length)
        binding.fakeNumberEditText.setSelection(fakeNumber.length)

        updateDialedNumberUi()
        updateDialerStatus()
        refreshContacts()
        showTab(ScreenTab.DIAL)
    }

    private fun bindListeners() {
        binding.fakeNameEditText.doAfterTextChanged {
            binding.fakeNameInputLayout.error = null
        }
        binding.fakeNumberEditText.doAfterTextChanged {
            binding.fakeNumberInputLayout.error = null
        }

        binding.saveIdentityButton.setOnClickListener {
            saveFakeIdentity()
        }
        binding.defaultDialerButton.setOnClickListener {
            requestDefaultDialerRole()
        }
        
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.tab_keypad -> {
                    showTab(ScreenTab.DIAL, updateNav = false)
                    true
                }
                R.id.tab_recents -> {
                    showTab(ScreenTab.RECENTS, updateNav = false)
                    true
                }
                R.id.tab_contacts -> {
                    showTab(ScreenTab.CONTACTS, updateNav = false)
                    true
                }
                else -> false
            }
        }

        binding.settingsButton.setOnClickListener {
            TransitionManager.beginDelayedTransition(binding.contentFrame, AutoTransition().setDuration(200))
            if (binding.settingsContent.visibility == View.VISIBLE) {
                binding.settingsContent.visibility = View.GONE
            } else {
                binding.settingsContent.visibility = View.VISIBLE
            }
        }

        binding.backspaceButton.setOnClickListener {
            removeLastDialCharacter()
        }
        binding.backspaceButton.setOnLongClickListener {
            dialedNumber = ""
            updateDialedNumberUi()
            true
        }
        binding.callButton.setOnClickListener {
            attemptCall()
        }

        setupDialPad()
    }

    private fun setupDialPad() {
        val dialPadMap = mapOf(
            binding.key1.root to ("1" to ""),
            binding.key2.root to ("2" to "ABC"),
            binding.key3.root to ("3" to "DEF"),
            binding.key4.root to ("4" to "GHI"),
            binding.key5.root to ("5" to "JKL"),
            binding.key6.root to ("6" to "MNO"),
            binding.key7.root to ("7" to "PQRS"),
            binding.key8.root to ("8" to "TUV"),
            binding.key9.root to ("9" to "WXYZ"),
            binding.keyStar.root to ("*" to ""),
            binding.key0.root to ("0" to "+"),
            binding.keyHash.root to ("#" to "")
        )

        dialPadMap.forEach { (view, pair) ->
            val keyBinding = ViewDialKeyBinding.bind(view)
            keyBinding.keyText.text = pair.first
            keyBinding.keySubtext.text = pair.second
            
            view.setOnClickListener {
                appendDialCharacter(pair.first)
            }
            
            if (pair.first == "0") {
                view.setOnLongClickListener {
                    appendDialCharacter("+")
                    true
                }
            }
        }
    }

    private fun saveFakeIdentity() {
        val fakeName = Prefs.prepareContactName(
            binding.fakeNameEditText.text?.toString().orEmpty()
        )
        val fakeNumber = Prefs.preparePhoneNumber(
            binding.fakeNumberEditText.text?.toString().orEmpty()
        )

        var hasError = false
        if (!Prefs.isValidContactName(fakeName)) {
            binding.fakeNameInputLayout.error = getString(R.string.invalid_fake_name)
            hasError = true
        }
        if (!Prefs.isValidPhoneStyleNumber(fakeNumber)) {
            binding.fakeNumberInputLayout.error = getString(R.string.invalid_fake_number)
            hasError = true
        }
        if (hasError) {
            return
        }

        Prefs.saveFakeIdentity(this, fakeName, fakeNumber)
        binding.settingsContent.visibility = View.GONE
        Snackbar.make(binding.root, R.string.fake_identity_saved, Snackbar.LENGTH_SHORT).show()
    }

    private fun deleteContact(contact: LocalContact) {
        contactsRepository.delete(contact)
        refreshContacts()
        updateDialedNumberUi()
        Snackbar.make(binding.root, R.string.contact_deleted, Snackbar.LENGTH_SHORT).show()
    }

    private fun requestDefaultDialerRole() {
        if (isDefaultDialer()) {
            Snackbar.make(binding.root, R.string.default_dialer_already_enabled, Snackbar.LENGTH_SHORT)
                .show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                defaultDialerLauncher.launch(
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                )
                return
            }
        }

        val legacyIntent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        }
        defaultDialerLauncher.launch(legacyIntent)
    }

    private fun attemptCall(numberOverride: String = dialedNumber) {
        val preparedNumber = sanitizeDialedNumber(numberOverride)
        if (preparedNumber.isBlank()) {
            Snackbar.make(binding.root, R.string.nothing_to_call, Snackbar.LENGTH_SHORT).show()
            return
        }
        if (!preparedNumber.matches(DIALABLE_PATTERN)) {
            Snackbar.make(binding.root, R.string.invalid_dialed_number, Snackbar.LENGTH_SHORT).show()
            return
        }

        pendingCallNumber = preparedNumber

        if (!isDefaultDialer()) {
            Snackbar.make(binding.root, R.string.default_dialer_needed_for_call, Snackbar.LENGTH_LONG)
                .show()
            requestDefaultDialerRole()
            return
        }

        if (!hasPermission(Manifest.permission.CALL_PHONE)) {
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
            return
        }

        placeCall(preparedNumber)
    }

    private fun continuePendingCallIfPossible() {
        val number = pendingCallNumber ?: return
        if (!isDefaultDialer()) {
            return
        }
        if (!hasPermission(Manifest.permission.CALL_PHONE)) {
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
            return
        }
        placeCall(number)
    }

    private fun placeCall(number: String) {
        val telecomManager = getSystemService(TelecomManager::class.java)
        val callUri = Uri.fromParts(PhoneAccount.SCHEME_TEL, number, null)

        runCatching {
            if (telecomManager != null) {
                telecomManager.placeCall(callUri, Bundle.EMPTY)
            } else {
                startActivity(Intent(Intent.ACTION_CALL, callUri))
            }
            
            Prefs.saveLastCall(
                this,
                number,
                Prefs.getFakeName(this).ifBlank { getString(R.string.fake_name_fallback) },
                Prefs.getFakeNumber(this).ifBlank { number }
            )
            
            pendingCallNumber = null
        }.onFailure {
            Snackbar.make(binding.root, getString(R.string.call_failed), Snackbar.LENGTH_LONG).show()
        }
    }

    private fun showTab(tab: ScreenTab, updateNav: Boolean = true) {
        val transition = Fade().setDuration(250)
        TransitionManager.beginDelayedTransition(binding.contentFrame, transition)

        binding.dialContent.visibility = if (tab == ScreenTab.DIAL) View.VISIBLE else View.GONE
        binding.recentsContent.visibility = if (tab == ScreenTab.RECENTS) View.VISIBLE else View.GONE
        binding.contactsContent.visibility = if (tab == ScreenTab.CONTACTS) View.VISIBLE else View.GONE
        binding.settingsContent.visibility = View.GONE

        TransitionManager.beginDelayedTransition(binding.headerLayout, Fade().setDuration(150))
        binding.appTitle.text = when(tab) {
            ScreenTab.DIAL -> "Phone"
            ScreenTab.RECENTS -> "Recents"
            ScreenTab.CONTACTS -> "Contacts"
        }

        if (updateNav) {
            val navId = when (tab) {
                ScreenTab.DIAL -> R.id.tab_keypad
                ScreenTab.RECENTS -> R.id.tab_recents
                ScreenTab.CONTACTS -> R.id.tab_contacts
            }
            if (binding.bottomNavigation.selectedItemId != navId) {
                binding.bottomNavigation.selectedItemId = navId
            }
        }

        if (tab == ScreenTab.RECENTS) {
            if (hasPermission(Manifest.permission.READ_CALL_LOG)) {
                loadRecentCalls()
            } else {
                renderRecentCalls(emptyList())
                binding.recentsEmptyText.visibility = View.VISIBLE
                binding.recentsEmptyText.text = getString(R.string.recents_permission_required)
                callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
            }
        }
    }

    private fun loadRecentCalls() {
        val recentCalls = mutableListOf<RecentCallItem>()
        val projection = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE
        )

        contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val numberIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val cachedNameIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val typeIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val dateIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)

            while (cursor.moveToNext() && recentCalls.size < 30) {
                val number = cursor.getString(numberIndex).orEmpty()
                val cachedName = cursor.getString(cachedNameIndex).orEmpty()
                val type = cursor.getInt(typeIndex)
                val timestamp = cursor.getLong(dateIndex)
                val matchedContact = contactsRepository.findByNumber(number)

                val displayName = when {
                    cachedName.isNotBlank() -> cachedName
                    matchedContact != null -> matchedContact.name
                    else -> getString(R.string.unknown_caller)
                }

                recentCalls += RecentCallItem(
                    displayName = displayName,
                    phoneNumber = number.ifBlank { getString(R.string.unknown_number) },
                    metaLine = getString(
                        R.string.recent_call_meta,
                        resolveCallType(type),
                        formatRecentDate(timestamp)
                    )
                )
            }
        }

        val lastReal = Prefs.getLastCallRealNumber(this)
        if (lastReal != null && recentCalls.isNotEmpty()) {
            val first = recentCalls[0]
            if (sanitizeDialedNumber(first.phoneNumber) == sanitizeDialedNumber(lastReal)) {
                val fakeName = Prefs.getLastCallFakeName(this) ?: first.displayName
                val fakeNum = Prefs.getLastCallFakeNumber(this) ?: first.phoneNumber
                recentCalls[0] = first.copy(displayName = fakeName, phoneNumber = fakeNum)
            }
        }

        renderRecentCalls(recentCalls)
    }

    private fun renderRecentCalls(items: List<RecentCallItem>) {
        recentsAdapter.submitList(items)
        binding.recentsEmptyText.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        if (items.isEmpty() && hasPermission(Manifest.permission.READ_CALL_LOG)) {
            binding.recentsEmptyText.text = getString(R.string.recents_empty)
        }
    }

    private fun refreshContacts() {
        val contacts = contactsRepository.getAll()
        contactsAdapter.submitList(contacts)
        binding.contactsEmptyText.visibility = if (contacts.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun appendDialCharacter(character: String) {
        dialedNumber += character
        updateDialedNumberUi()
    }

    private fun removeLastDialCharacter() {
        if (dialedNumber.isEmpty()) {
            return
        }
        dialedNumber = dialedNumber.dropLast(1)
        updateDialedNumberUi()
    }

    private fun setDialedNumber(number: String) {
        dialedNumber = sanitizeDialedNumber(number)
        updateDialedNumberUi()
    }

    private fun updateDialedNumberUi() {
        val hasNumber = dialedNumber.isNotBlank()
        binding.dialedNumberText.text = if (hasNumber) {
            dialedNumber
        } else {
            ""
        }
        binding.backspaceButton.visibility = if (hasNumber) View.VISIBLE else View.INVISIBLE

        val matchedContact = contactsRepository.findByNumber(dialedNumber)
        binding.matchedContactText.text = matchedContact?.name ?: ""
    }

    private fun updateDialerStatus() {
        val isDefaultDialer = isDefaultDialer()
        binding.statusText.text = getString(
            if (isDefaultDialer) {
                R.string.default_dialer_active
            } else {
                R.string.default_dialer_inactive
            }
        )
        binding.defaultDialerButton.isEnabled = !isDefaultDialer
        binding.defaultDialerButton.text = getString(
            if (isDefaultDialer) {
                R.string.default_dialer_enabled_button
            } else {
                R.string.default_dialer_button
            }
        )
    }

    private fun handleDialIntent(intent: Intent?) {
        val incomingNumber = intent?.data?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        setDialedNumber(incomingNumber)
        showTab(ScreenTab.DIAL)
    }

    private fun sanitizeDialedNumber(rawValue: String): String {
        return rawValue.trim().replace("[\\s()\\-]".toRegex(), "")
    }

    private fun formatRecentDate(timestamp: Long): String {
        return DateFormat.format("dd MMM, hh:mm a", Date(timestamp)).toString()
    }

    private fun resolveCallType(callType: Int): String {
        return when (callType) {
            CallLog.Calls.OUTGOING_TYPE -> getString(R.string.recent_type_outgoing)
            CallLog.Calls.INCOMING_TYPE -> getString(R.string.recent_type_incoming)
            CallLog.Calls.MISSED_TYPE -> getString(R.string.recent_type_missed)
            CallLog.Calls.REJECTED_TYPE -> getString(R.string.recent_type_rejected)
            else -> getString(R.string.recent_type_other)
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun isDefaultDialer(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val telecomManager = getSystemService(TelecomManager::class.java)
            telecomManager?.defaultDialerPackage == packageName
        }
    }

    private enum class ScreenTab {
        DIAL,
        RECENTS,
        CONTACTS
    }

    companion object {
        private val DIALABLE_PATTERN = Regex("^[+*#0-9]{1,20}$")
    }
}
