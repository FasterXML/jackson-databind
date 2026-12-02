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
    public static LocalTime parseLocalTime(String str) {
        return _time(str, 0, str.length());
    }

    /**
     * Handles {@code yyyy-MM-dd}; subset of {@code DateTimeFormatter.ISO_LOCAL_DATE}.
     */
    public static LocalDate parseLocalDate(String str) {
        return (str.length() == 10) ? _date(str, 0) : null;
    }

    /**
     * Handles date and time (as per {@link #parseLocalDate} and {@link #parseLocalTime})
     * separated by {@code T}; subset of {@code DateTimeFormatter.ISO_LOCAL_DATE_TIME}.
     */
    public static LocalDateTime parseLocalDateTime(String str) {
        return _dateTime(str, str.length());
    }

    /**
     * Handles time (as per {@link #parseLocalTime}) followed by offset, either {@code Z},
     * {@code +HH:mm} or {@code +HH:mm:ss}; subset of {@code DateTimeFormatter.ISO_OFFSET_TIME}.
     */
    public static OffsetTime parseOffsetTime(String str)
    {
        final int len = str.length();
        final int offsetStart = _offsetStart(str, 5, len);
        if (offsetStart < 0) {
            return null;
        }
        final LocalTime time = _time(str, 0, offsetStart);
        if (time == null) {
            return null;
        }
        final ZoneOffset offset = _offset(str, offsetStart, len);
        return (offset == null) ? null : OffsetTime.of(time, offset);
    }

    /**
     * Handles date-time (as per {@link #parseLocalDateTime}) followed by offset (as per
     * {@link #parseOffsetTime}); subset of {@code DateTimeFormatter.ISO_OFFSET_DATE_TIME}.
     */
    public static OffsetDateTime parseOffsetDateTime(String str)
    {
        final int len = str.length();
        final int offsetStart = _offsetStart(str, 16, len);
        if (offsetStart < 0) {
            return null;
        }
        final LocalDateTime dateTime = _dateTime(str, offsetStart);
        if (dateTime == null) {
            return null;
        }
        final ZoneOffset offset = _offset(str, offsetStart, len);
        return (offset == null) ? null : OffsetDateTime.of(dateTime, offset);
    }

    /**
     * Handles date-time and offset (as per {@link #parseOffsetDateTime}), optionally
     * followed by region-based zone id in square brackets; subset of
     * {@code DateTimeFormatter.ISO_ZONED_DATE_TIME}.
     */
    public static ZonedDateTime parseZonedDateTime(String str)
    {
        final int len = str.length();
        final int offsetStart = _offsetStart(str, 16, len);
        if (offsetStart < 0) {
            return null;
        }
        int offsetEnd = len;
        ZoneId zone = null;
        if (str.charAt(len - 1) == ']') {
            offsetEnd = str.indexOf('[', offsetStart);
            if (offsetEnd < 0) {
                return null;
            }
            zone = _regionZone(str.substring(offsetEnd + 1, len - 1));
            if (zone == null) {
                return null;
            }
        }
        final LocalDateTime dateTime = _dateTime(str, offsetStart);
        if (dateTime == null) {
            return null;
        }
        final ZoneOffset offset = _offset(str, offsetStart, offsetEnd);
        if (offset == null) {
            return null;
        }
        // Same as what `ZonedDateTime.from()` does with parsed results: offset
        // determines the instant, zone (if any) is then applied to that
        return ZonedDateTime.ofInstant(dateTime, offset, (zone == null) ? offset : zone);
    }

    /**
     * Handles {@code yyyy-MM-ddTHH:mm:ss} with optional fraction (1 to 9 digits),
     * followed by {@code Z}; subset of {@code DateTimeFormatter.ISO_INSTANT}.
     */
    public static Instant parseInstant(String str)
    {
        final int end = str.length() - 1;
        // Unlike with other types, seconds are not optional
        if ((end < 19) || (str.charAt(end) != 'Z')) {
            return null;
        }
        final LocalDateTime dateTime = _dateTime(str, end);
        return (dateTime == null) ? null : dateTime.toInstant(ZoneOffset.UTC);
    }

    /**
     * Handles {@code yyyy}; subset of what {@code Year.parse()} accepts.
     */
    public static Year parseYear(String str)
    {
        if (str.length() != 4) {
            return null;
        }
        final int year = _parse4Digits(str, 0);
        return (year < 0) ? null : Year.of(year);
    }

    /**
     * Handles {@code yyyy-MM}; subset of what {@code YearMonth.parse()} accepts.
     */
    public static YearMonth parseYearMonth(String str)
    {
        if ((str.length() != 7) || (str.charAt(4) != '-')) {
            return null;
        }
        final int year = _parse4Digits(str, 0);
        final int month = _parse2Digits(str, 5);
        if ((year < 0) || (month < 1) || (month > 12)) {
            return null;
        }
        return YearMonth.of(year, month);
    }

    /**
     * Handles {@code --MM-dd}; subset of what {@code MonthDay.parse()} accepts.
     */
    public static MonthDay parseMonthDay(String str)
    {
        if ((str.length() != 7) || (str.charAt(0) != '-') || (str.charAt(1) != '-')
                || (str.charAt(4) != '-')) {
            return null;
        }
        final int month = _parse2Digits(str, 2);
        final int day = _parse2Digits(str, 5);
        if ((month < 1) || (month > 12) || (day < 1)
                || (day > Month.of(month).maxLength())) {
            return null;
        }
        return MonthDay.of(month, day);
    }

    /**
     * Handles {@code PnDTnHnMn.nS} where all numbers are unsigned, and each section
     * is optional (as per ISO-8601); subset of what {@code Duration.parse()} accepts.
     */
    public static Duration parseDuration(String str)
    {
        final int len = str.length();
        if ((len < 3) || (str.charAt(0) != 'P')) {
            return null;
        }
        long seconds = 0L;
        int nanos = 0;
        boolean inTime = false;
        // Sections must be in order: 1 = days, 2 = hours, 3 = minutes, 4 = seconds
        int lastSection = 0;
        int i = 1;

        while (i < len) {
            if (str.charAt(i) == 'T') {
                // only one allowed, and must be followed by something
                if (inTime || (++i == len)) {
                    return null;
                }
                inTime = true;
                continue;
            }
            final int numberStart = i;
            long number = 0L;
            int d;
            while ((i < len) && ((d = str.charAt(i) - '0') >= 0) && (d <= 9)) {
                number = (number * 10) + d;
                ++i;
            }
            // Limit on digits is to prevent any chance of overflow
            if ((i == numberStart) || ((i - numberStart) > 12) || (i == len)) {
                return null;
            }
            final int section;
            switch (str.charAt(i++)) {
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
                    while ((i < len) && ((d = str.charAt(i) - '0') >= 0) && (d <= 9)) {
                        nanos = (nanos * 10) + d;
                        if ((++i - fractionStart) > 9) {
                            return null;
                        }
                    }
                    if ((i == fractionStart) || (i == len) || (str.charAt(i++) != 'S')) {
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

    /**
     * Handles {@code PnYnMnD} where all numbers are unsigned, and each section
     * is optional; subset of what {@code Period.parse()} accepts.
     */
    public static Period parsePeriod(String str)
    {
        final int len = str.length();
        if ((len < 3) || (str.charAt(0) != 'P')) {
            return null;
        }
        int years = 0, months = 0, days = 0;
        // Sections must be in order: 1 = years, 2 = months, 3 = days
        int lastSection = 0;
        int i = 1;

        while (i < len) {
            final int numberStart = i;
            int number = 0;
            int d;
            while ((i < len) && ((d = str.charAt(i) - '0') >= 0) && (d <= 9)) {
                number = (number * 10) + d;
                // Limit on digits is to prevent overflow
                if ((++i - numberStart) > 9) {
                    return null;
                }
            }
            if ((i == numberStart) || (i == len)) {
                return null;
            }
            final int section;
            switch (str.charAt(i++)) {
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

    /*
    /**********************************************************************
    /* Internal helper methods
    /**********************************************************************
     */

    // Date from 10 characters starting at given offset (caller ensures they exist)
    private static LocalDate _date(String str, int offset)
    {
        final int year = _parse4Digits(str, offset);
        final int month = _parse2Digits(str, offset + 5);
        final int day = _parse2Digits(str, offset + 8);
        if ((year < 0) || (month < 1) || (month > 12) || (day < 1)
                || (str.charAt(offset + 4) != '-') || (str.charAt(offset + 7) != '-')) {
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
    private static LocalTime _time(String str, int start, int end)
    {
        final int len = end - start;
        if ((len != 5) && (len != 8) && ((len < 10) || (len > 18))) {
            return null;
        }
        final int hour = _parse2Digits(str, start);
        final int minute = _parse2Digits(str, start + 3);
        if ((hour < 0) || (hour > 23) || (minute < 0) || (minute > 59)
                || (str.charAt(start + 2) != ':')) {
            return null;
        }
        if (len == 5) {
            return LocalTime.of(hour, minute);
        }
        final int second = _parse2Digits(str, start + 6);
        if ((second < 0) || (second > 59) || (str.charAt(start + 5) != ':')) {
            return null;
        }
        if (len == 8) {
            return LocalTime.of(hour, minute, second);
        }
        if (str.charAt(start + 8) != '.') {
            return null;
        }
        int nanos = 0;
        for (int i = start + 9; i < end; ++i) {
            final int d = str.charAt(i) - '0';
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

    // Date, 'T', time from characters in range [0, end)
    private static LocalDateTime _dateTime(String str, int end)
    {
        if ((end < 16) || (str.charAt(10) != 'T')) {
            return null;
        }
        final LocalDate date = _date(str, 0);
        if (date == null) {
            return null;
        }
        final LocalTime time = _time(str, 11, end);
        return (time == null) ? null : LocalDateTime.of(date, time);
    }

    // Index of the first character that may start an offset, at or after `from`;
    // or -1 if none
    private static int _offsetStart(String str, int from, int end)
    {
        for (int i = from; i < end; ++i) {
            final char c = str.charAt(i);
            if ((c == 'Z') || (c == '+') || (c == '-')) {
                return i;
            }
        }
        return -1;
    }

    // Offset from characters in range [start, end): "Z", "+HH:mm" or "+HH:mm:ss"
    private static ZoneOffset _offset(String str, int start, int end)
    {
        final int len = end - start;
        final char sign = str.charAt(start);
        if (len == 1) {
            return (sign == 'Z') ? ZoneOffset.UTC : null;
        }
        if (((len != 6) && (len != 9)) || ((sign != '+') && (sign != '-'))
                || (str.charAt(start + 3) != ':')) {
            return null;
        }
        final int hours = _parse2Digits(str, start + 1);
        final int minutes = _parse2Digits(str, start + 4);
        int seconds = 0;
        if (len == 9) {
            seconds = _parse2Digits(str, start + 7);
            if (str.charAt(start + 6) != ':') {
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
    private static int _parse2Digits(String str, int offset)
    {
        final int d1 = str.charAt(offset) - '0';
        final int d2 = str.charAt(offset + 1) - '0';
        if ((d1 < 0) || (d1 > 9) || (d2 < 0) || (d2 > 9)) {
            return -1;
        }
        return (d1 * 10) + d2;
    }

    // @return Value of the 4 digits at given offset, or -1 if they are not ASCII digits
    private static int _parse4Digits(String str, int offset)
    {
        final int hi = _parse2Digits(str, offset);
        final int lo = _parse2Digits(str, offset + 2);
        return ((hi < 0) || (lo < 0)) ? -1 : (hi * 100) + lo;
    }
}
