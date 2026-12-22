package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One thing kept on the shelf. A picture lives in a file of the app; [file] is its name there. */
@Serializable
data class ShelfItem(
    val id: String,
    val text: String = "",
    val file: String = "",
    val mime: String = "text/plain",
    val created: Long = 0L,
    val pinned: Boolean = false,
) {
    val isImage: Boolean get() = file.isNotEmpty()
}

/** The shelf as a list, newest first. */
object Shelf {
    const val MAX_ITEMS = 50

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ShelfItem.serializer())

    fun encode(items: List<ShelfItem>): String = json.encodeToString(serializer, items)

    fun decode(raw: String?): List<ShelfItem> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())

    /**
     * Puts [item] on top. A text that is already there moves up instead of repeating, and keeps its pin.
     * Above [MAX_ITEMS] the oldest unpinned items fall off.
     */
    fun add(items: List<ShelfItem>, item: ShelfItem): List<ShelfItem> {
        val same = if (item.isImage) null else items.firstOrNull { !it.isImage && it.text == item.text }
        val top = if (same != null) item.copy(pinned = same.pinned) else item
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

    /** What a button acts on: the selected items, or everything when nothing is selected. */
    fun chosen(items: List<ShelfItem>, selected: Set<String>): List<ShelfItem> =
        items.filter { it.id in selected }.ifEmpty { items }

    /** The texts of [items], one block after the other. */
    fun joinedText(items: List<ShelfItem>): String = items.filterNot { it.isImage }.joinToString("\n\n") { it.text }

    /** The type that covers everything in [items], for a share. */
    fun shareMime(items: List<ShelfItem>): String {
        val types = items.map { if (it.isImage) it.mime else "text/plain" }.distinct()
        return when {
            types.size == 1 -> types[0]
            types.isNotEmpty() && types.all { it.startsWith("image/") } -> "image/*"
            else -> "*/*"
        }
    }
}
