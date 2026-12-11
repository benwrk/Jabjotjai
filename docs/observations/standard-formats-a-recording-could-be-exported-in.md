# Standard formats a recording could be exported in

Which standard formats could hold a recording exported from the app, what each keeps and loses of
it, who reads each, and what that leaves to decide, researched on 2026-12-09 for the idea
"Exporting a recording in standard formats" in `docs/ideas.md`. Nothing here is decided.

Every claim about a format or a tool is from what was read that day, listed under "Sources" with its
version: the specification or documentation first, and source code only where the documentation did
not answer, which is said each time. Sizes and timing were measured on one night, and three readers
were tried on a real dropout.

## What an export has to carry

A recording is one or more segments, each a raw file (`docs/raw-format.md`): ECG frames of integer
microvolts and accelerometer frames of integer milli-g on three axes, each sample with the sensor's
timestamp `t_ns`; heart-rate records with the sensor's heart rate, its RR intervals in 1/1024 s and
skin contact, timed only by when the device received them; events about the connection, the battery,
the stream settings and the sensor's identity; a `gap` record for each dropout; every record's
receive time on the device's wall and monotonic clocks; and a header naming the app, the SDK, the
device and the sensor. Segments are separated by interruptions, and a segment the app did not end
has an ending note beside it.

The night `20261201T173953Z-eef7`, kept with the recordings outside the repository, was read whole on
2026-12-09: one segment of 494,079,110 bytes, schema 2.1, written by app 0.12.0, stopped by the user.

| Stream        | What the night holds                                                                       |
| ------------- | ------------------------------------------------------------------------------------------ |
| ECG           | 6,343,335 samples, −19,300 to 19,297 µV, 130.043 a second on average by the sensor's time  |
| Accelerometer | 9,793,476 samples on each axis, −6,638 to 7,151 mG, 200.77 a second on average             |
| Heart rate    | 48,780 records, 2 without skin contact, holding 63,842 RR intervals of 270 to 2,337 /1024 s |
| Span          | 13.551 h from the first receive time to the last; no `gap` record                          |

What that means for any format:

- **Every value fits a signed 16-bit integer at one µV or one mG a unit**, so a 16-bit format keeps
  them exactly. 9 samples sat at the lowest ECG value and 28 at the highest, the limits of the 14-bit
  codes the H10 sends its ECG in at the scale then in force, 19,300 µV for code 8192. Across the
  recordings read in `the-h10s-ecg-and-rr-against-polars-specification.md`, that scale ran from
  19,133⅓ to 21,600 µV, near the ±20,000 µV input range Polar's specification gives, far inside 16
  bits; whether it could ever reach 32,767 µV is not known.
- **The rates are neither the nominal ones nor steady.** Every signal format below stores a start
  and a rate and places sample k at start + k / rate; none stores a time per sample. Placed that
  way, the night's samples land this far from the `t_ns` they were delivered with, at most:

  | Placed by                                         | ECG                   | Accelerometer         |
  | ------------------------------------------------- | --------------------- | --------------------- |
  | The nominal rate, 130 or 200 Hz, over the night   | 16.1 s, at the end    | 188.4 s, at the end   |
  | The rate fitted to the whole night                | 320 ms                | 5.75 s                |
  | Each hour on its own fitted start and rate        | 61 ms                 | 581 ms                |
  | Each 10 minutes on its own fitted start and rate  | 4.3 ms                | 128 ms                |
  | Each minute on its own fitted start and rate      | 0.27 ms               | 18 ms                 |

  A sample lasts 7.7 ms of ECG and 5.0 ms of accelerometer. Between consecutive samples, the
  accelerometer's timestamps step by 4.96 to 5.00 ms and change within minutes, so even a minute of
  it at one rate misplaces samples by more than three sample periods; the ECG's step by 7.68 to
  7.69 ms. The accelerometer delivered more samples a second while running than at night too
  (`three-runs-of-4-to-7-december-against-the-watch.md`). Whether the unevenness is in the sampling
  or in how times are given to the samples inside a frame is not known; mechanism unconfirmed.
- **The two streams cannot share a clock of whole samples.** A format that times its signals from
  one shared frame or data record needs a whole number of samples of each in it, which two rates
  that wander apart never give.
- **The beats have no timestamp of their own.** A heart-rate record carries no sensor time, so
  placing the sensor's beats on the ECG's time axis is worked out, which makes it derived output
  (`AGENTS.md`). So is the time of day at which a file starts, worked out from sensor time. The
  time base for derived output, which an export needs settled, is the segment's monotonic clock, each
  sample's `t_ns` kept beside it, and the map from the sensor's clock to that clock is derived output
  too, how it is worked out still open (decision `0108`). Corrected: this note first said the time
  base was still open, as it was when this was researched; decision `0108` has since been accepted.
- **Receive times, events, the header and ending notes have no place** in any signal format below,
  other than as free text in an annotation or a comment.

## The formats compared

Structure, per the sources:

| Format | Signals at different rates | A dropout or an interruption | Time | Sample values | Annotations |
| --- | --- | --- | --- | --- | --- |
| EDF | Yes: samples per data record set per signal | Not held: a file is "one uninterrupted" recording | Start to the second | 16-bit, linear scale per signal | None |
| EDF+C | As EDF | Not held inside a file | Start to the second, its fraction in the first annotation | As EDF | Text, onset and duration in seconds to any precision |
| EDF+D | As EDF | Each data record carries its own start | As EDF+C, per data record | As EDF | As EDF+C |
| BDF+ | As EDF | As EDF+C or EDF+D | As EDF+ | 24-bit, linear scale | As EDF+ |
| WFDB | Only whole multiples of one frame rate | A null segment, read as invalid samples | Base time to the second, or the millisecond in the newer specification | 8 to 32-bit, or FLAC-compressed; gain and baseline per signal | Binary, about 2 bytes each: beat and quality codes, up to 255 bytes of text |
| CSV | Whatever the writer chooses | Whatever the writer chooses | Any, `t_ns` exactly | Exact as text | Columns or another file |
| FIT | Each message has its own timestamp | Records absent; a timer stop and start for a pause | Seconds since 1989-12-31 UTC, with millisecond and 1/1024 s fields | Heart rate as whole bpm, RR in ms, acceleration as counts or g; no ECG | Events from a fixed list |
| ISHNE | ECG leads only, one whole number of Hz | Not held: "continuous ECG data" only | Start to the second | 16-bit, resolution in nV per lead | None |
| DICOM ambulatory ECG | One rate: 1 to 12 ECG leads | A padding value marks absent input | Acquisition date and time, offsets in ms | 8 or 16-bit, sensitivity per channel | Waveform annotations |
| HL7 aECG | Not read | Not read | Not read | XML | Not read |

What it means in practice, with the size for the night of 13.55 h against its 494 MB:

| Format | The night | Read by | Terms |
| --- | --- | --- | --- |
| EDF+C | 71.4 MB of samples, 31.0 MB gzipped; the ECG alone 12.7 MB, about 19 MB with an annotation a second | EDFbrowser, EDFlib, pyedflib, MNE, Kubios (not Lite), the WFDB tools | Published specification; EDFlib BSD-style, EDFbrowser GPL 3 |
| EDF+D | As EDF+C | Refused by EDFbrowser, EDFlib and pyedflib; read end to end by MNE, a stitch | As EDF+C |
| BDF+ | 107.2 MB of samples | EDFbrowser, EDFlib, pyedflib, MNE; not in Kubios's list | As EDF+ |
| WFDB | 71.4 MB in format 16, plus annotations | WFDB C, wfdb-python, Kubios (not Lite); EDFbrowser converts it | Specification MIT; WFDB C GPL 2, wfdb-python MIT |
| CSV | 452.1 MB as written here, 133.1 MB gzipped | Anything; Kubios's custom text (ECG not in Lite); Excel only to 1,048,576 rows | None |
| RR text | 0.26 MB | Kubios, Lite too, and other HRV tools | None |
| FIT | About 0.47 MB for heart rate and RR; about 81 MB more for the accelerometer | Garmin Connect, Strava, GoldenCheetah, Kubios (Lite too) | Garmin's FIT Protocol License |
| ISHNE | 12.7 MB, ECG only | Kubios (not Lite); EDFbrowser converts it | Published in a journal |
| DICOM ambulatory ECG | About 12.7 MB, ECG only | Image archives and cardiology systems | NEMA's standard |
| HL7 aECG | Not worked out | The FDA's ECG warehouse | HL7's |

Sizes of samples are the night's sample counts times the bytes a sample takes. CSV, RR text and the
gzipped sizes (gzip level 6) are of files written from the night in the shapes given below. The
annotation space and FIT's sizes are worked out from their layouts, not written: an annotation of
about 120 bytes reserved in each one-second data record, and for FIT a 6-byte `record` a second plus
a message header and 2 bytes an RR interval.

## Each format: what it keeps and loses

### EDF and EDF+

EDF stores each signal as 2-byte two's complement integers in fixed-duration data records, and
derives each signal's rate from its "number of samples in each data record" and the record's
duration: "In this way, the format allows for different gains and sampling frequencies for each
signal". Four header numbers per signal, the physical and digital minimum and maximum, set a linear
scale, so a physical range of −32,768 to 32,767 µV over the same digital range keeps every value of
the night exactly. Plain EDF holds "one uninterrupted digitized polygraphic recording", with a start
date and time to the second, and no annotations. A data record's size "is recommended not to
exceed 61440" bytes, and its duration is an 8-character field [EDF].

EDF+ adds an "EDF Annotations" signal of time-stamped annotation lists: UTF-8 text with an onset and
a duration in seconds, where "the fraction of a second is specified (up to arbitrary accuracy)". A
file is EDF+C if its data records are contiguous and EDF+D "if the recording is interrupted, so not
all data records are contiguous"; then the first annotation of every data record gives that
record's start, and "The samples of an ordinary signal must have equal sample intervals inside each
data record, but the interval to the first sample of the next data record may be different". Its
other rules that bear on an export: "Different techniques, or identical techniques but with
different amplifier settings, must be stored in separate files", which puts the accelerometer in a
file of its own; the start time "should be local time at the patients location"; two-digit years run
from 1985 to 2084; and the patient fields can be "X X X X" when unknown [EDF+]. A rate that is not
a whole number of samples a second is held by the record's duration: the FAQ's example is an ADC at
999.98 Hz, where "This will inevitably cause a small round-off error in the timing" [EDF FAQ].

- **Keeps**: ECG and accelerometer values exactly; each stream's rate, as the rate fitted to a
  stretch; the time of day of each file's start; RR intervals, skin contact, events, dropouts and
  interruptions as text annotations at chosen times.
- **Loses**: each sample's delivered `t_ns`, replaced by start + k / rate, with the errors above; the
  receive clocks; anything not turned into an annotation; and the samples at the end of a stretch
  that do not fill a whole data record, since padding them would be a zero-filled stretch.
- **A dropout honestly** takes EDF+D, which its main readers refuse (below), or one EDF+C file per
  stretch between gaps. Plain EDF readers show EDF+D "as if they were continuous" [EDF+], a stitch.
- **Readers**: EDFbrowser 2.16 opens "EDF, EDF+, BDF, BDF+", finds QRS complexes "with possibility
  to export beats and RR-intervals", and converts ISHNE and PhysioNet's files to EDF+ [EDFbrowser];
  Kubios reads EDF and EDF+ and can show "acceleration data for X, Y and Z" from the same file beside
  the ECG [Kubios]; MNE reads EDF and BDF, but "mne.io.Raw only stores signals with matching sampling
  frequencies", so "all signals are upsampled to the highest loaded sampling frequency" [MNE]; the
  WFDB tools read EDF too [WFDB spec].

### BDF and BDF+

"The BDF file format is a 24 bit version of the popular 16 bit EDF format" [BDF], and BDF+ is to
BDF what EDF+ is to EDF, with "BDF Annotations" and BDF+C or BDF+D [BDF+]. It keeps everything EDF+
keeps at 1.5 times the size, and gains nothing for the H10 unless its ECG can exceed 16 bits, which
the night's did not. Kubios's list of formats does not name it [Kubios].

### WFDB

PhysioNet's format: a text header, binary signal files and binary annotation files. Signals at
different rates share a record only "If the signal was sampled at some integer multiple, n, of the
base sampling frequency", and "non-integer multiples of the base sampling frequency are not
supported" [WFDB header]. The nominal 130 and 200 Hz would fit a frame rate of 10 Hz, with 13 and 20
samples a frame; the delivered rates would not, so each stream needs a record of its own. The
sampling frequency is a decimal, so a fitted rate can be written. The base time is "HH:MM:SS"
[WFDB header], or to the millisecond in the newer specification, still unreleased [WFDB spec].

A gap is held honestly. A multi-segment record of variable layout "may contain null segments",
whose samples "have the value WFDB_INVALID_DATA" when read [WFDB header], and the newer
specification has readers "treat these values as invalid samples, and not as sample values"
[WFDB spec]; wfdb-python's documentation says "Physical values use NaN for missing samples"
[wfdb-python]. Every segment of a multi-segment record must have "the same sampling frequency"
[WFDB spec], so stretches at different fitted rates share one, and a gap's length is a whole number
of samples.

Format 16 stores 16-bit two's complement samples, 24 and 32 wider ones; formats 508, 516 and 524 are
FLAC-compressed, where "Every signal in the file must have the same sampling frequency" [WFDB
signal]. Annotations are binary, "averaging slightly over two bytes per annotation" [WFDB annot],
each with a type from a fixed list, such as `N` normal beat, `Q` unclassifiable beat, `~` change in
signal quality and `|` isolated QRS-like artifact, and up to 255 bytes of text; an annotation file
"MAY give its own time resolution, in ticks per second" [WFDB spec], so beats could be placed at
1/1024 s.

- **Keeps**: values exactly; each stream's rate; dropouts and interruptions as null segments; beats
  and signal quality as annotations; text in info strings and annotation text.
- **Loses**: per-sample `t_ns`, with the errors above; the receive clocks; a gap's length to less
  than a sample.
- **Readers**: the WFDB tools, wfdb-python, and Kubios's "Physionet MIT files" [Kubios]; EDFbrowser
  converts them to EDF+ [EDFbrowser]. `docs/ideas.md`, "How recordings are stored and described",
  rules WFDB out as the raw format and first named it as a possible export.

### CSV, and RR intervals as plain text

CSV "has never been formally documented" [RFC 4180], so its columns, units, times and the marking of
a gap are the app's own convention, which every reader has to be told. It can keep everything,
`t_ns` and both receive clocks included, at about the size of the JSON Lines: written as one file
per stream, `t_ns` and the values, the night took 142.5 MB for the ECG, 307.7 MB for the
accelerometer and 1.9 MB for heart rate. A spreadsheet cannot open it whole: Excel's worksheet is
"1,048,576 rows by 16,384 columns" [Excel], against 6,343,335 ECG samples.

Kubios reads "simple text file formats (RR intervals provided inside a text file in msecs)", in its
Lite version too, which "supports only RR/IBI data", and a custom text option for files with headers
and columns [Kubios]. One interval a line, as the SDK gave them in ms, the night's RR intervals took
259,534 bytes. Such a list has no times and nothing to mark a gap: intervals either side of a dropout
would follow one another as if continuous, a stitch, so it takes one file per stretch.

### FIT

Garmin's binary format of timestamped messages, defined by its profile [FIT profile]. Times are
seconds since 1989-12-31 00:00 UTC, which the SDK's source gives as `FIT_EPOCH_MS = 631065600000`,
since the documentation site's pages could not be read without a browser; finer fields sit beside
them. What a recording would use:

- `record`: the heart rate in whole bpm at the record's timestamp;
- `hrv`: "Time between beats", 16-bit with scale 1000, so RR intervals to 1 ms, rounding the
  sensor's 1/1024 s; `beat_intervals` holds them in ms with a timestamp;
- `hr`: beat times as `event_timestamp`, 32-bit with scale 1024, which matches the H10's 1/1024 s
  exactly but needs each beat's time worked out first;
- `accelerometer_data`: up to 30 samples a message, as "raw ADC reading" counts or calibrated
  floating-point g, with each sample's offset in ms, so delivered times could be kept to the
  millisecond;
- `event`: `timer` start and stop for a pause; nothing for a lost sensor beyond markers such as
  `comm_timeout`.

The profile has no ECG message. FIT suits what sports platforms take: Garmin Connect "Supports .fit
(up to 50MB)" with "fewer than 99,999 data points" [Garmin Connect], under which a night at one
record a second stays (48,780); Strava "supports FIT, TCX, GPX, and JSON (limited) file types",
reads heart rate from `record` messages, and "activities without lat/lng info in the file are auto
marked as stationary" [Strava]; GoldenCheetah decodes `hrv` messages into an "HRV" series, read in
its source as its wiki's page on formats could not be read [GoldenCheetah]; Kubios reads "Garmin FIT
files", Lite included [Kubios].
Whether Garmin Connect or Strava use the RR intervals of an uploaded file was not checked.

The licence is Garmin's own: "a non-exclusive, royalty-free, non-transferable, non-sublicensable,
limited license to use the Licensed Technology for Licensee's internal business purposes, including
to use the FIT protocol in any software created by Licensee", where the Licensed Technology is the
SDK "that includes documentation describing the FIT protocol". Among its restrictions, the licensee
may not use it in "any other use or application in which the use or failure of the Licensed
Technology could lead to personal injury", and "the Licensed Technology is Confidential Information
of Garmin" [FIT licence]. What that means for this app is a legal question not answered here.

- **Keeps**: the sensor's heart rate a second; RR intervals to 1 ms; time of day to the second or
  finer; the accelerometer with its delivered times to the millisecond, at about 81 MB a night; a
  pause.
- **Loses**: the ECG; skin contact; the receive clocks; most events.

### ISHNE Holter

The International Society for Holter and Noninvasive Electrocardiology's output format of 1998: a
header of a fixed 512-byte block and a block of free comments, then the ECG, each sample in two
bytes, with an "Amplitude resolution in integer no. of nV" per lead and a "Sampling rate (in hertz)"
stored as a short integer, so 130 rather than 130.043. It "will only promote exchange of continuous
ECG data. Thus, intermittent recordings will not be concerned by this format", and "Beat annotations
are not considered"; a quality score per lead, such as "Lead disconnection (< 10%)", is the nearest
it comes to skin contact [ISHNE]. ECG only; at 1,000 nV a unit it keeps the night's values exactly.
Kubios reads it, not in Lite [Kubios], and EDFbrowser converts it to EDF+ [EDFbrowser].

### DICOM ambulatory ECG

DICOM's Ambulatory ECG IOD holds one waveform sequence item of "between 1 and 12" channels, each an
"ECG Lead", sampled at "between 50 and 1000" Hz, 8 or 16-bit signed (SB or SS), its length "limited
only by the maximum size of the Waveform Data Attribute" [DICOM A.34.5]. So no accelerometer, one
rate, and a dropout as samples of the "Waveform Padding Value", for "Value of waveform samples
inserted in channels when input is absent or invalid" [DICOM C.10.9]. It is one of the ways a
hospital's cardiology system takes in what a Holter system produces: one such system's list of
compatible Holter systems has most sending their reports "with PDF export", and a few "with HL7
export", "with XML and PDF export" or "for DICOM export" [Baxter].

### HL7 aECG

HL7's annotated ECG "was created in response to the FDA’s digital ECG initiative introduced
November, 2001", for ECGs collected "in the clinical evaluation of noncardiac drugs" [HL7 aECG]. Its
encoding was not read, so its table rows say so; nothing found points to its use for long
recordings.

## What the readers did with a real dropout

Tried on 2026-12-09 on the 2.1 reference recording, `2.1/20261130T160236Z-f075.jsonl` in
`app/src/test/resources/raw-reference/`, whose ECG has a dropout of 12.641 s of sensor time around
the device's Bluetooth being off for 6 s. Its ECG was written three ways by a script written for the
purpose, outside the app, and read back with pyedflib 0.1.42, MNE 1.12.1 and wfdb 4.3.1, the newest
that install on the Python used (3.10):

- **EDF+C, through pyedflib**, the first stretch, 130 samples to a one-second data record, a
  physical range of −32,768 to 32,767 µV over the same digital range: all 3,510 values read back
  equal to the raw file's. An annotation written at 1.2345678 s read back at 1.2346 s, so pyedflib
  keeps onsets to 0.1 ms. In both EDF files, the last 67 samples of the first stretch and 110 of the
  second did not fill a data record and were left out.
- **EDF+D, written by hand**, both stretches in one-second data records, each stamped with its start,
  the second stretch at 40.138 s: pyedflib refused it, "The file is discontinuous and cannot be
  read". MNE read it without a warning as 5,590 samples lasting 43.0 s, where the file spans 56.1 s:
  the 12.6 s dropout closed up and the two stretches' values end to end, a stitch. MNE's source
  explains it: it skips the field that says EDF+D and takes a start only from the first data record's
  annotation [MNE].
- **WFDB, a variable-layout record** with the gap as a null segment of 1,642 samples: wfdb-python
  read 1,642 NaN where the gap was, and both stretches' values equal to the raw file's.

## What each format keeps of a recording

For the formats an export would most likely use, each part of a recording:

| Part of a recording | EDF+C, a file per stretch | WFDB | CSV | FIT | ISHNE |
| --- | --- | --- | --- | --- | --- |
| ECG values | Kept | Kept | Kept | Lost | Kept |
| Accelerometer values | Kept, in a file of its own | Kept, in a record of its own | Kept | Counts or g | Lost |
| Each sample's `t_ns` | Start + k / rate | Start + k / rate | Kept | Accelerometer to 1 ms | Start + k / whole Hz |
| The sensor's heart rate | Annotation | Annotation text | Kept | Kept, a second | Lost |
| RR intervals | Annotation text | Annotation text, or beats | Kept | Kept to 1 ms | Lost |
| The sensor's beats on the ECG | Derived | Derived | Derived | Derived | Lost |
| Skin contact | Annotation with a duration | Signal quality annotations | Kept | Lost | One score per lead |
| Receive times on both clocks | Lost | Lost | Kept | Wall clock, to the second | Lost |
| Events and the header | Annotation text, the recording field | Info strings | Kept | Device information, a few events | A comment block |
| Dropouts | Ends of files | Null segments | Kept | Missing records | Ends of files |
| Interruptions and ending notes | Ends of files, annotation text | Null segments, annotation text | Kept | Timer stop and start | Ends of files |

None keeps all of it but CSV, which is the raw file reshaped and standard only in name. The raw
segment files themselves, zipped, are the only export that loses nothing.

## Who each serves

- **A clinician** reads a Holter recording in the analysis software that came with the recorder, and
  the hospital's systems take that software's report, mostly as PDF [Baxter]. Nothing read
  showed a Holter analysis system importing another maker's recording in EDF or ISHNE; a short search
  found none and does not rule it out, so the clinician's own software decides, and has to be asked.
  Without it, EDFbrowser, free, opens EDF+ and finds the beats; ISHNE was made for this use but
  reaches fewer readers.
- **A researcher** takes EDF+ (MNE, pyedflib, EDFbrowser, Kubios, the WFDB tools) or WFDB
  (PhysioNet's tools, wfdb-python), or CSV into anything. For HRV, Kubios recommends "Binary file
  formats, such as EDF/EDF+ or ISHNE Holter ECG formats ... for storing raw ECG (or PPG) data"
  [Kubios].
- **An athlete** uses sports platforms, which take FIT (Garmin Connect, Strava, GoldenCheetah), and
  HRV tools, which take RR intervals as text or FIT (Kubios, Lite included). A watch paired with the
  strap already records the H10's heart rate and RR intervals into its own FIT file, as in
  `the-gym-session-of-8-december-against-the-watch.md`, so an app-made FIT adds most for a user
  without one, and for nights.

## Trade-offs to discuss

1. **A dropout held honestly against a file that opens.** EDF+D is the standard's own way, and
   EDFbrowser, EDFlib and pyedflib refuse it while MNE stitches across it without a word. One EDF+C
   file per stretch opens everywhere and stitches nowhere, but a recording with many dropouts
   becomes many files, each read alone. WFDB's null segments keep one record and read as missing.
2. **Delivered times against a fixed rate.** Every signal format places samples by a rate. For the
   ECG, a night at its fitted rate misplaces samples by up to 320 ms, files of 10 minutes by 4.3 ms;
   whether a third of a second by morning matters depends on what the file is lined up with. The
   accelerometer, even in files of a minute, is misplaced by up to 18 ms, more than three sample
   periods, so a signal format holds it honestly only resampled to an even rate by its delivered
   times, which makes it derived data; FIT and CSV keep its times.
3. **One file or two.** ECG and accelerometer cannot share an EDF data record or a WFDB frame at
   their delivered rates, and EDF+ itself asks for different techniques in separate files. Kubios
   shows extra channels, such as acceleration, from the file it opened [Kubios], so two files lose
   that view there.
4. **What the export says about time of day and about whom.** EDF+ and WFDB want a local start time,
   worked out from sensor time (decision `0108`, whose map from it is open), and patient fields, while
   who a recording is of is not yet decided (`docs/ideas.md`, "How recordings are stored and
   described").
5. **Beats.** The sensor's RR intervals go into any format exactly as text; its beats placed on the
   ECG are derived, and so are any found by a detector, version-stamped as `AGENTS.md` requires.
6. **The licence.** EDF, WFDB, ISHNE and CSV can be written from their published specifications
   with the app's own code. FIT's licence covers its documentation too, and its terms have to be
   read before the app writes FIT.
7. **Size.** The ECG and accelerometer in EDF+ or WFDB take about a seventh of the raw file, and the
   ECG alone about a fortieth; FIT for heart rate and RR, and RR text, take under a megabyte.

## Recommendation

Export **EDF+ first**: EDF+C, one file per stretch between gaps, holding the ECG at the rate fitted
to that stretch, with the sensor's heart rate, RR intervals, skin contact, events and the reason each
stretch ends as annotations. It is the one format that clinicians' free viewers, research tools and
Kubios all read; it keeps every ECG value exactly and stitches nothing; and it takes about 19 MB a
night. Second, **the RR intervals as plain text**, one file per stretch, for Kubios, Lite included,
and other HRV tools: exact as the SDK gave them, tiny, and free of any licence.

The accelerometer waits for a choice: resampled to an even rate in its own EDF+ file and labelled as
derived, or kept with its delivered times in CSV or FIT. FIT can follow when uploading to sports
platforms is wanted, once its licence has been read, and WFDB stays close behind EDF+ for research,
holding a dropout better but reaching fewer readers.

Before any of them, the map from the sensor's clock that decision `0108` leaves open has to be chosen,
since an export gives each file a start time and may place beats. And the raw segment files, zipped, remain the only lossless
copy: an export is derived output beside them, never a replacement.

## Sources

All read on 2026-12-09.

- [EDF] edfplus.info/specs/edf.html.
- [EDF+] edfplus.info/specs/edfplus.html.
- [EDF FAQ] edfplus.info/specs/edffaq.html, Q9.
- [BDF] biosemi.com/faq/file_format.htm.
- [BDF+] teuniz.net/edfbrowser/bdfplus format description.html.
- [EDFbrowser] teuniz.net/edfbrowser, version 2.16, GPL 3; its manual, `doc/manual.html` in
  gitlab.com/Teuniz/EDFbrowser, last changed 2026-11-05, whose "EDF+D to EDF+C converter" "converts
  an EDF+D file to multiple EDF+C files"; and, as neither says whether the viewer opens EDF+D, its
  source `mainwindow.cpp`, last changed 2026-02-08: "EDFbrowser cannot show EDF+D (discontiguous)
  files", "Convert this file to EDF+C first".
- [EDFlib] teuniz.net/edflib, "a very permissive BSD style license", which does not say whether EDF+D
  is read or written; so its source, gitlab.com/Teuniz/EDFlib, version 1.27: opening an EDF+D or
  BDF+D file fails with `EDFLIB_FILE_IS_DISCONTINUOUS`, and the writer writes only `EDF+C` or
  `BDF+C`.
- [pyedflib] github.com/holgern/pyedflib, release 0.1.42, BSD-3-Clause, built on EDFlib.
- [MNE] mne.tools/stable/generated/mne.io.read_raw_edf.html, MNE 1.13.2, BSD-3-Clause, which says
  nothing of EDF+D; so its source, `mne/io/edf/edf.py` on main, last changed 2026-09-18, which reads
  past the 44 bytes that say EDF+C or EDF+D ("we skip this field") and, in
  `_read_annotations_edf`, takes a start only from the first time-keeping annotation.
- [WFDB header], [WFDB signal], [WFDB annot] physionet.org/physiotools/wag/header-5.htm,
  signal-5.htm and annot-5.htm, each "Updated 10 June 2022".
- [WFDB spec] github.com/wfdb/wfdb-spec, unreleased, MIT: `spec/model/records.md`,
  `multi-segment-records.md`, `signals.md` and `annotations.md`, `spec/encodings/signal-files.md`
  and `header-files.md`, and the README, which names EDF among the formats "that WFDB C supports
  reading". WFDB C: github.com/bemoody/wfdb, GPL-2.0.
- [wfdb-python] wfdb.readthedocs.io/en/latest/io.html, wfdb 6.2.0, released 2026-12-07, MIT.
- [RFC 4180] rfc-editor.org/rfc/rfc4180.txt, Informational, October 2005.
- [Excel] support.microsoft.com, "Excel specifications and limits".
- [Kubios] kubios.com/downloads/HRV-Scientific-Users-Guide.pdf, "User's Guide 2026": section 2.2,
  its Table 1 of formats, and the "Extra data" paragraph of section 4.
- [FIT profile] profile 21.223.0 as generated into Garmin's SDKs: github.com/garmin/fit-python-sdk,
  `garmin_fit_sdk/profile.py`, whose names are used here, and github.com/garmin/fit-javascript-sdk,
  release 21.223.0 of 2026-12-01, `src/profile.js` and `src/utils.js`;
  developer.garmin.com/fit/protocol could not be read without a browser.
- [FIT licence] fit-javascript-sdk's `LICENSE.txt`, the "Flexible and Interoperable Data Transfer
  (FIT) Protocol License Agreement".
- [Garmin Connect] support.garmin.com, "How to Manually Upload Activities to Garmin Connect".
- [Strava] developers.strava.com/docs/uploads.
- [GoldenCheetah] github.com/GoldenCheetah/GoldenCheetah, release v3.8, GPL-3.0:
  `src/FileIO/FitRideFile.cpp`, `decodeHRV`.
- [ISHNE] F. Badilini, "The ISHNE Holter Standard Output File Format", Annals of Noninvasive
  Electrocardiology 3(3), July 1998, 263–266, in the copy at
  amps-llc.com/uploads/2017-12-7/The_ISHNE_Format.pdf.
- [DICOM A.34.5] dicom.nema.org/medical/dicom/current/output/chtml/part03/sect_A.34.5.html and its
  content constraints, A.34.5.4.2 to A.34.5.4.7, PS3.3 2026e.
- [DICOM C.10.9] the same edition's sect_C.10.9.html, the Waveform module.
- [Baxter] support.baxter.com/en/resources/it-resources/cardio-server-compatibility, the Cardio
  Server's list of compatible devices.
- [HL7 aECG] hl7.org/implement/standards/product_brief.cfm?product_id=102, the product brief of the
  implementation guide, status date 2015-06-25.
- The H10's ECG range: github.com/polarofficial/polar-ble-sdk, `documentation/products/PolarH10.md`
  when 9.0.0 was the latest release, which says only "Electrocardiography (ECG) data in µV with
  sample rate 130Hz". The range is in the same repository's
  `technical_documentation/H10_ECG_Explained.docx`, as
  `the-h10s-ecg-and-rr-against-polars-specification.md` quotes it.
