package com.ugolki.assistant.i18n

/**
 * Язык интерфейса и голоса. Хранится в настройках по имени; при первом
 * запуске берётся из языка системы (английский по умолчанию, русский, если
 * система русскоязычная).
 */
enum class AppLanguage {
    RU,
    EN;

    companion object {
        fun fromStorage(name: String?): AppLanguage? =
            entries.firstOrNull { it.name == name }

        /**
         * Язык по умолчанию: английский, а русский — только если система
         * русскоязычная. Остальные языки системы поддерживаем английским.
         */
        fun fromSystemTag(tag: String?): AppLanguage =
            if (tag?.lowercase()?.startsWith("ru") == true) RU else EN
    }
}
