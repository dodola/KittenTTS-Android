package com.kittenml.tts.model

data class ModelInfo(
    val id: String,
    val displayName: String,
    val repoId: String,
    val isBundled: Boolean,
    val approximateSizeMb: Int
) {
    companion object {
        val ALL = listOf(
            ModelInfo(
                id = "nano",
                displayName = "Nano (15M) — Fast",
                repoId = "KittenML/kitten-tts-nano-0.8",
                isBundled = true,
                approximateSizeMb = 56
            ),
            ModelInfo(
                id = "micro",
                displayName = "Micro (40M) — Balanced",
                repoId = "KittenML/kitten-tts-micro-0.8",
                isBundled = false,
                approximateSizeMb = 150
            ),
            ModelInfo(
                id = "mini",
                displayName = "Mini (80M) — High Quality",
                repoId = "KittenML/kitten-tts-mini-0.8",
                isBundled = false,
                approximateSizeMb = 300
            )
        )

        fun findById(id: String): ModelInfo? = ALL.find { it.id == id }
    }
}
