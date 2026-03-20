package com.kittenml.tts.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ModelConfig(
    val type: String,
    @SerialName("model_file") val modelFile: String,
    val voices: String,
    @SerialName("speed_priors") val speedPriors: Map<String, Float> = emptyMap(),
    @SerialName("voice_aliases") val voiceAliases: Map<String, String> = emptyMap()
)
