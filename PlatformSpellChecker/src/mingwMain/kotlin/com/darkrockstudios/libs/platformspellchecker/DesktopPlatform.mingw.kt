package com.darkrockstudios.libs.platformspellchecker

import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKStringFromUtf16
import platform.windows.GetUserDefaultUILanguage
import platform.windows.LCIDToLocaleName
import platform.windows.LOCALE_NAME_MAX_LENGTH

internal actual fun systemLocale(): SpLocale = memScoped {
	val name = allocArray<UShortVar>(LOCALE_NAME_MAX_LENGTH)
	val length = LCIDToLocaleName(GetUserDefaultUILanguage().convert(), name, LOCALE_NAME_MAX_LENGTH, 0u)
	(if (length > 0) parseLanguageTag(name.toKStringFromUtf16()) else null) ?: SpLocale("")
}
