package com.darkrockstudios.libs.platformspellchecker

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.util.Locale

internal actual val spellCheckDispatcher: CoroutineDispatcher get() = Dispatchers.IO

internal actual fun systemLocale(): SpLocale? = Locale.getDefault().toSpLocale()
