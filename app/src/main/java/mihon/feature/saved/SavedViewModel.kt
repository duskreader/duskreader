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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.privacy.interactor.GetHiddenManga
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
    getHiddenManga: GetHiddenManga,
    private val setBookmark: SetBookmark,
    private val editChapterMemory: EditChapterMemory,
    private val editCollections: EditCollections,
) : ViewModel(), SavedActions {

    private val dialog = MutableStateFlow<Dialog?>(null)
    private val typeChanges = Mutex()

    val state: StateFlow<State> = combine(
        getSaved.subscribe(),
        getSaved.subscribeBookmarkTypes(),
        getCollections.subscribe(),
        getHiddenManga.subscribe(),
        dialog,
    ) { saved, types, collections, hiddenIds, dialog ->
        // Locking private categories hides what is open from them too
        val isHidden = dialog is Dialog.Memory && dialog.item.target.mangaId in hiddenIds
        State(saved, types, collections, dialog.takeUnless { isHidden })
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    override fun onBookmarkClick(target: BookmarkTarget, typeIds: Set<Long>) {
        viewModelScope.launch { val _ = setBookmark.toggleLastType(target, typeIds) }
    }

    override fun onBookmarkDoubleClick(target: BookmarkTarget, typeIds: Set<Long>) {
        viewModelScope.launch { val _ = setBookmark.toggleFavorite(target, typeIds) }
    }

    override fun onBookmarkLongClick(target: BookmarkTarget, typeIds: Set<Long>) {
        dialog.value = Dialog.BookmarkTypes(mapOf(target to typeIds))
    }

    override fun onOpen(item: SavedItem) {
        dialog.value = Dialog.Memory(item)
    }

    /** Changes the types and collections of several bookmarks at once. */
    fun editBookmarks(items: List<SavedItem>) {
        dialog.value = Dialog.BookmarkTypes(items.associate { it.target to it.typeIds })
    }

    fun removeBookmarks(items: List<SavedItem>) {
        viewModelScope.launch { setBookmark.remove(items.map { it.target }) }
    }

    fun toggleType(dialogState: Dialog.BookmarkTypes, typeId: Long) {
        val isRemoved = typeId in dialogState.typeIds
        val targets = dialogState.targets.mapValues { (_, typeIds) ->
            if (isRemoved) typeIds - typeId else typeIds + typeId
        }
        // Before it is saved, so that the next change builds on this one
        if (!dialog.compareAndSet(dialogState, Dialog.BookmarkTypes(targets))) return
        viewModelScope.launch {
            typeChanges.withLock {
                dialogState.targets
                    .filterValues { typeIds -> (typeId in typeIds) == isRemoved }
                    .forEach { (target, typeIds) -> val _ = setBookmark.toggleType(target, typeIds, typeId) }
            }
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
            if (dialogState.isIn(collection)) {
                dialogState.targets.keys.forEach { editCollections.remove(collectionId, it) }
            } else {
                addToCollection(dialogState, collectionId, excluded = collection.targets)
            }
        }
    }

    fun createCollection(dialogState: Dialog.BookmarkTypes, name: String) {
        viewModelScope.launch { addToCollection(dialogState, editCollections.create(name)) }
    }

    private suspend fun addToCollection(
        dialogState: Dialog.BookmarkTypes,
        collectionId: Long,
        excluded: List<BookmarkTarget> = emptyList(),
    ) {
        val targets = dialogState.targets.mapValues { (target, typeIds) ->
            if (target in excluded) typeIds else editCollections.add(collectionId, target, typeIds)
        }
        val _ = dialog.compareAndSet(dialogState, Dialog.BookmarkTypes(targets))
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

        /** @param targets the bookmarks that are changed, with the types they have now. */
        data class BookmarkTypes(val targets: Map<BookmarkTarget, Set<Long>>) : Dialog {
            /** The types that all of them have. */
            val typeIds: Set<Long> = targets.values.reduce { common, typeIds -> common intersect typeIds }

            fun isIn(collection: BookmarkCollection): Boolean = collection.targets.containsAll(targets.keys)
        }
    }
}
