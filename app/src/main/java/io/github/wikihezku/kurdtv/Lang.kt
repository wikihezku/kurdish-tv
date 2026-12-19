package io.github.wikihezku.kurdtv

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

// The app's language: Kurmancî, English, or the device's own
object Lang {
    const val KURMANCI = "ku"
    const val ENGLISH = "en"

    // Empty means the device language
    fun chosen(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags()

    fun choose(tag: String) {
        val list = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        AppCompatDelegate.setApplicationLocales(list)
    }

    fun isKurmanci(context: Context): Boolean =
        context.resources.configuration.locales[0].language == KURMANCI
}

// An error whose message is one of the app's translated strings
class AppError(val res: Int, vararg val args: Any) : Exception()

fun Throwable.describe(context: Context): String =
    if (this is AppError) context.getString(res, *args) else message ?: javaClass.simpleName
