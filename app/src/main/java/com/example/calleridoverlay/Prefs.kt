package com.example.calleridoverlay

import android.content.Context

object Prefs {

    private const val PREFS_NAME = "caller_id_overlay_prefs"
    private const val KEY_FAKE_NAME = "key_fake_name"
    private const val KEY_FAKE_NUMBER = "key_fake_number"
    private val VALID_FAKE_NUMBER = Regex("^[+0-9()\\-\\s]{3,25}$")

    fun saveFakeIdentity(context: Context, name: String, number: String) {
        val preparedName = prepareContactName(name)
        val preparedNumber = preparePhoneNumber(number)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAKE_NAME, preparedName)
            .putString(KEY_FAKE_NUMBER, preparedNumber)
            .apply()
    }

    fun saveFakeNumber(context: Context, value: String) {
        val preparedValue = preparePhoneNumber(value)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAKE_NUMBER, preparedValue)
            .apply()
    }

    fun getFakeName(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAKE_NAME, "")
            .orEmpty()
    }

    fun getFakeNumber(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAKE_NUMBER, "")
            .orEmpty()
    }

    fun prepareFakeNumber(rawValue: String): String = preparePhoneNumber(rawValue)

    fun preparePhoneNumber(rawValue: String): String {
        return rawValue.trim().replace("\\s+".toRegex(), " ")
    }

    fun prepareContactName(rawValue: String): String {
        return rawValue.trim().replace("\\s+".toRegex(), " ")
    }

    fun isValidContactName(value: String): Boolean {
        return prepareContactName(value).length >= 2
    }

    fun isValidPhoneStyleNumber(value: String): Boolean {
        val preparedValue = preparePhoneNumber(value)
        val digitCount = preparedValue.count(Char::isDigit)
        val plusCount = preparedValue.count { it == '+' }

        return preparedValue.isNotBlank() &&
            VALID_FAKE_NUMBER.matches(preparedValue) &&
            digitCount in 3..15 &&
            plusCount <= 1 &&
            (!preparedValue.contains('+') || preparedValue.startsWith('+'))
    }

    fun isValidFakeNumber(value: String): Boolean {
        return isValidPhoneStyleNumber(value)
    }

    fun saveLastCall(context: Context, realNumber: String, fakeName: String, fakeNumber: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("last_real_num", realNumber)
            .putString("last_fake_name", fakeName)
            .putString("last_fake_num", fakeNumber)
            .putLong("last_call_time", System.currentTimeMillis())
            .apply()
    }

    fun getLastCallRealNumber(context: Context): String? = 
        getValidLastCallField(context, "last_real_num")

    fun getLastCallFakeName(context: Context): String? = 
        getValidLastCallField(context, "last_fake_name")

    fun getLastCallFakeNumber(context: Context): String? = 
        getValidLastCallField(context, "last_fake_num")

    fun getLastCallTime(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getLong("last_call_time", 0)

    private fun getValidLastCallField(context: Context, key: String): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val time = prefs.getLong("last_call_time", 0)
        if (System.currentTimeMillis() - time > 120_000) return null
        return prefs.getString(key, null)
    }
}
