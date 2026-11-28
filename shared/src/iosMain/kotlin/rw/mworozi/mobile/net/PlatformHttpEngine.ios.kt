package rw.mworozi.mobile.net

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

/**
 * The iPhone's HTTP engine. iOS keeps cookies itself by default, alongside the app's own session cookie
 * (MworoziSessionCookie), and the two can disagree: the app then sends a cookie the server no longer knows and the
 * session is lost right after signing in. Here iOS neither stores nor sends cookies, so the session is kept exactly as
 * on Android: one cookie, saved by the app and sent with every request.
 */
actual fun createPlatformHttpEngine(): HttpClientEngine = Darwin.create {
    configureSession {
        HTTPShouldSetCookies = false
        HTTPCookieStorage = null
    }
}
