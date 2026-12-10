package com.ugolki.assistant.voice

/** Варианты распознанной фразы, от наиболее до наименее вероятного. */
data class VoiceRecognition(val candidates: List<String>)
