package net.fernweh.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.language
import net.fernweh.ui.resources.language_phone
import org.jetbrains.compose.resources.stringResource

/** The app's language: the phone's, or English or German whatever the phone uses. */
enum class LanguageChoice(val tag: String?) {
    PHONE(null),
    ENGLISH("en"),
    GERMAN("de"),
    ;

    companion object {
        /** The choice for the app's language [tag] (null: none chosen); the app speaks English and German only. */
        fun of(tag: String?): LanguageChoice = when {
            tag.isNullOrEmpty() -> PHONE
            tag.lowercase().startsWith("de") -> GERMAN
            else -> ENGLISH
        }
    }
}

/**
 * The app's own language, kept by the platform (Android 13+: the per-app language, which the
 * phone's settings show too). Where it can't be chosen, the app follows the phone.
 */
interface AppLanguages {
    val canChoose: Boolean

    /** The chosen language tag, or null when the app follows the phone. */
    fun chosen(): String?

    /** Chooses [tag] (null: the phone's language); the app's screens restart in it. */
    fun choose(tag: String?)
}

/** Platforms without a per-app language: the app always follows the phone. */
object PhoneLanguageOnly : AppLanguages {
    override val canChoose = false

    override fun chosen(): String? = null

    override fun choose(tag: String?) = Unit
}

/** The choice's name: languages in their own words, so they can be found in any language. */
@Composable
fun LanguageChoice.label(): String = when (this) {
    LanguageChoice.PHONE -> stringResource(Res.string.language_phone)
    LanguageChoice.ENGLISH -> "English"
    LanguageChoice.GERMAN -> "Deutsch"
}

/** The name in its own language's voice: TalkBack says "Deutsch" in German, also in English. */
@Composable
private fun LanguageChoice.spokenLabel(): AnnotatedString =
    AnnotatedString(label(), SpanStyle(localeList = tag?.let { LocaleList(it) }))

@Composable
fun LanguageDialog(current: LanguageChoice, onChoose: (LanguageChoice) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.language)) },
        text = {
            Column(Modifier.selectableGroup()) {
                LanguageChoice.entries.forEach { choice ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(selected = choice == current, role = Role.RadioButton) { onChoose(choice) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == current, onClick = null)
                        Text(choice.spokenLabel(), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
