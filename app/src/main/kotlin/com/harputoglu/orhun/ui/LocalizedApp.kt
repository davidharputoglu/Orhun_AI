package com.harputoglu.orhun.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.harputoglu.orhun.util.LanguagePacks
import java.util.Locale

/** Retrouve l'activité derrière les enveloppes de contexte (dont [PackContext]). */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val next = current.baseContext
        if (next === current) break
        current = next
    }
    return null
}

/**
 * Rend les textes des écrans Compose dans la langue téléchargée choisie.
 * Sans pack installé, l'application garde ses ressources Android normales.
 */
@Composable
fun LocalizedApp(uiLanguage: String, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val strings = remember(uiLanguage) { LanguagePacks.strings(base, uiLanguage) }
    if (strings == null) {
        content()
        return
    }
    val res = remember(strings, base) { PackResources(base.resources, strings) }
    val ctx = remember(res, base) { PackContext(base, res) }
    CompositionLocalProvider(LocalContext provides ctx, content = content)
}

private class PackContext(base: Context, private val res: Resources) : ContextWrapper(base) {
    override fun getResources(): Resources = res
}

/** Resources en lecture seule : chaque texte connu du pack remplace celui de l'application. */
private class PackResources(
    base: Resources,
    private val strings: Map<String, String>
) : Resources(base.assets, base.displayMetrics, base.configuration) {
    private val names = HashMap<Int, String>()

    private fun entryName(id: Int): String = synchronized(names) {
        names.getOrPut(id) { getResourceEntryName(id) }
    }

    private fun translated(id: Int): String? = runCatching { strings[entryName(id)] }.getOrNull()

    override fun getText(id: Int): CharSequence = translated(id) ?: super.getText(id)

    override fun getString(id: Int): String = translated(id) ?: super.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any?): String {
        val template = translated(id) ?: return super.getString(id, *formatArgs)
        return runCatching { String.format(Locale.getDefault(), template, *formatArgs) }
            .getOrElse { template }
    }

    override fun getQuantityString(id: Int, quantity: Int): String =
        translated(id) ?: super.getQuantityString(id, quantity)

    override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any?): String {
        val template = translated(id) ?: return super.getQuantityString(id, quantity, *formatArgs)
        return runCatching { String.format(Locale.getDefault(), template, *formatArgs) }
            .getOrElse { template }
    }
}
