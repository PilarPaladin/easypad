package io.github.pilarpaladin.easypad.storage

import io.github.pilarpaladin.easypad.data.ProfileValidator
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GamepadLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

@Serializable
data class LayoutStoreFile(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val layouts: List<GamepadLayout> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class LayoutExportPayload(
    val schemaVersion: Int = LayoutStoreFile.CURRENT_SCHEMA_VERSION,
    val layout: GamepadLayout
)

object LayoutJsonCodec {
    private const val MAX_IMPORT_CHARS = 2 * 1024 * 1024 // 2 MB safety ceiling

    val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    fun encodeStore(layouts: List<GamepadLayout>): String =
        json.encodeToString(LayoutStoreFile(layouts = layouts))

    fun decodeStore(raw: String): Result<List<GamepadLayout>> = runCatching {
        val parsed = json.decodeFromString<LayoutStoreFile>(raw)
        parsed.layouts.map { sanitizeUserLayout(it) }
    }

    fun encodeExport(layout: GamepadLayout): String =
        json.encodeToString(LayoutExportPayload(layout = sanitizeUserLayout(layout)))

    fun decodeExport(raw: String): Result<GamepadLayout> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Import file is empty." }
        require(trimmed.length <= MAX_IMPORT_CHARS) { "Import file exceeds 2 MB size limit." }
        // Support importing either a wrapped LayoutExportPayload or a direct GamepadLayout JSON
        val parsed = runCatching {
            json.decodeFromString<LayoutExportPayload>(trimmed).layout
        }.getOrElse {
            json.decodeFromString<GamepadLayout>(trimmed)
        }
        sanitizeUserLayout(parsed)
    }

    fun sanitizeUserLayout(layout: GamepadLayout): GamepadLayout =
        ProfileValidator.sanitizeLayout(layout)
}

/**
 * Optimistic draft + single-threaded sequential disk writer for user layouts.
 * - Never overwrites a corrupt layouts.json file on load (non-destructive fallback to empty list).
 * - Built-in presets are strictly read-only.
 */
class LayoutRepository(
    private val storageFile: File,
    private val ioScope: CoroutineScope? = null
) {
    private val writerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "EasyPad-LayoutWriter").apply { isDaemon = true }
    }
    private val writerDispatcher = writerExecutor.asCoroutineDispatcher()

    private val _userLayouts = MutableStateFlow<List<GamepadLayout>>(emptyList())
    val userLayouts: StateFlow<List<GamepadLayout>> = _userLayouts.asStateFlow()

    private val _corruptFileNotice = MutableStateFlow<String?>(null)
    val corruptFileNotice: StateFlow<String?> = _corruptFileNotice.asStateFlow()

    @Volatile
    var corruptFileDetected: Boolean = false
        private set

    val corruptBackupFile: File
        get() = File(storageFile.parentFile, "${storageFile.nameWithoutExtension}.corrupt.bak")

    init {
        loadFromDisk()
    }

    fun dismissCorruptNotice() {
        _corruptFileNotice.value = null
    }

    fun loadFromDisk() {
        if (!storageFile.exists()) {
            _userLayouts.value = emptyList()
            corruptFileDetected = false
            _corruptFileNotice.value = null
            return
        }
        val raw = runCatching { storageFile.readText() }.getOrNull()
        if (raw == null) {
            corruptFileDetected = true
            _corruptFileNotice.value =
                "Saved layouts could not be read. A backup (${corruptBackupFile.name}) will be saved before writing new layouts."
            _userLayouts.value = emptyList()
            return
        }
        val decoded = LayoutJsonCodec.decodeStore(raw)
        if (decoded.isSuccess) {
            corruptFileDetected = false
            _corruptFileNotice.value = null
            _userLayouts.value = decoded.getOrThrow()
        } else {
            // Non-destructive: report empty library without overwriting corrupt file
            corruptFileDetected = true
            _corruptFileNotice.value =
                "Saved layouts file was corrupt. A backup (${corruptBackupFile.name}) will be saved before writing new layouts."
            _userLayouts.value = emptyList()
        }
    }

    fun findById(id: String): GamepadLayout? {
        BuiltInPresets.ALL.firstOrNull { it.id == id }?.let { return it }
        return _userLayouts.value.firstOrNull { it.id == id }
    }

    fun createBlankLayout(name: String = "Blank Layout"): GamepadLayout {
        val created = GamepadLayout(
            id = "user_${UUID.randomUUID()}",
            name = name,
            isBuiltIn = false,
            controls = emptyList()
        )
        upsertUserLayout(created)
        return created
    }

    fun duplicateLayout(source: GamepadLayout): GamepadLayout {
        val existingNames = _userLayouts.value.map { it.name } + BuiltInPresets.ALL.map { it.name }
        val copyName = nextDuplicateName(source.name, existingNames)
        val copy = source.copy(
            id = "user_${UUID.randomUUID()}",
            name = copyName,
            isBuiltIn = false,
            opacity = source.clampedOpacity()
        )
        upsertUserLayout(copy)
        return copy
    }

    fun renameUserLayout(layoutId: String, newName: String): GamepadLayout? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return null
        val target = _userLayouts.value.firstOrNull { it.id == layoutId } ?: return null
        val updated = target.copy(name = trimmed)
        return if (upsertUserLayout(updated)) updated else null
    }

    fun upsertUserLayout(layout: GamepadLayout): Boolean {
        if (layout.isBuiltIn || BuiltInPresets.ALL.any { it.id == layout.id }) {
            return false // Built-in presets are strictly read-only
        }
        val sanitized = LayoutJsonCodec.sanitizeUserLayout(layout)
        val current = _userLayouts.value
        val existingIdx = current.indexOfFirst { it.id == sanitized.id }
        val updated = if (existingIdx >= 0) {
            current.toMutableList().also { it[existingIdx] = sanitized }
        } else {
            current + sanitized
        }
        _userLayouts.value = updated
        persistSequentially(updated)
        return true
    }

    fun deleteUserLayout(layoutId: String): Boolean {
        if (BuiltInPresets.ALL.any { it.id == layoutId }) return false
        val current = _userLayouts.value
        val updated = current.filterNot { it.id == layoutId }
        if (updated.size == current.size) return false
        _userLayouts.value = updated
        persistSequentially(updated)
        return true
    }

    fun importLayoutJson(rawJson: String): Result<GamepadLayout> {
        return LayoutJsonCodec.decodeExport(rawJson).map { imported ->
            val unique = imported.copy(
                id = "user_${UUID.randomUUID()}",
                isBuiltIn = false
            )
            upsertUserLayout(unique)
            unique
        }
    }

    fun exportLayoutJson(layout: GamepadLayout): String =
        LayoutJsonCodec.encodeExport(layout)

    private fun persistSequentially(snapshot: List<GamepadLayout>) {
        val writeAction = {
            try {
                storageFile.parentFile?.mkdirs()
                if (corruptFileDetected && storageFile.exists()) {
                    try {
                        storageFile.copyTo(corruptBackupFile, overwrite = true)
                        _corruptFileNotice.value =
                            "Corrupt layouts file was backed up to ${corruptBackupFile.name}."
                    } catch (_: Throwable) {
                    }
                }
                val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
                tmp.writeText(LayoutJsonCodec.encodeStore(snapshot))
                if (!tmp.renameTo(storageFile)) {
                    storageFile.writeText(tmp.readText())
                    tmp.delete()
                }
                corruptFileDetected = false
            } catch (_: Throwable) {
            }
        }
        if (ioScope != null) {
            ioScope.launch(writerDispatcher) { writeAction() }
        } else {
            writerExecutor.execute(writeAction)
        }
    }

    fun flushForTests() {
        writerExecutor.submit {}.get()
    }

    fun close() {
        writerExecutor.shutdown()
    }

    companion object {
        private val COPY_SUFFIX_REGEX = Regex("""\s+Copy(?:\s+\d+)?$""", RegexOption.IGNORE_CASE)

        /**
         * Generates clean auto-numbered duplicate names:
         * "Xbox" -> "Xbox Copy" -> "Xbox Copy 2" -> "Xbox Copy 3", etc.
         */
        fun nextDuplicateName(sourceName: String, existingNames: Collection<String>): String {
            val base = sourceName.trim().replace(COPY_SUFFIX_REGEX, "").ifEmpty { "Layout" }
            val existingLower = existingNames.mapTo(HashSet()) { it.trim().lowercase() }
            val firstCandidate = "$base Copy"
            if (firstCandidate.lowercase() !in existingLower) return firstCandidate
            var n = 2
            while ("$base Copy $n".lowercase() in existingLower) {
                n++
            }
            return "$base Copy $n"
        }
    }
}
