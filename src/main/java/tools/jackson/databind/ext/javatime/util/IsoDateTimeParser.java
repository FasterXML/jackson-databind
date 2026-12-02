package tools.jackson.databind.ext.javatime.util;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Optimized parsers for the common, valid forms of default (ISO-8601) textual
 * representations of {@code java.time} types: general-purpose
 * {@link java.time.format.DateTimeFormatter} (and regular expressions used by
 * {@code Duration.parse()} and {@code Period.parse()}) are much slower.
 *<p>
 * Methods come in two variants: ones that take {@code char[]} (with offset and
 * length), for use directly on parser's text buffer, and ones that take
 * {@code String}.
 *<p>
 * All methods only accept a strict subset of what the regular JDK parsing
 * accepts, for which the result is known to be the same, and return {@code null}
 * for anything else (including invalid input): caller MUST then use the regular
 * parsing, which also takes care of all error reporting. In particular, only
 * 4-digit non-negative years, upper-case designators ({@code T}, {@code Z},
 * {@code P}) and ASCII digits are handled.
 *
 * @since 3.4
 */
public final class IsoDateTimeParser
{
    private IsoDateTimeParser() { }

    /*
    /**********************************************************************
    /* Public API
    /**********************************************************************
     */

    /**
     * Handles {@code HH:mm}, {@code HH:mm:ss} and {@code HH:mm:ss.f} (1 to 9
     * fraction digits); subset of {@code DateTimeFormatter.ISO_LOCAL_TIME}.
     */
    public static LocalTime parseLocalTime(char[] buf, int offset, int len)
    {
        return _time(buf, offset, offset + len);
    }

    public static LocalTime parseLocalTime(String str) {
        return parseLocalTime(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code yyyy-MM-dd}; subset of {@code DateTimeFormatter.ISO_LOCAL_DATE}.
     */
    public static LocalDate parseLocalDate(char[] buf, int offset, int len)
    {
        return (len == 10) ? _date(buf, offset) : null;
    }

    public static LocalDate parseLocalDate(String str) {
        return parseLocalDate(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles date and time (as per {@code parseLocalDate} and {@code parseLocalTime})
     * separated by {@code T}; subset of {@code DateTimeFormatter.ISO_LOCAL_DATE_TIME}.
     */
    public static LocalDateTime parseLocalDateTime(char[] buf, int offset, int len)
    {
        return _dateTime(buf, offset, offset + len);
    }

    public static LocalDateTime parseLocalDateTime(String str) {
        return parseLocalDateTime(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles time (as per {@code parseLocalTime}) followed by offset, either {@code Z},
     * {@code +HH:mm} or {@code +HH:mm:ss}; subset of {@code DateTimeFormatter.ISO_OFFSET_TIME}.
     */
    public static OffsetTime parseOffsetTime(char[] buf, int offset, int len)
    {
        final int end = offset + len;
        final int offsetStart = _offsetStart(buf, offset + 5, end);
        if (offsetStart < 0) {
            return null;
        }
        final LocalTime time = _time(buf, offset, offsetStart);
        if (time == null) {
            return null;
        }
        final ZoneOffset zoneOffset = _offset(buf, offsetStart, end);
        return (zoneOffset == null) ? null : OffsetTime.of(time, zoneOffset);
    }

    public static OffsetTime parseOffsetTime(String str) {
        return parseOffsetTime(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles date-time (as per {@code parseLocalDateTime}) followed by offset (as per
     * {@code parseOffsetTime}); subset of {@code DateTimeFormatter.ISO_OFFSET_DATE_TIME}.
     */
    public static OffsetDateTime parseOffsetDateTime(char[] buf, int offset, int len)
    {
        final int end = offset + len;
        final int offsetStart = _offsetStart(buf, offset + 16, end);
        if (offsetStart < 0) {
            return null;
        }
        final LocalDateTime dateTime = _dateTime(buf, offset, offsetStart);
        if (dateTime == null) {
            return null;
        }
        final ZoneOffset zoneOffset = _offset(buf, offsetStart, end);
        return (zoneOffset == null) ? null : OffsetDateTime.of(dateTime, zoneOffset);
    }

    public static OffsetDateTime parseOffsetDateTime(String str) {
        return parseOffsetDateTime(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles date-time and offset (as per {@code parseOffsetDateTime}), optionally
     * followed by region-based zone id in square brackets; subset of
     * {@code DateTimeFormatter.ISO_ZONED_DATE_TIME}.
     */
    public static ZonedDateTime parseZonedDateTime(char[] buf, int offset, int len)
    {
        final int end = offset + len;
        final int offsetStart = _offsetStart(buf, offset + 16, end);
        if (offsetStart < 0) {
            return null;
        }
        int offsetEnd = end;
        ZoneId zone = null;
        if (buf[end - 1] == ']') {
            offsetEnd = offsetStart + 1;
            while (buf[offsetEnd] != '[') {
                if (++offsetEnd == end) {
                    return null;
                }
            }
            zone = _regionZone(new String(buf, offsetEnd + 1, end - offsetEnd - 2));
            if (zone == null) {
                return null;
            }
        }
        final LocalDateTime dateTime = _dateTime(buf, offset, offsetStart);
        if (dateTime == null) {
            return null;
        }
        final ZoneOffset zoneOffset = _offset(buf, offsetStart, offsetEnd);
        if (zoneOffset == null) {
            return null;
        }
        // Same as what `ZonedDateTime.from()` does with parsed results: offset
        // determines the instant, zone (if any) is then applied to that
        return ZonedDateTime.ofInstant(dateTime, zoneOffset, (zone == null) ? zoneOffset : zone);
    }

    public static ZonedDateTime parseZonedDateTime(String str) {
        return parseZonedDateTime(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code yyyy-MM-ddTHH:mm:ss} with optional fraction (1 to 9 digits),
     * followed by {@code Z}; subset of {@code DateTimeFormatter.ISO_INSTANT}.
     */
    public static Instant parseInstant(char[] buf, int offset, int len)
    {
        final int end = offset + len - 1;
        // Unlike with other types, seconds are not optional
        if ((len < 20) || (buf[end] != 'Z')) {
            return null;
        }
        final LocalDateTime dateTime = _dateTime(buf, offset, end);
        return (dateTime == null) ? null : dateTime.toInstant(ZoneOffset.UTC);
    }

    public static Instant parseInstant(String str) {
        return parseInstant(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code yyyy}; subset of what {@code Year.parse()} accepts.
     */
    public static Year parseYear(char[] buf, int offset, int len)
    {
        if (len != 4) {
            return null;
        }
        final int year = _parse4Digits(buf, offset);
        return (year < 0) ? null : Year.of(year);
    }

    public static Year parseYear(String str) {
        return parseYear(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code yyyy-MM}; subset of what {@code YearMonth.parse()} accepts.
     */
    public static YearMonth parseYearMonth(char[] buf, int offset, int len)
    {
        if ((len != 7) || (buf[offset + 4] != '-')) {
            return null;
        }
        final int year = _parse4Digits(buf, offset);
        final int month = _parse2Digits(buf, offset + 5);
        if ((year < 0) || (month < 1) || (month > 12)) {
            return null;
        }
        return YearMonth.of(year, month);
    }

    public static YearMonth parseYearMonth(String str) {
        return parseYearMonth(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code --MM-dd}; subset of what {@code MonthDay.parse()} accepts.
     */
    public static MonthDay parseMonthDay(char[] buf, int offset, int len)
    {
        if ((len != 7) || (buf[offset] != '-') || (buf[offset + 1] != '-')
                || (buf[offset + 4] != '-')) {
            return null;
        }
        final int month = _parse2Digits(buf, offset + 2);
        final int day = _parse2Digits(buf, offset + 5);
        if ((month < 1) || (month > 12) || (day < 1)
                || (day > Month.of(month).maxLength())) {
            return null;
        }
        return MonthDay.of(month, day);
    }

    public static MonthDay parseMonthDay(String str) {
        return parseMonthDay(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code PnDTnHnMn.nS} where all numbers are unsigned, and each section
     * is optional (as per ISO-8601); subset of what {@code Duration.parse()} accepts.
     */
    public static Duration parseDuration(char[] buf, int offset, int len)
    {
        final int end = offset + len;
        if ((len < 3) || (buf[offset] != 'P')) {
            return null;
        }
        long seconds = 0L;
        int nanos = 0;
        boolean inTime = false;
        // Sections must be in order: 1 = days, 2 = hours, 3 = minutes, 4 = seconds
        int lastSection = 0;
        int i = offset + 1;

        while (i < end) {
            if (buf[i] == 'T') {
                // only one allowed, and must be followed by something
                if (inTime || (++i == end)) {
                    return null;
                }
                inTime = true;
                continue;
            }
            final int numberStart = i;
            long number = 0L;
            int d;
            while ((i < end) && ((d = buf[i] - '0') >= 0) && (d <= 9)) {
                number = (number * 10) + d;
                ++i;
            }
            // Limit on digits is to prevent any chance of overflow
            if ((i == numberStart) || ((i - numberStart) > 12) || (i == end)) {
                return null;
            }
            final int section;
            switch (buf[i++]) {
            case 'D':
                if (inTime) {
                    return null;
                }
                section = 1;
                number *= 86400L;
                break;
            case 'H':
                section = 2;
                number *= 3600L;
                break;
            case 'M':
                section = 3;
                number *= 60L;
                break;
            case 'S':
                section = 4;
                break;
            case '.':
                {
                    final int fractionStart = i;
                    while ((i < end) && ((d = buf[i] - '0') >= 0) && (d <= 9)) {
                        nanos = (nanos * 10) + d;
                        if ((++i - fractionStart) > 9) {
                            return null;
                        }
                    }
                    if ((i == fractionStart) || (i == end) || (buf[i++] != 'S')) {
                        return null;
                    }
                    for (int j = i - 1 - fractionStart; j < 9; ++j) {
                        nanos *= 10;
                    }
                }
                section = 4;
                break;
            default:
                return null;
            }
            if ((section <= lastSection) || ((section > 1) && !inTime)) {
                return null;
            }
            lastSection = section;
            seconds += number;
        }
        return (lastSection == 0) ? null : Duration.ofSeconds(seconds, nanos);
    }

    public static Duration parseDuration(String str) {
        return parseDuration(str.toCharArray(), 0, str.length());
    }

    /**
     * Handles {@code PnYnMnD} where all numbers are unsigned, and each section
     * is optional; subset of what {@code Period.parse()} accepts.
     */
    public static Period parsePeriod(char[] buf, int offset, int len)
    {
        final int end = offset + len;
        if ((len < 3) || (buf[offset] != 'P')) {
            return null;
        }
        int years = 0, months = 0, days = 0;
        // Sections must be in order: 1 = years, 2 = months, 3 = days
        int lastSection = 0;
        int i = offset + 1;

        while (i < end) {
            final int numberStart = i;
            int number = 0;
            int d;
            while ((i < end) && ((d = buf[i] - '0') >= 0) && (d <= 9)) {
                number = (number * 10) + d;
                // Limit on digits is to prevent overflow
                if ((++i - numberStart) > 9) {
                    return null;
                }
            }
            if ((i == numberStart) || (i == end)) {
                return null;
            }
            final int section;
            switch (buf[i++]) {
            case 'Y':
                section = 1;
                years = number;
                break;
            case 'M':
                section = 2;
                months = number;
                break;
            case 'D':
                section = 3;
                days = number;
                break;
            default: // including weeks ('W')
                return null;
            }
            if (section <= lastSection) {
                return null;
            }
            lastSection = section;
        }
        return Period.of(years, months, days);
    }

    public static Period parsePeriod(String str) {
        return parsePeriod(str.toCharArray(), 0, str.length());
    }

    /*
    /**********************************************************************
    /* Internal helper methods
    /**********************************************************************
     */

    // Date from 10 characters starting at given offset (caller ensures they exist)
    private static LocalDate _date(char[] str, int offset)
    {
        final int year = _parse4Digits(str, offset);
        final int month = _parse2Digits(str, offset + 5);
        final int day = _parse2Digits(str, offset + 8);
        if ((year < 0) || (month < 1) || (month > 12) || (day < 1)
                || (str[offset + 4] != '-') || (str[offset + 7] != '-')) {
            return null;
        }
        if ((day > 28) && (day > _lastDayOfMonth(year, month))) {
            return null;
        }
        return LocalDate.of(year, month, day);
    }

    private static int _lastDayOfMonth(int year, int month)
    {
        switch (month) {
        case 2:
            return Year.isLeap(year) ? 29 : 28;
        case 4:
        case 6:
        case 9:
        case 11:
            return 30;
        default:
            return 31;
        }
    }

    // Time from characters in range [start, end)
    private static LocalTime _time(char[] str, int start, int end)
    {
        final int len = end - start;
        if ((len != 5) && (len != 8) && ((len < 10) || (len > 18))) {
            return null;
        }
        final int hour = _parse2Digits(str, start);
        final int minute = _parse2Digits(str, start + 3);
        if ((hour < 0) || (hour > 23) || (minute < 0) || (minute > 59)
                || (str[start + 2] != ':')) {
            return null;
        }
        if (len == 5) {
            return LocalTime.of(hour, minute);
        }
        final int second = _parse2Digits(str, start + 6);
        if ((second < 0) || (second > 59) || (str[start + 5] != ':')) {
            return null;
        }
        if (len == 8) {
            return LocalTime.of(hour, minute, second);
        }
        if (str[start + 8] != '.') {
            return null;
        }
        int nanos = 0;
        for (int i = start + 9; i < end; ++i) {
            final int d = str[i] - '0';
            if ((d < 0) || (d > 9)) {
                return null;
            }
            nanos = (nanos * 10) + d;
        }
        for (int i = len; i < 18; ++i) {
            nanos *= 10;
        }
        return LocalTime.of(hour, minute, second, nanos);
    }

    // Date, 'T', time from characters in range [start, end)
    private static LocalDateTime _dateTime(char[] str, int start, int end)
    {
        if (((end - start) < 16) || (str[start + 10] != 'T')) {
            return null;
        }
        final LocalDate date = _date(str, start);
        if (date == null) {
            return null;
        }
        final LocalTime time = _time(str, start + 11, end);
        return (time == null) ? null : LocalDateTime.of(date, time);
    }

    // Index of the first character that may start an offset, at or after `from`;
    // or -1 if none
    private static int _offsetStart(char[] str, int from, int end)
    {
        for (int i = from; i < end; ++i) {
            final char c = str[i];
            if ((c == 'Z') || (c == '+') || (c == '-')) {
                return i;
            }
        }
        return -1;
    }

    // Offset from characters in range [start, end): "Z", "+HH:mm" or "+HH:mm:ss"
    private static ZoneOffset _offset(char[] str, int start, int end)
    {
        final int len = end - start;
        final char sign = str[start];
        if (len == 1) {
            return (sign == 'Z') ? ZoneOffset.UTC : null;
        }
        if (((len != 6) && (len != 9)) || ((sign != '+') && (sign != '-'))
                || (str[start + 3] != ':')) {
            return null;
        }
        final int hours = _parse2Digits(str, start + 1);
        final int minutes = _parse2Digits(str, start + 4);
        int seconds = 0;
        if (len == 9) {
            seconds = _parse2Digits(str, start + 7);
            if (str[start + 6] != ':') {
                return null;
            }
        }
        if ((hours < 0) || (minutes < 0) || (minutes > 59) || (seconds < 0) || (seconds > 59)) {
            return null;
        }
        // Maximum is 18 hours
        if ((hours > 18) || ((hours == 18) && ((minutes | seconds) != 0))) {
            return null;
        }
        final int total = (hours * 3600) + (minutes * 60) + seconds;
        return ZoneOffset.ofTotalSeconds((sign == '-') ? -total : total);
    }

    // Only region-based ids ("Europe/Paris", "UTC") are handled; not offset-based
    // ones ("+01:00", "UTC+01:00", "GMT-5")
    private static ZoneId _regionZone(String id)
    {
        if (id.isEmpty()) {
            return null;
        }
        final char c = id.charAt(0);
        if (((c < 'A') || (c > 'Z')) && ((c < 'a') || (c > 'z'))) {
            return null;
        }
        if ((id.startsWith("UT") || id.startsWith("GMT"))
                && !id.equals("UTC") && !id.equals("GMT") && !id.equals("UT")) {
            return null;
        }
        try {
            final ZoneId zone = ZoneId.of(id);
            return (zone instanceof ZoneOffset) ? null : zone;
        } catch (DateTimeException e) {
            return null;
        }
    }

    // @return Value of the 2 digits at given offset, or -1 if they are not ASCII digits
    private static int _parse2Digits(char[] str, int offset)
    {
        final int d1 = str[offset] - '0';
        final int d2 = str[offset + 1] - '0';
        if ((d1 < 0) || (d1 > 9) || (d2 < 0) || (d2 > 9)) {
            return -1;
        }
        return (d1 * 10) + d2;
    }

    // @return Value of the 4 digits at given offset, or -1 if they are not ASCII digits
    private static int _parse4Digits(char[] str, int offset)
    {
        final int hi = _parse2Digits(str, offset);
        final int lo = _parse2Digits(str, offset + 2);
        return ((hi < 0) || (lo < 0)) ? -1 : (hi * 100) + lo;
    }
}
