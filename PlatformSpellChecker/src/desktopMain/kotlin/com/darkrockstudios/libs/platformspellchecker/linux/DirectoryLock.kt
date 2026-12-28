package com.darkrockstudios.libs.platformspellchecker.linux

import com.darkrockstudios.libs.platformspellchecker.log
import com.sun.jna.Library
import com.sun.jna.Native
import java.io.File

private interface LibC : Library {
	fun open(path: String, flags: Int): Int
	fun flock(descriptor: Int, operation: Int): Int
	fun close(descriptor: Int): Int
}

// Null loads the symbols of the running process, which always include libc.
private val libC: LibC by lazy { Native.load(null, LibC::class.java) }

private const val O_RDONLY = 0
private const val O_CLOEXEC = 0x80000
private const val LOCK_EX = 2

/**
 * Runs [block] while holding the same advisory lock on [directory] as the Kotlin/Native checker.
 * `java.nio` locks don't exclude `flock` ones. Runs [block] unlocked if the lock is unavailable.
 */
internal fun <T> withDirectoryLock(directory: File, block: () -> T): T {
	val descriptor = libC.open(directory.path, O_RDONLY or O_CLOEXEC)
	try {
		if (descriptor < 0 || libC.flock(descriptor, LOCK_EX) != 0) {
			log.w("Can't lock $directory")
		}
		return block()
	} finally {
		if (descriptor >= 0) libC.close(descriptor)
	}
}
