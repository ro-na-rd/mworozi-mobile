package rw.mworozi.mobile.data

import android.content.Context

/** Remembers whether this phone has shown the welcome walkthrough. Shown once, then the app goes straight to sign-in. */
class OnboardingStore(context: Context) {
    private val prefs = context.getSharedPreferences("launch", Context.MODE_PRIVATE)

    val hasSeenOnboarding: Boolean get() = prefs.getBoolean(KEY, false)

    fun markSeen() {
        prefs.edit().putBoolean(KEY, true).apply()
    }

    private companion object {
        const val KEY = "hasSeenOnboarding"
    }
}
