package com.ugolki.assistant.voice

/**
 * Ошибки распознавания в терминах приложения, без Android-кодов.
 * Благодаря этому логика восстановления остаётся чистым JVM-кодом.
 */
enum class VoiceError {
    PERMISSION,
    BUSY,
    CLIENT,
    AUDIO,
    NETWORK,
    SERVER,
    NO_MATCH,
    SPEECH_TIMEOUT,
    TOO_MANY_REQUESTS,
    UNKNOWN,
}
