package com.darkrockstudios.libs.platformspellchecker.native

import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.posix.GUID
import platform.windows.CLSCTX_INPROC_SERVER
import platform.windows.S_OK

/*
 * Bindings for the COM interfaces of the Windows SDK's spellcheck.h, which the MinGW toolchain
 * bundled with Kotlin/Native lacks. Methods are called by their index in the vtable, where 0 to 2
 * are IUnknown's.
 */

internal typealias WideString = CPointer<UShortVar>
private typealias GetInt = (COpaquePointer, CPointer<UIntVar>) -> Int
private typealias GetPointer = (COpaquePointer, CPointer<COpaquePointerVar>) -> Int
private typealias TakeString = (COpaquePointer, WideString) -> Int
private typealias StringToPointer = (COpaquePointer, WideString, CPointer<COpaquePointerVar>) -> Int

internal class ComException(result: Int) : Exception("HRESULT 0x${result.toUInt().toString(16)}")

internal abstract class ComObject(protected val self: COpaquePointer) : AutoCloseable {
	override fun close() {
		method<(COpaquePointer) -> UInt>(2)(self)
	}

	protected fun <T : Function<*>> method(index: Int): CPointer<CFunction<T>> {
		val vtable = self.reinterpret<CPointerVar<COpaquePointerVar>>().pointed.value!!
		return vtable[index]!!.reinterpret()
	}

	protected fun getInt(index: Int): Int = memScoped {
		val out = alloc<UIntVar>()
		succeed(method<GetInt>(index)(self, out.ptr))
		out.value.toInt()
	}

	protected fun getPointer(index: Int): COpaquePointer? = memScoped {
		val out = alloc<COpaquePointerVar>()
		succeed(method<GetPointer>(index)(self, out.ptr))
		out.value
	}

	protected fun takeString(index: Int, argument: String): Unit = memScoped {
		succeed(method<TakeString>(index)(self, argument.wcstr.ptr))
	}

	protected fun stringToPointer(index: Int, argument: String): COpaquePointer? = memScoped {
		val out = alloc<COpaquePointerVar>()
		succeed(method<StringToPointer>(index)(self, argument.wcstr.ptr, out.ptr))
		out.value
	}
}

private fun succeed(result: Int) {
	if (result < 0) throw ComException(result)
}

/** Reads a string the callee allocated, and frees it. */
private fun WideString.take(): String = toKStringFromUtf16().also { Ole32.coTaskMemFree(this) }

internal class SpellCheckerFactory private constructor(self: COpaquePointer) : ComObject(self) {
	fun supportedLanguages(): List<String> = getPointer(3)?.let { EnumString(it).use(EnumString::toList) }.orEmpty()

	fun isSupported(languageTag: String): Boolean = memScoped {
		val supported = alloc<IntVar>()
		val isSupported = method<(COpaquePointer, WideString, CPointer<IntVar>) -> Int>(4)
		succeed(isSupported(self, languageTag.wcstr.ptr, supported.ptr))
		supported.value != 0
	}

	fun createSpellChecker(languageTag: String): SpellChecker? = stringToPointer(5, languageTag)?.let(::SpellChecker)

	companion object {
		private const val CLSID = "{7AB36653-1796-484B-BDFA-E74F1DB7C1DC}"
		private const val IID = "{8E018A9D-2415-4677-BF08-794EA61F94BB}"

		/** Must be called on a thread that has not initialized COM as single threaded. */
		fun create(): SpellCheckerFactory = memScoped {
			val out = alloc<COpaquePointerVar>()
			// Keeps a multithreaded apartment alive for the process, which every thread that has not
			// initialized COM itself belongs to. The cookie would only be needed to release it.
			succeed(Ole32.coIncrementMtaUsage(out.ptr))
			succeed(
				Ole32.coCreateInstance(guid(CLSID).ptr, null, CLSCTX_INPROC_SERVER.toUInt(), guid(IID).ptr, out.ptr)
			)
			SpellCheckerFactory(out.value!!)
		}

		private fun MemScope.guid(text: String): GUID =
			alloc<GUID>().also { succeed(Ole32.iidFromString(text.wcstr.ptr, it.ptr)) }
	}
}

internal class SpellChecker(self: COpaquePointer) : ComObject(self) {
	fun check(text: String): List<SpellingError> =
		stringToPointer(4, text)?.let { EnumSpellingError(it).use(EnumSpellingError::toList) }.orEmpty()

	fun suggest(word: String): List<String> =
		stringToPointer(5, word)?.let { EnumString(it).use(EnumString::toList) }.orEmpty()

	fun add(word: String) = takeString(6, word)

	fun ignore(word: String) = takeString(7, word)
}

private class EnumSpellingError(self: COpaquePointer) : ComObject(self) {
	// The last call succeeds with S_FALSE and no object.
	fun toList(): List<SpellingError> =
		generateSequence { getPointer(3)?.let { ComSpellingError(it).use(ComSpellingError::read) } }.toList()
}

private class ComSpellingError(self: COpaquePointer) : ComObject(self) {
	fun read() = SpellingError(
		startIndex = getInt(3),
		length = getInt(4),
		// CORRECTIVE_ACTION declares its values in the same order.
		correctiveAction = CorrectiveAction.entries[getInt(5)],
		replacement = getPointer(6)?.reinterpret<UShortVar>()?.take()?.ifEmpty { null },
	)
}

private class EnumString(self: COpaquePointer) : ComObject(self) {
	fun toList(): List<String> = generateSequence(::next).toList()

	private fun next(): String? = memScoped {
		val out = alloc<CPointerVar<UShortVar>>()
		val next = method<(COpaquePointer, UInt, CPointer<CPointerVar<UShortVar>>, CPointer<UIntVar>?) -> Int>(3)
		if (next(self, 1u, out.ptr, null) == S_OK) out.value?.take() else null
	}
}
