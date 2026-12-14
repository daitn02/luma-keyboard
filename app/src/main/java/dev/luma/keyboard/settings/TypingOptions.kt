package dev.luma.keyboard.settings

/** Independent switches; defaults preserve the existing iPhone-like layout. */
data class TypingOptions(
    val numberRow: Boolean=false,
    val passwordNumberRow: Boolean=false,
    val emojiKey: Boolean=true,
    val languageKey: Boolean=true,
    val commaKey: Boolean=false,
    val periodKey: Boolean=false,
    val font: String="Inter",
    val systemFontSize: Boolean=true,
    val fontSize: Int=100,
    val emojiSize: Int=100,
    val suggestionStrip: Boolean=true,
    val autoSpacePunctuation: Boolean=false,
    val apostropheReturn: Boolean=true,
    val longPressSymbols: Boolean=false,
    val flickSymbols: Boolean=false,
    val flickThreshold: Int=24,
    val soundVolume: Int=25,
    val longPressDelay: Int=420,
    val capsLock: Boolean=true,
    val deleteGlideWord: Boolean=true,
    val autoCorrection: Boolean=false,
    val checkSpelling: Boolean=false,
    val checkGrammar: Boolean=false,
    val blockOffensive: Boolean=true,
    val suggestWords: Boolean=true,
    val clipboardEnabled: Boolean=false,
    val clipboardSuggestions: Boolean=true,
    val clipboardEntities: Boolean=true,
    val clipboardScreenshots: Boolean=false,
    val voiceEnabled: Boolean=true,
    val smartTouch: Boolean=true,
    val trackpadDelay: Int=350,
    val directTyping: Boolean=true,
    /** iOS 26 look: rounded keyboard top, uniform rounder keys without shadow, blank space, grey ↵ return. */
    val ios26Style: Boolean=true,
    /** iOS Smart Punctuation: curly quotes/apostrophes and -- → — in prose fields. */
    val smartPunctuation: Boolean=true,
    /** iOS 26 Liquid Glass: translucent, blurred backdrop (Android 12+ with cross-window blur). */
    val glassBackground: Boolean=true,
    /** Recent emoji in an empty suggestion strip (iOS 26 style). Off by default. */
    val recentEmojiStrip: Boolean=false,
    /** 文A in the bottom row. Users who never translate can hide it (Cài đặt › Dịch). */
    val translateKey: Boolean=true
)
