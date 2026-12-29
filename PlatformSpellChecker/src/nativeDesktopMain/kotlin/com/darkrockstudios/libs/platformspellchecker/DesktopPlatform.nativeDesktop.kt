package com.darkrockstudios.libs.platformspellchecker

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal actual val spellCheckDispatcher: CoroutineDispatcher get() = Dispatchers.IO
