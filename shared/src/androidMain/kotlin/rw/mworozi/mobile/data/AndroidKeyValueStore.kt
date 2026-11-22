package rw.mworozi.mobile.data

import android.content.Context
import android.content.SharedPreferences

class AndroidKeyValueStore(context: Context) : KeyValueStore {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences("mworozi.shared", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(key: String, value: String) {
        check(preferences.edit().putString(key, value).commit()) { "Could not persist shared offline data." }
    }

    override fun remove(key: String) {
        check(preferences.edit().remove(key).commit()) { "Could not remove shared offline data." }
    }
}
