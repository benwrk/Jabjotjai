package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.recordings.DeletedRecording

/**
 * Which recordings in the bin are selected, by id, to be restored or deleted permanently together
 * (`docs/spec.md` 0.10 item 2). The bin is selecting while any is; selecting the last one off, or
 * clearing it, ends that.
 */
internal data class BinSelection(val ids: Set<String> = emptySet()) {

    val selecting: Boolean get() = ids.isNotEmpty()

    operator fun contains(entry: DeletedRecording): Boolean = entry.id in ids

    /** [entry] selected if it was not, and not if it was. */
    fun toggled(entry: DeletedRecording): BinSelection = BinSelection(if (entry.id in ids) ids - entry.id else ids + entry.id)

    /** Every recording in [inBin] selected. */
    fun all(inBin: List<DeletedRecording>): BinSelection = BinSelection(inBin.mapTo(mutableSetOf()) { it.id })

    /**
     * The selected recordings still in [inBin], in its order. One restored, deleted or purged since
     * it was selected is no longer there, and is left out rather than acted on again.
     */
    fun chosen(inBin: List<DeletedRecording>): List<DeletedRecording> = inBin.filter { it.id in ids }

    /** Only those of the selection still in [inBin], so the count shown is what an action would act on. */
    fun within(inBin: List<DeletedRecording>): BinSelection = BinSelection(ids intersect inBin.mapTo(mutableSetOf()) { it.id })
}
