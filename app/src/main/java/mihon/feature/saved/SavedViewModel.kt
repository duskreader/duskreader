package mihon.feature.saved

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.saved.interactor.EditChapterMemory
import mihon.domain.saved.interactor.EditCollections
import mihon.domain.saved.interactor.GetCollections
import mihon.domain.saved.interactor.GetSaved
import mihon.domain.saved.interactor.SetBookmark
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.SavedData
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR

/** The bookmarks, notes and screenshots shared by every screen with rows of chapters or scenes. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SavedViewModel(
    @AppCoroutineScope private val appScope: CoroutineScope,
    getSaved: GetSaved,
    getCollections: GetCollections,
    private val setBookmark: SetBookmark,
    private val editChapterMemory: EditChapterMemory,
    private val editCollections: EditCollections,
) : ViewModel(), SavedActions {

    private val dialog = MutableStateFlow<Dialog?>(null)

    val state: StateFlow<State> = combine(
        getSaved.subscribe(),
        getSaved.subscribeBookmarkTypes(),
        getCollections.subscribe(),
        dialog,
        ::State,
    )
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    override fun onBookmarkClick(target: BookmarkTarget, typeIds: Set<Long>) {
        viewModelScope.launch { val _ = setBookmark.toggleLastType(target, typeIds) }
    }

    override fun onBookmarkDoubleClick(target: BookmarkTarget, typeIds: Set<Long>) {
        viewModelScope.launch { val _ = setBookmark.toggleFavorite(target, typeIds) }
    }

    override fun onBookmarkLongClick(target: BookmarkTarget, typeIds: Set<Long>) {
        dialog.value = Dialog.BookmarkTypes(target, typeIds)
    }

    override fun onOpen(item: SavedItem) {
        dialog.value = Dialog.Memory(item)
    }

    fun toggleType(dialogState: Dialog.BookmarkTypes, typeId: Long) {
        viewModelScope.launch {
            val typeIds = setBookmark.toggleType(dialogState.target, dialogState.typeIds, typeId)
            val _ = dialog.compareAndSet(dialogState, dialogState.copy(typeIds = typeIds))
        }
    }

    fun createType(name: String) {
        viewModelScope.launch { setBookmark.createType(name.trim()) }
    }

    fun deleteType(typeId: Long) {
        viewModelScope.launch { setBookmark.deleteType(typeId) }
    }

    fun toggleCollection(dialogState: Dialog.BookmarkTypes, collectionId: Long) {
        val collection = state.value.collections.find { it.id == collectionId } ?: return
        viewModelScope.launch {
            if (dialogState.target in collection.targets) {
                editCollections.remove(collectionId, dialogState.target)
            } else {
                addToCollection(dialogState, collectionId)
            }
        }
    }

    fun createCollection(dialogState: Dialog.BookmarkTypes, name: String) {
        viewModelScope.launch { addToCollection(dialogState, editCollections.create(name)) }
    }

    private suspend fun addToCollection(dialogState: Dialog.BookmarkTypes, collectionId: Long) {
        val typeIds = editCollections.add(collectionId, dialogState.target, dialogState.typeIds)
        val _ = dialog.compareAndSet(dialogState, dialogState.copy(typeIds = typeIds))
    }

    fun setNote(mangaId: Long, chapterNumber: Double, text: String) {
        // The last change is saved while the sheet closes, which can be together with the screen
        appScope.launch { editChapterMemory.setNote(mangaId, chapterNumber, text) }
    }

    fun addScreenshots(context: Context, mangaId: Long, chapterNumber: Double, uris: List<Uri>) {
        appScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    uris.forEach { uri ->
                        context.contentResolver.openInputStream(uri)!!.use {
                            val _ = editChapterMemory.addScreenshot(mangaId, chapterNumber, it)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                withContext(Dispatchers.Main) { context.toast(MR.strings.saved_add_image_error) }
            }
        }
    }

    fun deleteScreenshot(screenshot: ChapterScreenshot) {
        appScope.launch { editChapterMemory.deleteScreenshot(screenshot) }
    }

    fun dismissDialog() {
        dialog.value = null
    }

    @Immutable
    data class State(
        val saved: Map<Long, SavedData> = emptyMap(),
        val types: List<BookmarkType> = emptyList(),
        val collections: List<BookmarkCollection> = emptyList(),
        val dialog: Dialog? = null,
    )

    sealed interface Dialog {
        data class Memory(val item: SavedItem) : Dialog
        data class BookmarkTypes(val target: BookmarkTarget, val typeIds: Set<Long>) : Dialog
    }
}
