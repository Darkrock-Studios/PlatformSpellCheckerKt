package com.darkrockstudios.libs.platformspellchecker.native

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex

/**
 * Serializes access to a native handle, and keeps [close] from freeing it while another thread
 * is still inside a call.
 */
internal class NativeResource<T : Any>(handle: T, private val free: (T) -> Unit) : AutoCloseable {
	private val mutex = Mutex()
	private var handle: T? = handle

	/** @throws IllegalStateException if closed. */
	fun <R> use(block: (T) -> R): R = locked {
		block(checkNotNull(handle) { "Spell checker has been closed" })
	}

	override fun close() = locked {
		handle?.let(free)
		handle = null
	}

	private inline fun <R> locked(block: () -> R): R {
		if (!mutex.tryLock()) runBlocking { mutex.lock() }
		try {
			return block()
		} finally {
			mutex.unlock()
		}
	}
}
