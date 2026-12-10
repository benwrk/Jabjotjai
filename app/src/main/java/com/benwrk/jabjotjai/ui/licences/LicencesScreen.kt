package com.benwrk.jabjotjai.ui.licences

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** The third-party notices the release carries (decision `0015`), packaged into the app from the same file. */
@Composable
fun LicencesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    val notices by produceState<Notices?>(null) { value = withContext(Dispatchers.IO) { readNotices(context) } }
    // Where the window's height is compact, the top bar scrolls away with the notices.
    val topBarScroll = rememberPageTopBarScroll()
    Column(modifier.fillMaxSize().topBarScroll(topBarScroll)) {
        ScreenTopBar(
            title = stringResource(R.string.licences_title),
            onBack = onBack,
            shortTitle = stringResource(R.string.licences_title_short),
            scrollBehavior = topBarScroll,
        )
        when (val read = notices) {
            null -> Unit

            is Notices.Unreadable -> Text(
                stringResource(R.string.licences_unreadable, read.message),
                color = MaterialTheme.clinicalColors.warning,
                modifier = Modifier.padding(horizontal = spacing.large),
            )

            is Notices.Read -> LazyColumn(
                contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                items(read.parts) { NoticeText(it) }
            }
        }
    }
}

@Composable
private fun NoticeText(part: NoticePart) {
    val typography = MaterialTheme.typography
    val spacing = MaterialTheme.spacing
    when (part) {
        is NoticePart.Heading -> Text(
            part.text,
            style = if (part.level == 2) typography.titleMedium else typography.titleSmall,
            modifier = Modifier.padding(top = spacing.large).semantics { heading() },
        )

        is NoticePart.Paragraph -> Text(part.text, style = typography.bodyMedium)

        is NoticePart.Item -> Text(part.text, style = typography.bodySmall)

        is NoticePart.Licence -> Text(part.text, style = typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private sealed interface Notices {
    class Read(val parts: List<NoticePart>) : Notices

    /** Said on the screen: an exception here would end the app's process, and with it a running recording. */
    class Unreadable(val message: String) : Notices
}

private fun readNotices(context: Context): Notices = try {
    Notices.Read(noticeParts(context.assets.open(NOTICES).bufferedReader().use { it.readText() }))
} catch (e: IOException) {
    Notices.Unreadable(e.message ?: e.toString())
}

/** The root's `THIRD_PARTY_NOTICES.md`, which the build adds to the app's assets (`app/build.gradle.kts`). */
private const val NOTICES = "THIRD_PARTY_NOTICES.md"
