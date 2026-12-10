package com.ugolki.assistant.i18n

/**
 * Строки интерфейса для выбранного языка.
 *
 * Перевод пишется рядом с местом использования: `s.t("Отменить", "Undo")`.
 * Так видно оба варианта сразу, и нельзя забыть один из них. Для фраз
 * с подстановкой обе строки используют одни и те же значения.
 */
class AppStrings(val language: AppLanguage) {

    /** Русский текст для [AppLanguage.RU], английский для [AppLanguage.EN]. */
    fun t(ru: String, en: String): String =
        if (language == AppLanguage.EN) en else ru

    companion object {
        val RU = AppStrings(AppLanguage.RU)
        val EN = AppStrings(AppLanguage.EN)
    }
}
