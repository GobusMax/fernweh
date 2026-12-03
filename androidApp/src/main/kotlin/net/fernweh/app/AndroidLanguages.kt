package net.fernweh.app

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import net.fernweh.ui.settings.AppLanguages

/**
 * The app's language through Android's per-app language (Android 13+, docs/adr/0011): the same
 * setting as Settings > Apps > Fernweh > Language. Android keeps it and restarts the screens in it.
 */
class AndroidLanguages(private val context: Context) : AppLanguages {
    override val canChoose: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun chosen(): String? {
        if (!canChoose) return null
        val locales = manager().applicationLocales
        return if (locales.isEmpty) null else locales[0].toLanguageTag()
    }

    override fun choose(tag: String?) {
        if (!canChoose) return
        manager().applicationLocales = if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun manager(): LocaleManager = context.getSystemService(LocaleManager::class.java)
}
