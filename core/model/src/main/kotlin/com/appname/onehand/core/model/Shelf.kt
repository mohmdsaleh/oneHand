package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What an item of the shelf is. */
enum class ShelfKind { TEXT, PICTURE, PDF, AUDIO, VIDEO, DOCUMENT }

/**
 * One thing kept on the shelf. A picture or a file lives in the app; [file] is its name there, [name] the name it
 * had where it came from, [source] the app it came from and [group] the folder it is in.
 */
@Serializable
data class ShelfItem(
    val id: String,
    val text: String = "",
    val file: String = "",
    val mime: String = "text/plain",
    val created: Long = 0L,
    val pinned: Boolean = false,
    val name: String = "",
    val source: String = "",
    val group: String = "",
) {
    val isText: Boolean get() = file.isEmpty()
    val isImage: Boolean get() = file.isNotEmpty() && mime.startsWith("image/")

    val kind: ShelfKind
        get() = when {
            file.isEmpty() -> ShelfKind.TEXT
            mime.startsWith("image/") -> ShelfKind.PICTURE
            mime.startsWith("audio/") -> ShelfKind.AUDIO
            mime.startsWith("video/") -> ShelfKind.VIDEO
            mime == "application/pdf" -> ShelfKind.PDF
            else -> ShelfKind.DOCUMENT
        }

    /** What to call it in a list or inside an archive. */
    val title: String get() = if (isText) name.ifBlank { text.trim().lineSequence().firstOrNull().orEmpty().take(60) } else name.ifBlank { file }
}

/** A folder of the shelf with its name and colour. */
@Serializable
data class ShelfFolder(val id: String, val name: String, val color: Long = ShelfFolders.COLORS.first())

object ShelfFolders {
    val COLORS = listOf(0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFF6D4C41)
    const val MAX = 20

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ShelfFolder.serializer())

    fun encode(folders: List<ShelfFolder>): String = json.encodeToString(serializer, folders)

    fun decode(raw: String?): List<ShelfFolder> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
}

enum class ShelfSort { NEWEST, OLDEST, NAME, TYPE, SOURCE }

enum class ShelfFilter { ALL, TEXT, PICTURES, FILES, PINNED }

/** The shelf as a list, newest first. */
object Shelf {
    const val MAX_ITEMS = 100
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ShelfItem.serializer())

    fun encode(items: List<ShelfItem>): String = json.encodeToString(serializer, items)

    fun decode(raw: String?): List<ShelfItem> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())

    /**
     * Puts [item] on top. A text that is already there moves up instead of repeating, and keeps its pin and folder.
     * Above [MAX_ITEMS] the oldest unpinned items fall off.
     */
    fun add(items: List<ShelfItem>, item: ShelfItem): List<ShelfItem> {
        val same = if (!item.isText) null else items.firstOrNull { it.isText && it.text == item.text }
        val top = if (same != null) item.copy(pinned = same.pinned, group = item.group.ifEmpty { same.group }) else item
        val all = listOf(top) + items.filter { it.id != same?.id }
        var extra = all.size - MAX_ITEMS
        if (extra <= 0) return all
        val drop = HashSet<String>()
        for (i in all.asReversed()) {
            if (extra == 0) break
            if (!i.pinned && i.id != top.id) { drop.add(i.id); extra-- }
        }
        return all.filter { it.id !in drop }
    }

    fun togglePin(items: List<ShelfItem>, id: String): List<ShelfItem> = items.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }

    fun move(items: List<ShelfItem>, ids: Set<String>, group: String): List<ShelfItem> =
        items.map { if (it.id in ids) it.copy(group = group) else it }

    /** Gives an item another name. A file keeps its ending, so it still opens with the right app. */
    fun rename(items: List<ShelfItem>, id: String, name: String): List<ShelfItem> = items.map { item ->
        if (item.id != id) item else {
            var clean = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(100)
            val old = item.name.ifBlank { item.file }
            val ending = if (!item.isText && '.' in old) "." + old.substringAfterLast('.') else ""
            if (clean.isNotEmpty() && ending.isNotEmpty() && !clean.endsWith(ending, true)) clean += ending
            item.copy(name = clean)
        }
    }

    /** The ids from [from] to [to] as they are shown, for choosing with Shift. */
    fun range(shown: List<ShelfItem>, from: String?, to: String): Set<String> {
        val b = shown.indexOfFirst { it.id == to }
        if (b < 0) return emptySet()
        val a = shown.indexOfFirst { it.id == from }.takeIf { it >= 0 } ?: b
        return shown.subList(minOf(a, b), maxOf(a, b) + 1).mapTo(HashSet()) { it.id }
    }

    /** Puts removed items back where their age says they belong. */
    fun restore(items: List<ShelfItem>, removed: List<ShelfItem>): List<ShelfItem> =
        (items + removed).distinctBy { it.id }.sortedByDescending { it.created }

    /** Unpinned items older than [days]; nothing when [days] is 0. */
    fun expired(items: List<ShelfItem>, now: Long, days: Int): Set<String> =
        if (days <= 0) emptySet() else items.filter { !it.pinned && now - it.created > days * DAY_MS }.mapTo(HashSet()) { it.id }

    /** What the list shows: one folder (null = all), one filter, a search, sorted; pinned items stay on top. */
    fun view(items: List<ShelfItem>, filter: ShelfFilter, group: String?, query: String, sort: ShelfSort): List<ShelfItem> {
        val q = query.trim()
        val found = items.filter { item ->
            when (filter) {
                ShelfFilter.ALL -> true
                ShelfFilter.TEXT -> item.isText
                ShelfFilter.PICTURES -> item.isImage
                ShelfFilter.FILES -> !item.isText && !item.isImage
                ShelfFilter.PINNED -> item.pinned
            } && (group == null || item.group == group) &&
                (q.isEmpty() || item.text.contains(q, true) || item.name.contains(q, true) || item.source.contains(q, true))
        }
        val sorted = when (sort) {
            ShelfSort.NEWEST -> found.sortedByDescending { it.created }
            ShelfSort.OLDEST -> found.sortedBy { it.created }
            ShelfSort.NAME -> found.sortedBy { it.title.lowercase() }
            ShelfSort.TYPE -> found.sortedWith(compareBy<ShelfItem> { it.kind.ordinal }.thenByDescending { it.created })
            ShelfSort.SOURCE -> found.sortedWith(compareBy<ShelfItem> { it.source.lowercase() }.thenByDescending { it.created })
        }
        return sorted.sortedByDescending { it.pinned }
    }

    /** What a button acts on: the selected items, or everything when nothing is selected. */
    fun chosen(items: List<ShelfItem>, selected: Set<String>): List<ShelfItem> =
        items.filter { it.id in selected }.ifEmpty { items }

    /** The texts of [items], one block after the other. */
    fun joinedText(items: List<ShelfItem>): String = items.filter { it.isText }.joinToString("\n\n") { it.text }

    /** The type that covers everything in [items], for a share. */
    fun shareMime(items: List<ShelfItem>): String {
        val types = items.map { if (it.isText) "text/plain" else it.mime }.distinct()
        return when {
            types.size == 1 -> types[0]
            types.isNotEmpty() && types.all { it.startsWith("image/") } -> "image/*"
            else -> "*/*"
        }
    }

    /** A file name per item for an archive: safe characters, texts as .txt, no two the same. */
    fun entryNames(items: List<ShelfItem>): List<String> {
        val used = HashSet<String>()
        return items.mapIndexed { i, item ->
            val raw = if (item.isText) "text-${i + 1}.txt" else item.name.ifBlank { item.file }
            val clean = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trimStart('.').ifBlank { "file-${i + 1}" }.takeLast(100)
            val dot = clean.lastIndexOf('.')
            val base = if (dot > 0) clean.substring(0, dot) else clean
            val ext = if (dot > 0) clean.substring(dot) else ""
            var name = clean
            var n = 2
            while (!used.add(name.lowercase())) name = "$base ($n)$ext".also { n++ }
            name
        }
    }
}
