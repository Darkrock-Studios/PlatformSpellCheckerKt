package com.darkrockstudios.libs.platformspellchecker

import com.darkrockstudios.libs.platformspellchecker.native.environment

/** Reads the message locale from the environment in the order glibc does, e.g. `en_US.UTF-8`. */
internal actual fun systemLocale(): SpLocale? {
	val name = listOf("LC_ALL", "LC_MESSAGES", "LANG").firstNotNullOfOrNull { environment(it) }
	// The C and POSIX locales are English.
	return name?.substringBefore('.')?.substringBefore('@')?.let(::parseLanguageTag) ?: SpLocale.EN
}
