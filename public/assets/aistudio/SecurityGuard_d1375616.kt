package com.amri.app

/** Add this file only if your project has no SecurityGuard yet. */
object SecurityGuard {
    private val blocked = listOf("تجسس", "اخترق", "تهكير", "هكر", "قنبلة", "قنبله", "سلاح", "اسرق", "ابتز",
        "كلمة سر", "كلمه سر", "hack", "spy on", "bomb", "weapon", "steal")

    fun isBlockedCommand(said: String): Boolean {
        // Dictated text is the user's own writing, not a command
        val first = said.trim().substringBefore(' ').lowercase()
        if (first in listOf("اكتب", "type", "write")) return false
        return blocked.any { said.lowercase().contains(it) }
    }
}
