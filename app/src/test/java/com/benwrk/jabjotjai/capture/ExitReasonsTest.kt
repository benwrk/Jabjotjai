package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.ProcessExit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExitReasonsTest {

    private fun exit(code: Int) = ProcessExit(ExitReasons.name(code), code, wallMs = 0)

    // Every ApplicationExitInfo.REASON_* value in SDK 37.2's stubs, written as numbers rather
    // than as the constants the code uses, so that a name or cause paired with the wrong
    // constant fails here.
    private val names = mapOf(
        0 to "UNKNOWN", 1 to "EXIT_SELF", 2 to "SIGNALED", 3 to "LOW_MEMORY", 4 to "CRASH",
        5 to "CRASH_NATIVE", 6 to "ANR", 7 to "INITIALIZATION_FAILURE", 8 to "PERMISSION_CHANGE",
        9 to "EXCESSIVE_RESOURCE_USAGE", 10 to "USER_REQUESTED", 11 to "USER_STOPPED",
        12 to "DEPENDENCY_DIED", 13 to "OTHER", 14 to "FREEZER", 15 to "PACKAGE_STATE_CHANGE",
        16 to "PACKAGE_UPDATED", 17 to "MEMORY_LIMITER", 18 to "ANOMALY",
    )

    @Test
    fun everyReasonIsNamedAsAndroidNamesItAndAnUnknownCodeKeepsItsNumber() {
        for ((code, name) in names) assertEquals(name, ExitReasons.name(code))
        // 17 stood for the unknown until the list was brought up to API 37.2.
        assertEquals("UNKNOWN_19", ExitReasons.name(19))
    }

    @Test
    fun everyReasonHasTheCauseTheOfferExplains() {
        // A changed permission (8) used to be UNKNOWN: the offer then said "the app was stopped"
        // and, with battery optimisation on, blamed it, though the reason was recorded. A changed
        // package state (15) used to be UNKNOWN too, though One UI's deep sleep gives it: the notice
        // said "cause unknown" for a recording deep sleep ended (decision 0047). The memory limit
        // (17) used to be UNKNOWN, so a recording it ended was not resumed.
        val causes = mapOf(
            0 to StopCause.UNKNOWN, 1 to StopCause.UNKNOWN, 2 to StopCause.OPERATING_SYSTEM, 3 to StopCause.OPERATING_SYSTEM,
            4 to StopCause.CRASHED, 5 to StopCause.CRASHED, 6 to StopCause.CRASHED, 7 to StopCause.UNKNOWN,
            8 to StopCause.PERMISSION_CHANGED, 9 to StopCause.OPERATING_SYSTEM, 10 to StopCause.FORCE_STOPPED,
            11 to StopCause.DEVICE_USER_STOPPED, 12 to StopCause.UNKNOWN, 13 to StopCause.UNKNOWN,
            14 to StopCause.OPERATING_SYSTEM, 15 to StopCause.PUT_TO_SLEEP, 16 to StopCause.UPDATED,
            17 to StopCause.OPERATING_SYSTEM, 18 to StopCause.OPERATING_SYSTEM, 19 to StopCause.UNKNOWN,
        )
        for ((code, cause) in causes) assertEquals(ExitReasons.name(code), cause, StopCause.of(exit(code)))
        assertEquals(StopCause.UNKNOWN, StopCause.of(null))
    }

    /** As API 37.0 and 37.1 record it, which have no reason of its own for it. */
    @Test
    fun goingOverTheMemoryLimitIsToldByItsDescriptionUnderTheReasonOther() {
        assertEquals(StopCause.OPERATING_SYSTEM, StopCause.of(exit(13).copy(description = "MemoryLimiter:AnonSwap 6144MB")))
        assertEquals(StopCause.UNKNOWN, StopCause.of(exit(13).copy(description = "[INVALID START]")))
    }

    @Test
    fun theCauseIsDecidedByTheNumberTheOperatingSystemDeliveredNotByTheStoredName() {
        assertEquals(StopCause.FORCE_STOPPED, StopCause.of(ProcessExit("LOW_MEMORY", 10, wallMs = 0)))
    }

    /**
     * A crash, a native crash or an ANR (4, 5, 6) resumes by itself too, once: [UncleanEnd.resumesByItself]
     * holds back one straight after another (decision `0139`). They were offered until then, and were in
     * the list below.
     */
    @Test
    fun theOperatingSystemStoppingTheAppAnUpdateOrACrashResumesByItself() {
        for (code in listOf(2, 3, 4, 5, 6, 9, 14, 16, 17, 18)) assertTrue(ExitReasons.name(code), StopCause.of(exit(code)).resumesByItself)
    }

    @Test
    fun aStopSomeoneChoseOrNoRecordIsOfferedInstead() {
        // Force stop or removal from Recents, a stopped device user, a changed permission, being put to
        // sleep, which lasts until the app is opened, and anything unknown.
        for (code in listOf(0, 1, 7, 8, 10, 11, 12, 13, 15, 19)) {
            assertFalse(ExitReasons.name(code), StopCause.of(exit(code)).resumesByItself)
        }
        assertFalse(StopCause.of(null).resumesByItself)
    }
}
