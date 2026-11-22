package rw.mworozi.mobile.data

/** Small platform storage boundary for preferences used by shared offline features. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}
