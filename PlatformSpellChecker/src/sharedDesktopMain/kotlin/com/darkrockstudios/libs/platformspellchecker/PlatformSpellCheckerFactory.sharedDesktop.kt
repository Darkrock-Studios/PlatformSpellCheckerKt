package com.darkrockstudios.libs.platformspellchecker

import com.darkrockstudios.libs.platformspellchecker.native.NativeSpellCheckerFactory

actual class PlatformSpellCheckerFactory() {
	actual suspend fun createSpellChecker(locale: SpLocale?): PlatformSpellChecker {
		return if (locale == null) {
			PlatformSpellChecker()
		} else {
			if (!hasLanguage(locale)) {
				throw IllegalArgumentException("Locale not supported: ${locale.toLanguageTag()}")
			}
			PlatformSpellChecker(locale)
		}
	}

	actual fun hasLanguage(locale: SpLocale): Boolean {
		if (locale.language.isBlank()) return false
		return try {
			NativeSpellCheckerFactory.isLanguageSupported(locale.toLanguageTag())
		} catch (_: Throwable) {
			false
		}
	}

	actual fun isAvailable(): Boolean = try {
		NativeSpellCheckerFactory.isAvailable()
	} catch (_: Throwable) {
		false
	}

	actual fun currentSystemLocale(): SpLocale = try {
		systemLocale()
	} catch (_: Throwable) {
		null
	} ?: SpLocale("")

	actual fun availableLocales(): List<SpLocale> {
		val tags = try {
			NativeSpellCheckerFactory.supportedLanguages()
		} catch (_: Throwable) {
			emptyList()
		}
		val locales = tags.mapNotNull { parseLanguageTag(it) }.distinct()
		return locales.ifEmpty { listOf(currentSystemLocale()) }
	}
}
