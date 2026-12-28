package com.darkrockstudios.libs.platformspellchecker

import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.Foundation.preferredLanguages

internal actual fun systemLocale(): SpLocale {
	val tag = NSLocale.preferredLanguages.firstOrNull() as? String ?: NSLocale.currentLocale.localeIdentifier
	return parseLanguageTag(tag) ?: SpLocale("")
}
