package mihon.feature.saved

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.components.BookmarkTypesDialog
import mihon.feature.saved.components.MemorySheet

/** The dialogs that [SavedActions] opens. */
@Composable
fun SavedDialogs(
    viewModel: SavedViewModel,
    state: SavedViewModel.State,
    onOpenChapter: (mangaId: Long, chapterId: Long) -> Unit,
) {
    // The images are still copied when the screen closes, so it must outlive the activity
    val context = LocalContext.current.applicationContext
    when (val dialog = state.dialog) {
        null -> {}
        is SavedViewModel.Dialog.Memory -> {
            val item = dialog.item
            val mangaId = item.target.mangaId
            MemorySheet(
                item = item,
                data = state.saved[mangaId] ?: SavedData(),
                onAddScreenshots = { chapterNumber, uris ->
                    viewModel.addScreenshots(context, mangaId, chapterNumber, uris)
                },
                onDeleteScreenshot = viewModel::deleteScreenshot,
                onNoteChange = { chapterNumber, text -> viewModel.setNote(mangaId, chapterNumber, text) },
                onOpenChapterClick = item.chapterId?.let { chapterId ->
                    {
                        viewModel.dismissDialog()
                        onOpenChapter(mangaId, chapterId)
                    }
                },
                onDismissRequest = viewModel::dismissDialog,
            )
        }
        is SavedViewModel.Dialog.BookmarkTypes -> {
            BookmarkTypesDialog(
                types = state.types,
                selectedIds = dialog.typeIds,
                onToggle = { viewModel.toggleType(dialog, it) },
                onCreate = viewModel::createType,
                onDelete = viewModel::deleteType,
                collections = state.collections,
                selectedCollectionIds = state.collections
                    .filter { dialog.target in it.targets }
                    .mapTo(mutableSetOf()) { it.id },
                onToggleCollection = { viewModel.toggleCollection(dialog, it) },
                onCreateCollection = { viewModel.createCollection(dialog, it) },
                onDismissRequest = viewModel::dismissDialog,
            )
        }
    }
}
