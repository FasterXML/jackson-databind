package tools.jackson.databind.util;

import java.text.ParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class StdDateFormatTest extends DatabindTestUtil
{
    @SuppressWarnings("serial")
    static class TestStdDateFormat extends StdDateFormat {
        boolean testLooksLikeISO8601(String input) {
            return looksLikeISO8601(input);
        }
    }

    // [databind#803]
    @Test
    public void testLenientDefaults() throws Exception
    {
        StdDateFormat f = StdDateFormat.instance;

        // default should be lenient
        assertTrue(f.isLenient());

        StdDateFormat f2 = f.clone();
        assertTrue(f2.isLenient());

        f2.setLenient(false);
        assertFalse(f2.isLenient());

        f2.setLenient(true);
        assertTrue(f2.isLenient());

        // and for testing, finally, leave as non-lenient
        f2.setLenient(false);
        assertFalse(f2.isLenient());
        StdDateFormat f3 = f2.clone();
        assertFalse(f3.isLenient());
    }

    @Test
    public void testISO8601RegexpDateOnly() throws Exception
    {
        Pattern p = StdDateFormat.PATTERN_PLAIN;
        Matcher m = p.matcher("1997-07-16");
        assertTrue(m.matches());
        // no matching groups...
    }

    @Test
    public void testISO8601RegexpFull() throws Exception
    {
        /*
        String PATTERN_PLAIN_STR = "\\d\\d\\d\\d[-]\\d\\d[-]\\d\\d";
        Pattern PATTERN_ISO8601 = Pattern.compile(PATTERN_PLAIN_STR
                +"[T]\\d\\d[:]\\d\\d(?:[:]\\d\\d)?" // hours, minutes, optional seconds
                +"(\\.\\d+)?" // optional second fractions
                +"(Z|[+-]\\d\\d(?:[:]?\\d\\d)?)?" // optional timeoffset/Z
                );
        final Pattern p = PATTERN_ISO8601;
        */
        final Pattern p = StdDateFormat.PATTERN_ISO8601;
        Matcher m;

        // First simple full representation (except no millisecs)
        m = p.matcher("1997-07-16T19:20:00+01:00");
        assertTrue(m.matches());
        assertEquals(2, m.groupCount());
        assertNull(m.group(1)); // no match (why not empty String)
        assertEquals("+01:00", m.group(2));

        // Then with 'Z' instead
        m = p.matcher("1997-07-16T19:20:00Z");
        assertTrue(m.matches());
        assertNull(m.group(1));
        assertEquals("Z", m.group(2));

        // Then drop seconds too
        m = p.matcher("1997-07-16T19:20+01:00");
        assertTrue(m.matches());
        assertNull(m.group(1));
        assertEquals("+01:00", m.group(2));

        // Full with milliseconds:
        m = p.matcher("1997-07-16T19:20:00.2+03:00");
        assertTrue(m.matches());
        assertEquals(2, m.groupCount());
        assertEquals(".2", m.group(1));
        assertEquals("+03:00", m.group(2));

        m = p.matcher("1972-12-28T00:00:00.01-0300");
        assertTrue(m.matches());
        assertEquals(".01", m.group(1));
        assertEquals("-0300", m.group(2));

        m = p.matcher("1972-12-28T00:00:00.400+00");
        assertTrue(m.matches());
        assertEquals(".400", m.group(1));
        assertEquals("+00", m.group(2));

        // and then drop time offset AND seconds
        m = p.matcher("1972-12-28T04:15");
        assertTrue(m.matches());
        assertNull(m.group(1));
        assertNull(m.group(2));
    }

    @Test
    public void testLenientParsing() throws Exception
    {
        StdDateFormat f = StdDateFormat.instance.clone();
        f.setLenient(false);

        // first, legal dates are... legal
        Date dt = f.parse("2015-11-30");
        assertNotNull(dt);

        // but as importantly, when not lenient, do not allow
        try {
            f.parse("2015-11-32");
            fail("Should not pass");
        } catch (ParseException e) {
            verifyException(e, "Cannot parse date");
        }

        // ... yet, with lenient, do allow
        f.setLenient(true);
        dt = f.parse("2015-11-32");
        assertNotNull(dt);
    }

    @Test
    public void testInvalid() {
        StdDateFormat std = new StdDateFormat();
        try {
            std.parse("foobar");
        } catch (java.text.ParseException e) {
            verifyException(e, "Cannot parse");
        }
    }

    // [databind#5729]
    @Test
    public void testNumericTimestampParsing() throws Exception
    {
        StdDateFormat f = StdDateFormat.instance.clone();
        f.setLenient(false);

        Date dt = f.parse("-1383043669935");
        assertEquals(-1383043669935L, dt.getTime());

        // [databind#5729]
        StdDateFormat f2 = StdDateFormat.instance.clone();
        f2.setLenient(false);

        assertEquals(-1L, f2.parse("-1").getTime());
        assertEquals(-1234567890L, f2.parse("-1234567890").getTime());

        // [databind#5729]
        TestStdDateFormat f3 = new TestStdDateFormat();
        f3.setLenient(false);

        assertFalse(f3.testLooksLikeISO8601("20250305"));
        assertEquals(20250305L, f3.parse("20250305").getTime());
    }

    /*
    /**********************************************************************
    /* Tests for optimized handling (no regular expressions, `Calendar`)
    /**********************************************************************
     */

    // Variant that only uses the regular (non-optimized) parsing
    @SuppressWarnings("serial")
    static class RegularParsingDateFormat extends StdDateFormat
    {
        public RegularParsingDateFormat(TimeZone tz, Boolean lenient) {
            super(tz, DEFAULT_LOCALE, lenient, true, true);
        }

        @Override
        protected Date parseAsISO8601(String dateStr, java.text.ParsePosition pos)
            throws java.text.ParseException
        {
            try {
                return _parseAsISO8601(dateStr, pos);
            } catch (IllegalArgumentException e) {
                throw new java.text.ParseException("Cannot parse date \"%s\", problem: %s".formatted(
                        dateStr, e.getMessage()), pos.getErrorIndex());
            }
        }
    }

    // Optimized parsing must give same results as regular one, for valid input and
    // for (mostly invalid) variations of it
    @Test
    public void optimizedParsingSameAsRegular() throws Exception
    {
        final String[] dates = { "1583-01-01", "1970-01-01", "1999-12-31", "2000-02-29",
                "2023-02-28", "2024-02-29", "2026-12-02", "9999-12-31",
                // not handled by optimized parsing:
                "1582-10-04", "1582-10-15", "1400-02-29", "0001-01-01", "+10000-01-01",
                "-0044-03-15", "2023-02-29", "2024-04-31", "2024-13-01", "2024-00-10" };
        final String[] times = { "", "T00:00", "T23:59", "T10:15:30", "T23:59:59",
                "T10:15:30.1", "T10:15:30.12", "T10:15:30.123", "T10:15:30.1234",
                "T10:15:30.123456789", "T10:15:30.999", "T10:15:30.000",
                // not handled by optimized parsing:
                "T10:15.5", "T24:00:00", "T10:60:00", "T10:15:60", "T10:15:30.1234567890" };
        final String[] offsets = { "", "Z", "+00:00", "-00:00", "+01:00", "-09:30", "+0530",
                "-0800", "+12", "-05", "+12:59", "-12:59",
                // not handled by optimized parsing:
                "+13:00", "-14:00", "+23:59", "+1" };
        final String mutationChars = "0129:-+.TZ ,a";

        for (TimeZone tz : new TimeZone[] { null, TimeZone.getTimeZone("UTC"),
                TimeZone.getTimeZone("America/New_York"), TimeZone.getTimeZone("Asia/Kolkata") }) {
            for (Boolean lenient : new Boolean[] { null, Boolean.TRUE, Boolean.FALSE }) {
                final StdDateFormat optimized = new StdDateFormat(tz, StdDateFormat.DEFAULT_LOCALE,
                        lenient, true, true);
                final StdDateFormat regular = new RegularParsingDateFormat(tz, lenient);
                for (String date : dates) {
                    for (String time : times) {
                        for (String offset : offsets) {
                            if (time.isEmpty() && !offset.isEmpty()) {
                                continue;
                            }
                            final String str = date + time + offset;
                            _verifySameParsing(optimized, regular, str);
                            // variations only for some of combinations, to limit time taken:
                            // sampled inputs (hash divisible by 53) split between UTC and
                            // America/New_York, so each is mutated for one timezone only
                            if ((lenient != null) || (tz == null) || (tz.getRawOffset() > 0)
                                    || Math.floorMod(str.hashCode(), 106)
                                        != ((tz.getRawOffset() == 0) ? 0 : 53)) {
                                continue;
                            }
                            for (int i = 0; i <= str.length(); ++i) {
                                final String prefix = str.substring(0, i);
                                final String suffix = str.substring(i);
                                if (i < str.length()) {
                                    _verifySameParsing(optimized, regular, prefix + suffix.substring(1));
                                }
                                for (int j = 0; j < mutationChars.length(); ++j) {
                                    final char c = mutationChars.charAt(j);
                                    _verifySameParsing(optimized, regular, prefix + c + suffix);
                                    if (i < str.length()) {
                                        _verifySameParsing(optimized, regular,
                                                prefix + c + suffix.substring(1));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void _verifySameParsing(StdDateFormat optimized, StdDateFormat regular, String str)
    {
        Object exp;
        try {
            exp = regular.parse(str);
        } catch (Exception e) {
            exp = e.getClass().getName() + ": " + e.getMessage();
        }
        Object actual;
        try {
            actual = optimized.parse(str);
        } catch (Exception e) {
            actual = e.getClass().getName() + ": " + e.getMessage();
        }
        // (lazily built message: called for tens of thousands of inputs)
        assertEquals(exp, actual, () -> "Input: '" + str + "', format: " + optimized);
    }

    // Optimized formatting must give same results as `SimpleDateFormat` (for
    // range of years in which latter produces ISO-8601 compliant output)
    @Test
    public void optimizedFormattingSameAsSimpleDateFormat() throws Exception
    {
        final long[] timestamps = new long[2000];
        final java.util.Random rnd = new java.util.Random(6516);
        // Range with 4-digit years in Gregorian calendar, for all timezones used
        final long min = -12_219_292_800_000L + 172_800_000L; // 1582-10-17T00:00:00Z
        final long max = 253_402_300_799_999L - 172_800_000L; // 9999-12-29T23:59:59.999Z
        int ix = 0;
        for (long ts : new long[] { 0L, 1L, -1L, 999L, 1000L, -1000L, 86_399_999L, 86_400_000L,
                -86_400_000L, min, min + 1, max, max - 1,
                -12_212_553_600_000L, // 1583-01-01T00:00:00Z
                -12_212_553_600_001L, 951_782_400_000L, // 2000-02-29
                1_711_848_600_000L, 1_729_989_000_000L // close to DST changes
        }) {
            timestamps[ix++] = ts;
        }
        while (ix < timestamps.length) {
            timestamps[ix++] = min + Math.floorMod(rnd.nextLong(), max - min);
        }
        for (String tzId : new String[] { "UTC", "Europe/Dublin", "America/New_York",
                "Asia/Kolkata", "Australia/Lord_Howe", "Pacific/Kiritimati", "GMT-11:30" }) {
            final TimeZone tz = TimeZone.getTimeZone(tzId);
            final StdDateFormat std = new StdDateFormat().withTimeZone(tz);
            final StdDateFormat stdNoColon = std.withColonInTimeZone(false);
            final java.text.SimpleDateFormat exp = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US);
            exp.setTimeZone(tz);
            final java.text.SimpleDateFormat expNoColon = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss.SSSXX", Locale.US);
            expNoColon.setTimeZone(tz);
            for (long ts : timestamps) {
                final Date date = new Date(ts);
                assertEquals(exp.format(date), std.format(date),
                        "Timestamp: " + ts + ", timezone: " + tzId);
                assertEquals(expNoColon.format(date), stdNoColon.format(date),
                        "Timestamp: " + ts + ", timezone: " + tzId);
                _verifyFormatToBuffer(std, date);
                _verifyFormatToBuffer(stdNoColon, date);
                // and should be able to read back as well (unless offset has seconds,
                // which are not written)
                if ((tz.getOffset(ts) % 60_000) == 0) {
                    assertEquals(date, std.parse(std.format(date)));
                }
            }
        }
    }

    // Formatting directly into a buffer must give same results as regular formatting,
    // also for values that optimized handling does not cover
    @Test
    public void formatToBufferSameAsRegular() throws Exception
    {
        for (String tzId : new String[] { "UTC", "America/New_York", "Asia/Kolkata" }) {
            final StdDateFormat std = new StdDateFormat().withTimeZone(TimeZone.getTimeZone(tzId));
            for (long ts : new long[] { 0L, 1_796_169_600_123L, Long.MIN_VALUE, Long.MAX_VALUE,
                    -62_135_769_600_000L, // 0001-01-01
                    -62_198_755_200_000L, // BCE
                    -12_219_292_800_001L, -12_212_553_600_001L, -12_212_553_600_000L,
                    253_402_300_799_999L, 253_402_300_800_000L, 32_535_215_999_999L * 100 }) {
                final Date date = new Date(ts);
                _verifyFormatToBuffer(std, date);
                _verifyFormatToBuffer(std.withColonInTimeZone(false), date);
                _verifyFormatToBuffer(std.withZeroOffsetAsZ(false), date);
            }
        }
        assertEquals("1970-01-01T00:00:00.000+00:00",
                new StdDateFormat().withZeroOffsetAsZ(false).format(new Date(0L)));
        assertEquals("1970-01-01T00:00:00.000+0000",
                new StdDateFormat().withZeroOffsetAsZ(false).withColonInTimeZone(false)
                    .format(new Date(0L)));
    }

    private void _verifyFormatToBuffer(StdDateFormat format, Date date)
    {
        final String exp = format.format(date);
        assertTrue(exp.length() <= StdDateFormat.MAX_FORMATTED_LENGTH, "Too long: " + exp);
        final char[] buf = new char[StdDateFormat.MAX_FORMATTED_LENGTH + 3];
        final int end = format.format(date, buf, 3);
        assertEquals(exp, new String(buf, 3, end - 3));
    }
}
