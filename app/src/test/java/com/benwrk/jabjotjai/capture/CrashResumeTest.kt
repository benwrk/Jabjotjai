package com.benwrk.jabjotjai.capture

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A crash or an ANR resumes by itself once, and not straight after another (decision `0139`), as told
 * from the ending note of the segment the stopped one continues. It used to be offered every time, so a
 * crash of a screen at night left the recording stopped until morning.
 */
class CrashResumeTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** A segment [id] continuing [continues], ended as [exitCode] says in its note, or by its own `end` record for [endReason]. */
    private fun segment(id: String, continues: String?, exitCode: Int? = null, endReason: String? = null): File {
        val file = File(folder.root, id + RawFiles.SUFFIX)
        val records = listOfNotNull<RawRecord>(
            Samples.header.copy(segment = id, start = Stamp(1_000, 1), continues = continues),
            Samples.ecg,
            endReason?.let { EndRecord(wallMs = 2_000, monoNs = 2, reason = it) },
        )
        file.writeText(records.joinToString("") { RawCodec.encode(it) + "\n" })
        if (exitCode != null) {
            val note = EndingNote(segment = id, notedWallMs = 3_000, exit = ProcessExit(ExitReasons.name(exitCode), exitCode, wallMs = 2_500))
            RawFiles.endingNote(file).writeText(RawCodec.encode(note) + "\n")
        }
        return file
    }

    /** What the watchdog, or the capture service the operating system created again, does about [file], found stopped. */
    private fun actionFor(file: File): String {
        val running = RunningCapture(file.nameWithoutExtension, file, "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
        val note = requireNotNull(RawCodec.decodeEnding(RawFiles.endingNote(file).readText().trim()))
        return when (WatchdogAction.of(Recovery.Found(CaptureRecovery.unclean(running, note)), mayStart = true)) {
            is WatchdogAction.Resume -> "resumed"
            is WatchdogAction.Notify -> "offered"
            else -> "something else"
        }
    }

    @Test
    fun aFirstCrashResumesASecondInARowIsOfferedAndOneAfterAnotherEndingResumesAgain() {
        val first = segment("20261127T010000Z-0001", continues = null, ApplicationExitInfo.REASON_CRASH)
        val second = segment("20261127T020000Z-0002", continues = first.nameWithoutExtension, ApplicationExitInfo.REASON_ANR)
        val freed = segment("20261127T030000Z-0003", continues = second.nameWithoutExtension, ApplicationExitInfo.REASON_LOW_MEMORY)
        val afterFreed = segment("20261127T040000Z-0004", continues = freed.nameWithoutExtension, ApplicationExitInfo.REASON_CRASH_NATIVE)
        val ended = segment("20261127T050000Z-0005", continues = afterFreed.nameWithoutExtension, endReason = CaptureService.STOP_ON_ERROR)
        val afterEnded = segment("20261127T060000Z-0006", continues = ended.nameWithoutExtension, ApplicationExitInfo.REASON_ANR)
        val afterGone = segment("20261127T070000Z-0007", continues = "20261127T065000Z-gone", ApplicationExitInfo.REASON_CRASH)

        assertEquals(
            listOf("resumed", "offered", "resumed", "resumed", "resumed", "resumed"),
            listOf(first, second, freed, afterFreed, afterEnded, afterGone).map(::actionFor),
        )
    }
}
