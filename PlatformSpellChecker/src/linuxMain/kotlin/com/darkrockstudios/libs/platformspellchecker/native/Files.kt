package com.darkrockstudios.libs.platformspellchecker.native

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.pointed
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.linux.LOCK_EX
import platform.linux.flock
import platform.posix.EEXIST
import platform.posix.FILE
import platform.posix.O_CLOEXEC
import platform.posix.O_RDONLY
import platform.posix.R_OK
import platform.posix.access
import platform.posix.close
import platform.posix.closedir
import platform.posix.errno
import platform.posix.fclose
import platform.posix.ferror
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fwrite
import platform.posix.getenv
import platform.posix.getpwuid
import platform.posix.getuid
import platform.posix.mkdir
import platform.posix.open
import platform.posix.opendir
import platform.posix.readdir
import platform.posix.rename
import platform.posix.strerror

internal class FileException(action: String, path: String) :
	Exception("$action $path: ${strerror(errno)?.toKString()}")

internal fun environment(name: String): String? = getenv(name)?.toKString()?.takeIf { it.isNotBlank() }

internal fun homeDirectory(): String =
	environment("HOME") ?: getpwuid(getuid())?.pointed?.pw_dir?.toKString() ?: "."

internal fun isReadable(path: String): Boolean = access(path, R_OK) == 0

/** File names in [directory], sorted; empty if it can't be read. */
internal fun listDirectory(directory: String): List<String> {
	val handle = opendir(directory) ?: return emptyList()
	try {
		return generateSequence { readdir(handle)?.pointed?.d_name?.toKString() }.sorted().toList()
	} finally {
		closedir(handle)
	}
}

internal fun createDirectories(path: String) {
	val parent = path.substringBeforeLast('/', missingDelimiterValue = "")
	if (parent.isNotEmpty() && !isReadable(parent)) createDirectories(parent)
	if (mkdir(path, 0x1FFu /* 0777, narrowed by the umask */) != 0 && errno != EEXIST) {
		throw FileException("Can't create", path)
	}
}

internal fun readLines(path: String): List<String> {
	val file = openFile(path, "r")
	try {
		val chunk = ByteArray(8192)
		var bytes = ByteArray(0)
		chunk.usePinned { pinned ->
			while (true) {
				val count = fread(pinned.addressOf(0), 1u, chunk.size.convert(), file).toInt()
				if (count == 0) break
				bytes += chunk.copyOf(count)
			}
		}
		if (ferror(file) != 0) throw FileException("Can't read", path)
		return bytes.decodeToString().lines()
	} finally {
		fclose(file)
	}
}

internal fun appendText(path: String, text: String) = write(path, "a", text)

/** Replaces the content of [path] atomically, so a crash can't leave it truncated. */
internal fun replaceText(path: String, text: String) {
	val temporary = "$path.tmp"
	write(temporary, "w", text)
	if (rename(temporary, path) != 0) throw FileException("Can't replace", path)
}

/**
 * Runs [block] while holding an advisory lock on [directory], which excludes other checkers in
 * this and other processes that take it.
 */
internal inline fun <T> withDirectoryLock(directory: String, block: () -> T): T {
	val descriptor = open(directory, O_RDONLY or O_CLOEXEC)
	if (descriptor < 0) throw FileException("Can't open", directory)
	try {
		if (flock(descriptor, LOCK_EX) != 0) throw FileException("Can't lock", directory)
		return block()
	} finally {
		close(descriptor)
	}
}

private fun write(path: String, mode: String, text: String) {
	val bytes = text.encodeToByteArray()
	val file = openFile(path, mode)
	val written = if (bytes.isEmpty()) 0 else bytes.usePinned {
		fwrite(it.addressOf(0), 1u, bytes.size.convert(), file).toInt()
	}
	// Buffered output can fail as late as the close.
	val closed = fclose(file) == 0
	if (written != bytes.size || !closed) throw FileException("Can't write", path)
}

private fun openFile(path: String, mode: String): CPointer<FILE> =
	fopen(path, mode) ?: throw FileException("Can't open", path)
