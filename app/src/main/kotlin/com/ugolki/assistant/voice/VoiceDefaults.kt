package com.ugolki.assistant.voice

import com.ugolki.assistant.i18n.AppLanguage

/**
 * Значения голосовых настроек по умолчанию для выбранного языка.
 * При смене языка нетронутые пользователем значения заменяются на
 * перевод, а настроенные вручную остаются как есть.
 */
object VoiceDefaults {

    fun cancelCommand(language: AppLanguage): String = when (language) {
        AppLanguage.RU -> "нет стоп"
        AppLanguage.EN -> "cancel"
    }

    fun repeatCommand(language: AppLanguage): String = when (language) {
        AppLanguage.RU -> "ещё раз"
        AppLanguage.EN -> "repeat"
    }
}
