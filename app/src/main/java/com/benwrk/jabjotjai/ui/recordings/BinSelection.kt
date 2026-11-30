package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.recordings.DeletedRecording

/**
 * Selecting recordings in the bin, by id, to restore or delete permanently together (`docs/rules/ui.md`,
 * "Selecting several"). Selecting starts from the top bar's Select, with nothing chosen yet, or by
 * holding a recording, which chooses it; it lasts until it is ended with the cross, Back or an
 * action, however many are chosen meanwhile.
 */
internal data class BinSelection(val selecting: Boolean = false, val ids: Set<String> = emptySet()) {

    /** How many of the bin's recordings are chosen, for the checkbox that chooses them all. */
    enum class AllChosen { NONE, SOME, ALL }

    operator fun contains(entry: DeletedRecording): Boolean = entry.id in ids

    /** Selecting, with nothing chosen yet: the top bar's Select. */
    fun started(): BinSelection = copy(selecting = true)

    /** Selecting, with [entry] chosen if it was not and not if it was. */
    fun toggled(entry: DeletedRecording): BinSelection = BinSelection(selecting = true, ids = if (entry.id in ids) ids - entry.id else ids + entry.id)

    /** Every recording in [inBin] chosen, or, if all were, none: the select-all checkbox. */
    fun allToggled(inBin: List<DeletedRecording>): BinSelection =
        BinSelection(selecting = true, ids = if (allChosen(inBin) == AllChosen.ALL) emptySet() else inBin.mapTo(mutableSetOf()) { it.id })

    fun allChosen(inBin: List<DeletedRecording>): AllChosen {
        val chosen = inBin.count { it.id in ids }
        return when {
            chosen == 0 -> AllChosen.NONE
            chosen == inBin.size -> AllChosen.ALL
            else -> AllChosen.SOME
        }
    }

    /**
     * The chosen recordings still in [inBin], in its order. One restored, deleted or purged since
     * it was chosen is no longer there, and is left out rather than acted on again.
     */
    fun chosen(inBin: List<DeletedRecording>): List<DeletedRecording> = inBin.filter { it.id in ids }

    /** Only those chosen that are still in [inBin], so the count shown is what an action would act on. */
    fun within(inBin: List<DeletedRecording>): BinSelection = copy(ids = ids intersect inBin.mapTo(mutableSetOf()) { it.id })
}
