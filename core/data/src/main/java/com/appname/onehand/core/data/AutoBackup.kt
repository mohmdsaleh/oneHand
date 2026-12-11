package com.appname.onehand.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.appname.onehand.core.data.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one backup file ([FILE]) up to date in a folder the user chose. Point a sync app
 * (Syncthing, Drive, Dropbox …) at that folder and the settings follow you to another phone:
 * there, choose the same folder and tap Restore.
 */
@Singleton
class AutoBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val backup: BackupManager,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val _folder = MutableStateFlow(prefs.getString(KEY, null))

    /** The chosen folder (a tree URI), or null when automatic backup is off. */
    val folder: StateFlow<String?> = _folder.asStateFlow()

    private val _lastResult = MutableStateFlow<Boolean?>(null)

    /** Whether the latest write worked; null before the first one. */
    val lastResult: StateFlow<Boolean?> = _lastResult.asStateFlow()

    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            repository.loaded.first { it }
            // Skip the value read at start-up; only real changes are written.
            repository.settings.map { SettingsJson.encode(it) }.distinctUntilChanged().drop(1).debounce(WRITE_DELAY_MS).collect {
                if (_folder.value != null) write()
            }
        }
    }

    /** Sets the folder ([uri] from the folder picker) or turns the feature off with null. */
    fun setFolder(uri: Uri?) {
        val old = _folder.value
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
        if (old != null && old != uri.toString()) {
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        prefs.edit().apply { if (uri == null) remove(KEY) else putString(KEY, uri.toString()) }.apply()
        _folder.value = uri?.toString()
        if (uri != null) scope.launch { write() }
    }

    suspend fun write(): Boolean = withContext(Dispatchers.IO) {
        val ok = runCatching {
            val tree = Uri.parse(_folder.value ?: return@runCatching false)
            val doc = findFile(tree) ?: createFile(tree) ?: error("Cannot create the backup file")
            backup.export(doc).getOrThrow()
            true
        }.onFailure { AppLog.log("AutoBackup", "Failed: ${it.message}") }.getOrDefault(false)
        _lastResult.value = ok
        ok
    }

    /** Reads the backup file from the chosen folder and restores it. */
    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val tree = Uri.parse(_folder.value ?: return@runCatching false)
            val doc = findFile(tree) ?: return@runCatching false
            backup.import(doc).isSuccess
        }.getOrDefault(false)
    }

    private fun treeDocument(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun findFile(tree: Uri): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == FILE) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        return null
    }

    private fun createFile(tree: Uri): Uri? =
        DocumentsContract.createDocument(context.contentResolver, treeDocument(tree), "application/json", FILE)

    companion object {
        const val FILE = "onehandpro-backup.json"
        private const val KEY = "folder"
        private const val WRITE_DELAY_MS = 5_000L
    }
}
