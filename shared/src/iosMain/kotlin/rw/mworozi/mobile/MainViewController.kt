package rw.mworozi.mobile

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.OfflineRegistrationQueue
import rw.mworozi.mobile.data.IosKeyValueStore
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.MworoziSessionCookie
import rw.mworozi.mobile.ui.SharedRegistrationApp

/** [baseUrl] comes from the app's Info.plist (MworoziApiBaseURL), ending in /api/v1/. */
fun MainViewController(baseUrl: String): UIViewController {
    val store = IosKeyValueStore()
    // The language chosen last time (English or Kinyarwanda).
    rw.mworozi.mobile.i18n.Lang.init(store)
    val api = MworoziHttpApi(
        baseUrl = baseUrl,
        session = MworoziSessionCookie(store),
    )
    val registrationQueue = OfflineRegistrationQueue(store)
    val farmQueue = OfflineFarmQueue(store)
    return ComposeUIViewController {
        SharedRegistrationApp(api, registrationQueue, farmQueue, store)
    }
}
