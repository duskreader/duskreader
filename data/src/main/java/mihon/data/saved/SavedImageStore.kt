package mihon.data.saved

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.cash.sqldelight.async.coroutines.awaitAsList
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.Database
import tachiyomi.domain.storage.service.StorageManager
import java.io.File
import java.io.InputStream
import java.util.UUID

/** The files of the images the user saved. They are in the folder the user chose, or in the app's own without one. */
@Inject
@SingleIn(AppScope::class)
class SavedImageStore(
    private val context: Context,
    private val database: Database,
    private val storageManager: StorageManager,
    @AppCoroutineScope scope: CoroutineScope,
) {

    private val appDirectory = File(context.filesDir, "chapter_screenshots")
    private val mutex = Mutex()
    private var directory: UniFile? = null

    private val _files = MutableStateFlow<Map<String, Uri>?>(null)

    /**
     * By name, and null until the folders were read. Only what is really in them is opened or deleted, whatever a
     * restored backup says.
     */
    val files: StateFlow<Map<String, Uri>?> = _files.asStateFlow()

    init {
        storageManager.changes
            .onStart { emit(Unit) }
            .onEach { load() }
            .flowOn(Dispatchers.IO)
            .launchIn(scope)
    }

    /** Returns the name of the new file. */
    suspend fun add(image: InputStream): String = withContext(Dispatchers.IO) {
        val bytes = image.use { it.readBytes() }
        mutex.withLock {
            val newName = getFileName(UUID.randomUUID().toString(), bytes)
            val file = write(storageManager.getImagesDirectory(), newName, bytes)
            val name = file.name!!
            _files.update { it?.plus(name to file.uri) }
            name
        }
    }

    suspend fun delete(name: String) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val file = _files.value?.get(name) ?: return@withLock
                delete(file)
                _files.update { it?.minus(name) }
            }
        }
    }

    private suspend fun load() {
        val (stored, others) = mutex.withLock {
            val previousDirectory = directory
            val newDirectory = storageManager.getImagesDirectory()
            directory = newDirectory
            DiskUtil.createNoMediaFile(newDirectory, context)

            val stored = newDirectory.list()
            val others = previousDirectory.takeIf { it?.uri != newDirectory?.uri }.list() +
                UniFile.fromFile(appDirectory).list()
            _files.value = stored + others
            stored to others
        }
        if (directory == null) return

        val savedNames = database.savedQueries.getScreenshotFileNames().awaitAsList().toSet()
        others.filterKeys { it in savedNames }.forEach { (name, file) ->
            try {
                mutex.withLock { move(name, file, stored) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to move a saved image" }
            }
        }
    }

    private suspend fun move(name: String, file: Uri, stored: Map<String, Uri>) {
        // Deleted while the ones before it were moved
        if (_files.value?.get(name) != file) return
        val bytes = context.contentResolver.openInputStream(file)!!.use { it.readBytes() }
        val newName = getFileName(name, bytes)
        // Left by a move that was cut off, so it can be incomplete
        stored[newName]?.let(::delete)

        val newFile = write(directory, newName, bytes)
        val storedName = newFile.name!!
        database.savedQueries.renameScreenshots(storedName, name)
        _files.update { it?.minus(name)?.plus(storedName to newFile.uri) }
        delete(file)
    }

    private fun write(directory: UniFile?, name: String, bytes: ByteArray): UniFile {
        val file = directory?.createFile(name)
            ?: UniFile.fromFile(File(appDirectory.apply { mkdirs() }, name))!!
        try {
            file.openOutputStream().use { it.write(bytes) }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file
    }

    private fun getFileName(name: String, image: ByteArray): String {
        if ('.' in name) return name
        val type = ImageUtil.findImageType(image.inputStream()) ?: return name
        return "$name.${type.extension}"
    }

    private fun delete(file: Uri) {
        UniFile.fromUri(context, file)?.delete()
    }

    private fun UniFile?.list(): Map<String, Uri> {
        val folder = this?.uri ?: return emptyMap()
        if (!DocumentsContract.isTreeUri(folder)) {
            return listFiles().orEmpty()
                .mapNotNull { file -> file.name?.let { it to file.uri } }
                .toMap()
        }
        // UniFile asks for the name of each file separately, which takes long with thousands of them
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            folder,
            DocumentsContract.getDocumentId(folder),
        )
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        return buildMap {
            context.contentResolver.query(children, columns, null, null, null)?.use {
                while (it.moveToNext()) {
                    val name = it.getString(1) ?: continue
                    put(name, DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0)))
                }
            }
        }
    }
}
