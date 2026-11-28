package rw.mworozi.mobile.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.i18n.Lang
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * English and Kinyarwanda. The English text is the key, as on the web (mworozi-frontend/locales/rw.ts), so the
 * two apps use the same translations. Choosing a language recomposes every screen that reads [t].
 */
object Strings {

    /** "en" or "rw". Reading it in a composable makes the screen update when it changes. */
    var language by mutableStateOf("en")
        private set

    private var table: Map<String, String> = emptyMap()

    /** Loads the saved language and the Kinyarwanda table. Called once when the app starts. */
    fun init(context: Context) {
        // The web's translations, then our own additions for the few the web does not have yet (rw-extra.json).
        table = listOf("i18n/rw.json", "i18n/rw-extra.json").fold(emptyMap()) { acc, file ->
            try {
                val text = context.assets.open(file).bufferedReader().use { it.readText() }
                acc + Json.parseToJsonElement(text).jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content }
            } catch (e: Exception) {
                acc
            }
        }
        language = context.getSharedPreferences("app", Context.MODE_PRIVATE).getString("language", "en") ?: "en"
        // The shared screens (the association dashboard, …) follow the same choice.
        Lang.follow(language)
    }

    fun select(context: Context, code: String) {
        context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("language", code).apply()
        language = code
        Lang.follow(code)
    }

    /** The text in the chosen language. Anything without a translation stays in English. */
    fun t(text: String): String = if (language == "rw") table[text] ?: text else text
}

/** Short name used in the screens. */
fun t(text: String): String = Strings.t(text)

/** The translated text with values filled in: use %1$s, %2$s … in the English key. */
fun tf(text: String, vararg values: Any): String = String.format(Strings.t(text), *values)
