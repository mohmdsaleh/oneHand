package com.appname.onehand.core.overlay

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Lets the app that receives a share or a drop read one file, and lets the camera write the photo it was
 * asked for. Not exported: only apps that were handed an address can use it.
 */
class ShelfProvider : ContentProvider() {
    private fun fileOf(uri: Uri): File? {
        val name = uri.lastPathSegment ?: return null
        val ctx = context ?: return null
        val f = if (uri.pathSegments.size == 2 && uri.pathSegments[0] == "snip") {
            File(SnipImages.dir(ctx), File(name).name)
        } else {
            ShelfStore.file(ctx, name)
        }
        return f.takeIf { it.name == name && it.isFile && name != "index.json" }
    }

    override fun onCreate() = true

    override fun getType(uri: Uri): String {
        val f = fileOf(uri) ?: return "application/octet-stream"
        val ctx = context
        // What the shelf recorded when the file came in is more reliable than the extension.
        if (ctx != null && uri.pathSegments.firstOrNull() != "snip") {
            ShelfStore.load(ctx)
            ShelfStore.items.value.firstOrNull { it.file == f.name }?.let { return it.mime }
        }
        return when (f.extension) {
            "jpg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "png" -> "image/png"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = fileOf(uri) ?: throw FileNotFoundException(uri.toString())
        val photo = uri.pathSegments.firstOrNull() == "snip" && f.name.startsWith("photo-")
        if (mode != "r" && !photo) throw SecurityException("read only")
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val f = fileOf(uri) ?: return null
        val columns = projection?.toList() ?: listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val shown = context?.let { ctx -> ShelfStore.load(ctx); ShelfStore.items.value.firstOrNull { it.file == f.name }?.name }
        val cursor = MatrixCursor(columns.toTypedArray())
        cursor.addRow(columns.map { if (it == OpenableColumns.DISPLAY_NAME) shown?.ifBlank { null } ?: f.name else if (it == OpenableColumns.SIZE) f.length() else null }.toTypedArray())
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
