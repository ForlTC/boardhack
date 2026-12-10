package com.ugolki.assistant.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.ugolki.assistant.i18n.AppStrings

/**
 * Строки текущего языка для всех Compose-экранов. Значение задаётся один раз
 * в MainActivity из состояния игры; экраны читают `LocalStrings.current`.
 */
val LocalStrings = staticCompositionLocalOf { AppStrings.RU }
