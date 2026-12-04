package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.pages.LocalPageShown

/**
 * Shows each of [viewModel]'s notices once, in [snackbar], with Undo or Restore where the notice
 * has one, and does what that action asks. Main and the bin each call it with their own snackbar, and
 * it shows them only on the page the app is on, as the other may be composed beside it.
 */
@Composable
fun ShowNotices(viewModel: RecordingsViewModel, snackbar: SnackbarHostState) {
    if (!LocalPageShown.current) return
    val notice by viewModel.notice.collectAsState()
    // LocalResources, unlike LocalContext's, follows a configuration change such as the language.
    val resources = LocalResources.current
    LaunchedEffect(notice) {
        val shown = notice ?: return@LaunchedEffect
        val (text, action) = when (shown) {
            is Notice.Deleted -> resources.getQuantityString(R.plurals.notice_deleted, shown.deleted.size, shown.deleted.size) to
                resources.getString(R.string.notice_undo)

            is Notice.NothingRecorded -> resources.getString(R.string.notice_nothing_recorded) to resources.getString(R.string.notice_restore)
            is Notice.Restored -> resources.getQuantityString(R.plurals.notice_restored, shown.restored.size, shown.restored.size) to
                resources.getString(R.string.notice_undo)

            is Notice.Failed -> resources.getString(R.string.notice_failed, shown.message) to null
        }
        val result = try {
            snackbar.showSnackbar(text, actionLabel = action, duration = SnackbarDuration.Long)
        } finally {
            // Shown once, however it ends. Leaving the page while it shows cancels this; were it
            // kept, it would come back the next time the page appears, after whatever was done
            // meanwhile, with an Undo that could name a recording already restored.
            viewModel.dismissNotice(shown)
        }
        if (result == SnackbarResult.ActionPerformed) {
            when (shown) {
                is Notice.Deleted -> viewModel.restore(shown.deleted)
                is Notice.NothingRecorded -> viewModel.restore(listOf(shown.deleted))
                is Notice.Restored -> viewModel.undoRestore(shown.restored)
                is Notice.Failed -> Unit
            }
        }
    }
}
