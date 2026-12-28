package com.darkrockstudios.libs.platformspellchecker

import co.touchlab.kermit.Logger

// Kermit writes to the platform log by default, so messages must never contain the user's text.
internal val log = Logger.withTag("PlatformSpellChecker")
