package rw.mworozi.mobile.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.LocalTextStyle
import rw.mworozi.mobile.data.KeyValueStore

/**
 * English and Kinyarwanda for the shared screens (iOS, and the shared parts on Android). The English text is the key,
 * as on the web (mworozi-frontend/locales/rw.ts), and the translations are the web's, so the apps say the same.
 * Reading [code] in a composable makes it redraw when the language changes.
 */
object Lang {
    private const val KEY = "app.language"

    /** "en" or "rw". */
    var code by mutableStateOf("en")
        private set

    private var store: KeyValueStore? = null

    /** The saved language, read once at start. */
    fun init(store: KeyValueStore) {
        this.store = store
        code = store.getString(KEY)?.takeIf { it == "rw" || it == "en" } ?: code
    }

    fun select(language: String) {
        code = if (language == "rw") "rw" else "en"
        store?.putString(KEY, code)
    }

    /** Set by the Android app, which keeps its own choice, so the shared screens follow it. */
    fun follow(language: String) {
        code = if (language == "rw") "rw" else "en"
    }

    /** The text in the chosen language. Anything without a translation stays in English. */
    fun t(text: String): String = if (code == "rw") RwTable.get(text) ?: text else text
}

/** Short name used in the shared screens. */
fun t(text: String): String = Lang.t(text)

/**
 * The shared screens' Text: the same as Material's, with the text in the chosen language. Whole sentences are
 * translated as they are written; text with values in it stays in English where the web has no such sentence.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    // Reading the language here redraws the text when it changes.
    val shown = if (Lang.code == "rw") Lang.t(text) else text
    androidx.compose.material3.Text(
        text = shown,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}
