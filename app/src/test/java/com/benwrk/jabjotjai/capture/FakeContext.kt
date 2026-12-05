package com.benwrk.jabjotjai.capture

import android.content.ContextWrapper
import android.content.SharedPreferences

/** A context with nothing but shared preferences, kept in memory. */
internal class FakeContext : ContextWrapper(null) {
    private val preferences = mutableMapOf<String, FakePreferences>()

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences.getOrPut(name) { FakePreferences() }
}

private class FakePreferences : SharedPreferences {
    private var stored = emptyMap<String, Any>()

    override fun getAll(): Map<String, *> = stored
    override fun getString(key: String, defValue: String?): String? = stored[key] as String? ?: defValue
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = error("no string sets here")
    override fun getInt(key: String, defValue: Int): Int = stored[key] as Int? ?: defValue
    override fun getLong(key: String, defValue: Long): Long = stored[key] as Long? ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = stored[key] as Float? ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = stored[key] as Boolean? ?: defValue
    override fun contains(key: String): Boolean = key in stored
    override fun edit(): SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    /** Clears first and then puts, whatever order they were called in, as `SharedPreferences.Editor.clear` says. */
    private inner class Editor : SharedPreferences.Editor {
        private var clears = false
        private val changes = mutableMapOf<String, Any?>()

        private fun change(key: String, value: Any?) = apply { changes[key] = value }

        override fun putString(key: String, value: String?) = change(key, value)
        override fun putStringSet(key: String, values: Set<String>?) = change(key, values)
        override fun putInt(key: String, value: Int) = change(key, value)
        override fun putLong(key: String, value: Long) = change(key, value)
        override fun putFloat(key: String, value: Float) = change(key, value)
        override fun putBoolean(key: String, value: Boolean) = change(key, value)
        override fun remove(key: String) = change(key, null)
        override fun clear() = apply { clears = true }

        override fun commit(): Boolean {
            val merged: Map<String, Any?> = (if (clears) emptyMap() else stored) + changes
            stored = merged.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
