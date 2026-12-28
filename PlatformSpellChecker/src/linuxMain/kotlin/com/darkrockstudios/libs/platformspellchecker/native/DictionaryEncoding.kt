package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.log
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.toLong
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.iconv.iconv
import platform.iconv.iconv_close
import platform.iconv.iconv_open

/**
 * Converts words to and from the encoding a dictionary declares, since Hunspell exchanges raw
 * bytes in that encoding. Not thread safe.
 */
internal class DictionaryEncoding private constructor(
	// Both null for UTF-8, which needs no conversion.
	private val encoder: COpaquePointer?,
	private val decoder: COpaquePointer?,
) : AutoCloseable {

	/** @return the NUL terminated bytes of [word], or null if the encoding can't represent it. */
	fun encode(word: String): ByteArray? {
		val utf8 = word.encodeToByteArray()
		val bytes = if (encoder == null) utf8 else convert(encoder, utf8)
		return bytes?.plus(0)
	}

	fun decode(word: CString): String? {
		var length = 0
		while (word[length] != 0.toByte()) length++
		val bytes = word.readBytes(length)
		return (if (decoder == null) bytes else convert(decoder, bytes))?.decodeToString()
	}

	override fun close() {
		encoder?.let { iconv_close(it) }
		decoder?.let { iconv_close(it) }
	}

	private fun convert(descriptor: COpaquePointer, input: ByteArray): ByteArray? {
		if (input.isEmpty()) return input
		return memScoped {
			val capacity = input.size * MAX_BYTES_PER_CHAR
			val output = allocArray<ByteVar>(capacity)
			input.usePinned { pinned ->
				val inPointer = alloc<CPointerVar<ByteVar>> { value = pinned.addressOf(0) }
				val inLeft = alloc<ULongVar> { value = input.size.toULong() }
				val outPointer = alloc<CPointerVar<ByteVar>> { value = output }
				val outLeft = alloc<ULongVar> { value = capacity.toULong() }

				iconv(descriptor, null, null, null, null) // Clears the state a failed conversion leaves.
				val result = iconv(descriptor, inPointer.ptr, inLeft.ptr, outPointer.ptr, outLeft.ptr)
				if (result == ICONV_FAILED) null else output.readBytes(capacity - outLeft.value.toInt())
			}
		}
	}

	companion object {
		private const val UTF_8 = "UTF-8"
		private const val MAX_BYTES_PER_CHAR = 4
		private const val ICONV_FAILED = ULong.MAX_VALUE

		/** Falls back to UTF-8 when [name] is missing or unknown. */
		fun of(name: String?): DictionaryEncoding {
			// Hunspell prefixes the Windows code pages, iconv does not.
			val charset = name?.removePrefix("microsoft-") ?: UTF_8
			if (charset.equals(UTF_8, ignoreCase = true)) return DictionaryEncoding(null, null)

			val encoder = open(to = charset, from = UTF_8)
			val decoder = open(to = UTF_8, from = charset)
			if (encoder == null || decoder == null) {
				log.w("Unknown encoding $charset, using UTF-8")
				DictionaryEncoding(encoder, decoder).close()
				return DictionaryEncoding(null, null)
			}
			return DictionaryEncoding(encoder, decoder)
		}

		private fun open(to: String, from: String): COpaquePointer? =
			iconv_open(to, from).takeIf { it.toLong() != -1L }
	}
}
