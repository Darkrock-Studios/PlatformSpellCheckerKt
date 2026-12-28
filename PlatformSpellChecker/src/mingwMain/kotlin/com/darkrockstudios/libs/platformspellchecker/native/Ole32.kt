package com.darkrockstudios.libs.platformspellchecker.native

import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.reinterpret
import platform.posix.GUID
import platform.windows.GetProcAddress
import platform.windows.LoadLibraryW

/**
 * The COM runtime, resolved at run time: `platform.windows` does not link ole32, so
 * calling its declarations would force a linker option on every app using this library.
 */
internal object Ole32 {
	private val library = LoadLibraryW("ole32.dll")

	val coIncrementMtaUsage: CPointer<CFunction<(CPointer<COpaquePointerVar>) -> Int>> = symbol("CoIncrementMTAUsage")
	val coCreateInstance: CPointer<CFunction<(CPointer<GUID>, COpaquePointer?, UInt, CPointer<GUID>, CPointer<COpaquePointerVar>) -> Int>> =
		symbol("CoCreateInstance")
	val coTaskMemFree: CPointer<CFunction<(COpaquePointer?) -> Unit>> = symbol("CoTaskMemFree")
	val iidFromString: CPointer<CFunction<(WideString, CPointer<GUID>) -> Int>> = symbol("IIDFromString")

	private fun <T : Function<*>> symbol(name: String): CPointer<CFunction<T>> =
		checkNotNull(GetProcAddress(library, name)) { "ole32.dll does not export $name" }.reinterpret()
}
