package tools.jackson.databind.ext.javatime.util;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that optimized parsing by {@link IsoDateTimeParser} only ever
 * produces results that are the same as ones from regular JDK parsing: both for
 * valid input and for (lots of) variations of it, most of which are invalid.
 */
public class IsoDateTimeParserTest
{
    // Characters used for creating variations of valid input
    private final static String MUTATION_CHARS = "0123456789:-+.,TZtzPDHMSYWpdhms[]/ a١";

    private final static String[] DATES = {
            "0000-01-01", "0001-12-31", "1969-12-31", "1970-01-01", "1999-11-30",
            "2000-02-29", "2023-02-28", "2024-02-29", "2026-12-02", "2100-04-30",
            "9999-12-31"
    };

    private final static String[] TIMES = {
            "00:00", "23:59", "10:15", "00:00:00", "23:59:59", "10:15:30",
            "10:15:30.1", "10:15:30.12", "10:15:30.123", "10:15:30.1234",
            "10:15:30.12345", "10:15:30.123456", "10:15:30.1234567",
            "10:15:30.12345678", "10:15:30.123456789", "10:15:30.000000001",
            "10:15:30.0", "10:15:30.000", "10:15:30.500", "23:59:59.999999999"
    };

    private final static String[] OFFSETS = {
            "Z", "+00:00", "-00:00", "+01:00", "-09:30", "+05:45", "+18:00", "-18:00",
            "+17:59:59", "-17:59:59", "+01:02:03", "+00:00:01"
    };

    private final static String[] ZONE_SUFFIXES = {
            "", "[UTC]", "[GMT]", "[UT]", "[Europe/Dublin]", "[Europe/Paris]",
            "[America/New_York]", "[America/Port-au-Prince]", "[Asia/Kolkata]",
            "[Etc/GMT-5]", "[Australia/Lord_Howe]"
    };

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    @Test
    public void localTime() {
        _verify(List.of(TIMES), IsoDateTimeParser::parseLocalTime,
                s -> LocalTime.parse(s, DateTimeFormatter.ISO_LOCAL_TIME));
    }

    @Test
    public void localDate() {
        _verify(List.of(DATES), IsoDateTimeParser::parseLocalDate,
                s -> LocalDate.parse(s, DateTimeFormatter.ISO_LOCAL_DATE));
        // Invalid days of month must be left for regular parsing to report
        for (String str : new String[] { "2023-02-29", "2024-02-30", "2100-02-29",
                "2024-04-31", "2024-06-31", "2024-09-31", "2024-11-31", "2024-01-32",
                "2024-00-10", "2024-13-10", "2024-01-00" }) {
            assertNull(IsoDateTimeParser.parseLocalDate(str), "Input: " + str);
        }
    }

    @Test
    public void localDateTime() {
        _verify(_combine(DATES, "T", TIMES), IsoDateTimeParser::parseLocalDateTime,
                s -> LocalDateTime.parse(s, DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    @Test
    public void offsetTime() {
        _verify(_combine(TIMES, "", OFFSETS), IsoDateTimeParser::parseOffsetTime,
                s -> OffsetTime.parse(s, DateTimeFormatter.ISO_OFFSET_TIME));
    }

    @Test
    public void offsetDateTime() {
        final String[] dates = { "0000-01-01", "1970-01-01", "2024-02-29", "9999-12-31" };
        _verify(_combine(_combine(dates, "T", TIMES).toArray(new String[0]), "", OFFSETS),
                IsoDateTimeParser::parseOffsetDateTime,
                s -> OffsetDateTime.from(DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(s)));
    }

    @Test
    public void zonedDateTime() {
        // Includes local date-times in gaps and overlaps of zones
        final String[] dateTimes = { "2026-03-29T01:30:00", "2026-10-25T01:30:00.5",
                "2026-03-08T02:30", "2026-11-01T01:30:15.123456789", "1970-01-01T00:00:00" };
        final String[] offsets = { "Z", "+01:00", "-05:00", "+01:02:03" };
        _verify(_combine(_combine(dateTimes, "", offsets).toArray(new String[0]), "", ZONE_SUFFIXES),
                IsoDateTimeParser::parseZonedDateTime,
                s -> ZonedDateTime.from(DateTimeFormatter.ISO_ZONED_DATE_TIME.parse(s)));
        // Offset-based zone ids are not handled
        for (String zone : new String[] { "[+01:00]", "[Z]", "[UTC+01:00]", "[GMT-5]",
                "[UT+1]", "[utc]", "[Europe/Nowhere]", "[]" }) {
            String str = "2026-03-29T01:30:00+01:00" + zone;
            assertNull(IsoDateTimeParser.parseZonedDateTime(str), "Input: " + str);
        }
    }

    @Test
    public void instant() {
        List<String> valid = new ArrayList<>();
        for (String str : _dateTimes()) {
            // seconds are not optional for `Instant`
            if (str.length() >= 19) {
                valid.add(str + "Z");
            }
        }
        _verify(valid, IsoDateTimeParser::parseInstant,
                s -> Instant.from(DateTimeFormatter.ISO_INSTANT.parse(s)));
        assertNull(IsoDateTimeParser.parseInstant("2026-12-02T10:15Z"));
        assertNull(IsoDateTimeParser.parseInstant("2026-12-02T10:15:30+01:00"));
    }

    @Test
    public void year() {
        _verify(List.of("0000", "0001", "0999", "1970", "2026", "9999"),
                IsoDateTimeParser::parseYear, s -> Year.parse(s));
    }

    @Test
    public void yearMonth() {
        // Formatter that `YearMonthDeserializer` uses by default
        final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("u-MM");
        _verify(List.of("0000-01", "0001-12", "1970-01", "2026-12", "9999-06"),
                IsoDateTimeParser::parseYearMonth, s -> YearMonth.parse(s, formatter));
        // and one that `YearMonthKeyDeserializer` uses
        _verify(List.of("0000-01", "0001-12", "1970-01", "2026-12", "9999-06"),
                IsoDateTimeParser::parseYearMonth, s -> YearMonth.parse(s));
    }

    @Test
    public void monthDay() {
        _verify(List.of("--01-01", "--02-28", "--02-29", "--04-30", "--06-30", "--09-30",
                "--11-30", "--12-31", "--07-04"),
                IsoDateTimeParser::parseMonthDay, s -> MonthDay.parse(s));
        for (String str : new String[] { "--02-30", "--04-31", "--06-31", "--09-31",
                "--11-31", "--01-32", "--00-01", "--13-01", "--01-00" }) {
            assertNull(IsoDateTimeParser.parseMonthDay(str), "Input: " + str);
        }
    }

    @Test
    public void duration() {
        _verify(List.of("PT0S", "PT1S", "PT0.5S", "PT0.000000001S", "PT1.123456789S",
                "PT10M", "PT15H", "P2D", "P2DT3H", "P2DT3H4M", "P2DT3H4M5S", "P2DT5.25S",
                "PT55890H14M23S", "PT3H5S", "PT4M0.001S", "P0D", "PT0H0M0S",
                "P999999999999D", "PT999999999999H999999999999M999999999999.999999999S"),
                IsoDateTimeParser::parseDuration, s -> Duration.parse(s));
        // Valid, but not handled by optimized parsing
        for (String str : new String[] { "PT-1S", "-PT1S", "P-1D", "PT+1H", "pt1s",
                "PT1,5S", "PT1234567890123S" }) {
            assertNull(IsoDateTimeParser.parseDuration(str), "Input: " + str);
            assertNotNull(Duration.parse(str));
        }
    }

    @Test
    public void period() {
        _verify(List.of("P0D", "P1D", "P1M", "P1Y", "P1Y2M", "P1Y2M3D", "P2M3D", "P1Y3D",
                "P3Y3M3D", "P999999999Y999999999M999999999D", "P0Y0M0D", "P10Y11M28D"),
                IsoDateTimeParser::parsePeriod, s -> Period.parse(s));
        // Valid, but not handled by optimized parsing
        for (String str : new String[] { "P2W", "P1Y2W3D", "P-1D", "-P1D", "p1d", "P+1Y" }) {
            assertNull(IsoDateTimeParser.parsePeriod(str), "Input: " + str);
            assertNotNull(Period.parse(str));
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private static String[] _dateTimes() {
        return _combine(DATES, "T", TIMES).toArray(new String[0]);
    }

    private static List<String> _combine(String[] first, String separator, String[] second) {
        List<String> result = new ArrayList<>(first.length * second.length);
        for (String a : first) {
            for (String b : second) {
                result.add(a + separator + b);
            }
        }
        return result;
    }

    /**
     * @param valid Valid input that optimized parsing is expected to handle
     * @param optimized Parsing method under test
     * @param regular Regular JDK parsing that the method is alternative for
     */
    private static <T> void _verify(List<String> valid,
            CharParser<T> optimized, Function<String, T> regular)
    {
        for (String str : valid) {
            T exp = regular.apply(str);
            T actual = _parse(optimized, str);
            assertNotNull(actual, "Should handle input: " + str);
            assertEquals(exp, actual, "Input: " + str);

            // Then variations: (almost) all are invalid and should not be handled; but
            // whatever is handled must have same result as regular parsing
            _verifyVariation(str, "", optimized, regular);
            for (int i = 0; i <= str.length(); ++i) {
                final String prefix = str.substring(0, i);
                if (i < str.length()) {
                    // deletion
                    _verifyVariation(str, prefix + str.substring(i + 1), optimized, regular);
                }
                for (int j = 0; j < MUTATION_CHARS.length(); ++j) {
                    final char c = MUTATION_CHARS.charAt(j);
                    // insertion
                    _verifyVariation(str, prefix + c + str.substring(i), optimized, regular);
                    if (i < str.length()) {
                        // replacement
                        _verifyVariation(str, prefix + c + str.substring(i + 1), optimized, regular);
                    }
                }
            }
            // truncation
            for (int i = 1; i < str.length(); ++i) {
                _verifyVariation(str, str.substring(0, i), optimized, regular);
            }
        }
    }

    // Signature of `char[]` taking parse methods
    @FunctionalInterface
    private interface CharParser<T> {
        T parse(char[] buf, int offset, int len);
    }

    /**
     * Parses given input both from an array that contains nothing else (so that
     * any access beyond the end fails), and from the middle of a bigger one, where
     * surrounding content must not have any effect.
     */
    private static <T> T _parse(CharParser<T> parser, String str)
    {
        final T result = parser.parse(str.toCharArray(), 0, str.length());
        final String prefix = "12:3";
        final char[] padded = (prefix + str + "0:59.1Z[UTC]1D2S").toCharArray();
        assertEquals(result, parser.parse(padded, prefix.length(), str.length()),
                "Should get same result from middle of a buffer, input: '" + str + "'");
        return result;
    }

    private static <T> void _verifyVariation(String base, String variation,
            CharParser<T> optimized, Function<String, T> regular)
    {
        final T actual;
        try {
            actual = _parse(optimized, variation);
        } catch (RuntimeException e) {
            throw new AssertionError("Optimized parsing must not fail, did for '"
                    + variation + "' (variation of '" + base + "'): " + e, e);
        }
        if (actual != null) {
            final T exp;
            try {
                exp = regular.apply(variation);
            } catch (DateTimeException e) {
                throw new AssertionError("Optimized parsing accepted '" + variation
                        + "' (variation of '" + base + "'), as " + actual
                        + "; regular parsing fails with: " + e, e);
            }
            assertEquals(exp, actual, "Input: '" + variation + "' (variation of '" + base + "')");
        }
    }
}
