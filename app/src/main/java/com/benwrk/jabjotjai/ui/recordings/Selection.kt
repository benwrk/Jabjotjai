package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.ScreenTopBar

/**
 * Selecting items of a list by id, to act on them together, as Main and the bin do
 * (`docs/rules/ui.md`, "Selecting several", decision `0037`). As Material 3 has it, holding an item
 * chooses it and starts selecting, and selecting lasts while anything is chosen: unchoosing the last
 * one ends it, as do the cross, Back and an action.
 */
internal data class Selection(val ids: Set<String> = emptySet()) {

    /** How many of the list's items are chosen, for the checkbox that chooses them all. */
    enum class AllChosen { NONE, SOME, ALL }

    val selecting: Boolean get() = ids.isNotEmpty()

    operator fun contains(id: String): Boolean = id in ids

    /** [id] chosen if it was not and not if it was. */
    fun toggled(id: String): Selection = Selection(if (id in ids) ids - id else ids + id)

    /** Every one of [all] chosen, or, if all were, none, which ends selecting: the select-all checkbox. */
    fun allToggled(all: List<String>): Selection = Selection(if (allChosen(all) == AllChosen.ALL) emptySet() else all.toSet())

    fun allChosen(all: List<String>): AllChosen {
        val chosen = all.count { it in ids }
        return when {
            chosen == 0 -> AllChosen.NONE
            chosen == all.size -> AllChosen.ALL
            else -> AllChosen.SOME
        }
    }

    /**
     * The chosen [items] still in the list, in its order. One gone since it was chosen, restored,
     * moved or deleted elsewhere, is left out rather than acted on again.
     */
    fun <T> chosen(items: List<T>, idOf: (T) -> String): List<T> = items.filter { idOf(it) in ids }

    /**
     * Only those chosen that are still among [all], so the count shown is what an action would act
     * on; if none are left, selecting ends.
     */
    fun within(all: List<String>): Selection = Selection(ids intersect all.toSet())

    companion object {
        /** Keeps a selection across a configuration change, such as turning the device. */
        val SAVER = listSaver<Selection, String>(save = { it.ids.toList() }, restore = { Selection(it.toSet()) })
    }
}

/**
 * A list's top bar while selecting: a cross in place of Back that stops, a checkbox that chooses
 * every item and shows a dash when only some are, how many are chosen, and [actions] for them. Where
 * "3 selected" does not fit whole, as in a window 229 dp wide, it is the count alone, "3", heard as
 * "3 selected" (decision `0135`). With [scrollBehavior], the list's own bar's, it is where that bar was,
 * which stays while selecting (see [com.benwrk.jabjotjai.ui.components.ShowTopBarWhileSelecting]).
 */
@Composable
internal fun SelectingTopBar(
    chosen: Int,
    allChosen: Selection.AllChosen,
    onToggleAll: () -> Unit,
    onStop: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val selectAll = stringResource(R.string.selection_all)
    ScreenTopBar(
        title = pluralStringResource(R.plurals.selection_count, chosen, chosen),
        shortTitle = "$chosen",
        onBack = onStop,
        backIcon = R.drawable.ic_close,
        backDescription = stringResource(R.string.selection_stop),
        beforeTitle = {
            TriStateCheckbox(
                state = when (allChosen) {
                    Selection.AllChosen.NONE -> ToggleableState.Off
                    Selection.AllChosen.SOME -> ToggleableState.Indeterminate
                    Selection.AllChosen.ALL -> ToggleableState.On
                },
                onClick = onToggleAll,
                modifier = Modifier.semantics { contentDescription = selectAll },
            )
        },
        scrollBehavior = scrollBehavior,
        actions = actions,
    )
}
