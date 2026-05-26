package com.example.calleridoverlay

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LocalContactsRepository(context: Context) {

    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<LocalContact> {
        val rawValue = preferences.getString(KEY_CONTACTS, "[]").orEmpty()
        val jsonArray = JSONArray(rawValue)
        val contacts = mutableListOf<LocalContact>()

        for (index in 0 until jsonArray.length()) {
            val item = jsonArray.optJSONObject(index) ?: continue
            contacts += LocalContact(
                id = item.optLong(KEY_ID),
                name = item.optString(KEY_NAME),
                phoneNumber = item.optString(KEY_PHONE_NUMBER)
            )
        }

        return contacts.sortedBy { it.name.lowercase() }
    }

    fun upsert(contact: LocalContact) {
        val contacts = getAll().toMutableList()
        val existingIndex = contacts.indexOfFirst {
            normalizeNumber(it.phoneNumber) == normalizeNumber(contact.phoneNumber)
        }

        if (existingIndex >= 0) {
            contacts[existingIndex] = contact.copy(id = contacts[existingIndex].id)
        } else {
            contacts += contact
        }

        saveAll(contacts)
    }

    fun delete(contact: LocalContact) {
        val updatedContacts = getAll().filterNot { it.id == contact.id }
        saveAll(updatedContacts)
    }

    fun findByNumber(number: String): LocalContact? {
        val normalizedNumber = normalizeNumber(number)
        if (normalizedNumber.isBlank()) {
            return null
        }
        return getAll().firstOrNull {
            normalizeNumber(it.phoneNumber) == normalizedNumber
        }
    }

    private fun saveAll(contacts: List<LocalContact>) {
        val jsonArray = JSONArray()
        contacts.forEach { contact ->
            jsonArray.put(
                JSONObject()
                    .put(KEY_ID, contact.id)
                    .put(KEY_NAME, contact.name)
                    .put(KEY_PHONE_NUMBER, contact.phoneNumber)
            )
        }

        preferences.edit()
            .putString(KEY_CONTACTS, jsonArray.toString())
            .apply()
    }

    private fun normalizeNumber(number: String): String {
        return number.filter { it.isDigit() || it == '+' }
    }

    companion object {
        private const val PREFS_NAME = "caller_id_overlay_contacts"
        private const val KEY_CONTACTS = "contacts"
        private const val KEY_ID = "id"
        private const val KEY_NAME = "name"
        private const val KEY_PHONE_NUMBER = "phone_number"
    }
}
