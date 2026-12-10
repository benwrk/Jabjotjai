package com.benwrk.jabjotjai.ui.recordings

import android.content.Context
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import android.text.format.DateFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Dates as the app writes them (decision `0132`): Android's short form for the device's language and
 * region, the one the monitor's clock writes, with the abbreviated weekday where a date stands for a day,
 * put together as the language puts the two. On the device, whose ICU and CLDR give the forms: British and
 * US English, Hebrew and Arabic, written from right to left, and Thai, with the 24-hour clock.
 */
@RunWith(AndroidJUnit4::class)
class RecordingDatesTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val bangkok = ZoneId.of("Asia/Bangkok")
    private lateinit var zoneBefore: TimeZone
    private var clockSetting = ""

    /** Bangkok's time zone, which the formats write in, and the 24-hour clock; both put back afterwards. */
    @Before
    fun bangkokOn24Hours() {
        zoneBefore = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(bangkok))
        clockSetting = shell("settings get system time_12_24")
        shell("settings put system time_12_24 24")
    }

    @After
    fun asItWas() {
        TimeZone.setDefault(zoneBefore)
        // "null" is how an unset setting reads, which only deleting it restores.
        shell(if (clockSetting == "null") "settings delete system time_12_24" else "settings put system time_12_24 $clockSetting")
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        .use { it.readBytes().decodeToString().trim() }

    private fun inLanguage(tag: String): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

    /** Saturday 28 November 2026, at 22:11 in Bangkok, when the treadmill run the README views started. */
    private val saturdayEvening = ZonedDateTime.of(2026, 11, 28, 22, 11, 0, 0, bangkok).toInstant().toEpochMilli()

    /** Tuesday 8 December 2026, as a day of Main's, seen from Thursday the 10th. */
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val today = LocalDate.of(2026, 12, 10)

    /**
     * That in [language] a date alone is [date], as the bin, the notices and the monitor's clock write it;
     * the day it stands for, [day]; that day with a time, [dayAndTime], as the viewer's bar and a recording's
     * page write when a recording started; and Tuesday's heading on Main, [heading].
     */
    private fun assertWritten(language: String, date: String, day: String, dayAndTime: String, heading: String) {
        val inLanguage = inLanguage(language)
        assertEquals("$language: the date alone", date, escaped(RecordingText.date(inLanguage, saturdayEvening)))
        assertEquals("$language: the date and its time", "$date ${time(language)}", escaped(RecordingText.dateAndTime(inLanguage, saturdayEvening)))
        assertEquals("$language: the day", day, escaped(RecordingText.weekdayDate(inLanguage, saturdayEvening)))
        assertEquals("$language: the day and its time", dayAndTime, escaped(RecordingText.weekdayDateAndTime(inLanguage, saturdayEvening)))
        assertEquals("$language: Tuesday's heading", heading, escaped(RecordingText.dayHeading(inLanguage, tuesday, today, bangkok)))
    }

    /** 22:11, in the language's digits. */
    private fun time(language: String): String = escaped(RecordingText.time(inLanguage(language), saturdayEvening))

    /** [text] with the invisible marks that set a direction written out, so a difference in them shows. */
    private fun escaped(text: String): String = text.replace("‏", "<RLM>").replace("‎", "<LRM>").replace("؜", "<ALM>")

    @Test
    fun britishEnglish() = assertWritten(
        "en-GB",
        date = "28/11/2026",
        day = "Sat, 28/11/2026",
        dayAndTime = "Sat, 28/11/2026 22:11",
        heading = "Tue, 08/12/2026",
    )

    @Test
    fun usEnglish() {
        assertWritten(
            "en-US",
            date = "11/28/26",
            day = "Sat, 11/28/26",
            dayAndTime = "Sat, 11/28/26 22:11",
            heading = "Tue, 12/8/26",
        )
        // Not a skeleton of its own for the weekday's date, which writes the year in four digits beside the
        // short form's two (decision 0132, Rejected).
        val ownSkeleton = SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.US, "yMdEEE"), Locale.US)
        assertEquals("Sat, 11/28/2026", ownSkeleton.format(Date(saturdayEvening)))
    }

    @Test
    fun hebrewWrittenFromRightToLeft() = assertWritten(
        "he-IL",
        date = "28.11.2026",
        day = "שבת, 28.11.2026",
        dayAndTime = "שבת, 28.11.2026 22:11",
        heading = "יום ג׳, 8.12.2026",
    )

    @Test
    fun arabicWrittenFromRightToLeftInItsOwnDigits() = assertWritten(
        "ar-EG",
        date = "٢٨<RLM>/١١<RLM>/٢٠٢٦",
        day = "السبت، ٢٨<RLM>/١١<RLM>/٢٠٢٦",
        dayAndTime = "السبت، ٢٨<RLM>/١١<RLM>/٢٠٢٦ ٢٢:١١",
        heading = "الثلاثاء، ٨<RLM>/١٢<RLM>/٢٠٢٦",
    )

    @Test
    fun thai() = assertWritten(
        "th-TH",
        date = "28/11/26",
        day = "เสาร์ 28/11/26",
        dayAndTime = "เสาร์ 28/11/26 22:11 น.",
        heading = "อังคาร 8/12/26",
    )

    @Test
    fun todayAndYesterdayAreNamed() {
        val british = inLanguage("en-GB")
        assertEquals("Today", RecordingText.dayHeading(british, today, today, bangkok))
        assertEquals("Yesterday", RecordingText.dayHeading(british, today.minusDays(1), today, bangkok))
        assertEquals("Tue, 08/12/2026", RecordingText.dayHeading(british, today.minusDays(2), today, bangkok))
    }
}
