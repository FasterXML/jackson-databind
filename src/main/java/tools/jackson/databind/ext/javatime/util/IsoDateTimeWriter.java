package tools.jackson.databind.ext.javatime.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Optimized writers for default (ISO-8601) textual representations of
 * {@code java.time} types for which Jackson would otherwise use general-purpose
 * (and much slower) {@link java.time.format.DateTimeFormatter}.
 *<p>
 * Output is exactly the same as that of the formatter each method is documented
 * to match (which is not always the same as that of {@code toString()} of the type).
 * Methods that take {@code minFractionDigits} write fraction of second with at
 * least that many digits, followed by as many as are needed for full precision:
 * {@code 0} matches standard {@code DateTimeFormatter.ISO_xxx} formatters
 * (no fraction at all if there are no nanoseconds), {@code 3} is used for
 * {@code DateTimeFeature.ALWAYS_WRITE_SUBSECOND_DIGITS}.
 *
 * @since 3.4
 */
public final class IsoDateTimeWriter
{
    /**
     * Maximum number of characters {@link #writeLocalTime} may write.
     */
    public final static int MAX_LOCAL_TIME_LENGTH = 18;

    /**
     * Maximum number of characters {@link #writeLocalDateTime} may write.
     */
    public final static int MAX_LOCAL_DATE_TIME_LENGTH = 16 + 1 + MAX_LOCAL_TIME_LENGTH;

    // Maximum number of characters for offset: "+HH:mm:ss"
    private final static int MAX_OFFSET_LENGTH = 9;

    // Range of "epoch seconds" for years 0000 to 9999
    private final static long MIN_INSTANT_SECONDS = -62167219200L;
    private final static long MAX_INSTANT_SECONDS = 253402300799L;

    private IsoDateTimeWriter() { }

    /*
    /**********************************************************************
    /* Public API
    /**********************************************************************
     */

    /**
     * Writes same output as {@code DateTimeFormatter.ISO_LOCAL_TIME}
     * (if {@code minFractionDigits} is 0).
     *
     * @return Offset after the last character written
     */
    public static int writeLocalTime(LocalTime value, char[] buf, int offset,
            int minFractionDigits)
    {
        offset = _write2Digits(value.getHour(), buf, offset);
        buf[offset++] = ':';
        offset = _write2Digits(value.getMinute(), buf, offset);
        buf[offset++] = ':';
        offset = _write2Digits(value.getSecond(), buf, offset);

        int nanos = value.getNano();
        int digits = 9;
        while ((digits > minFractionDigits) && ((nanos % 10) == 0)) {
            nanos /= 10;
            --digits;
        }
        return _writeFraction(nanos, digits, buf, offset);
    }

    /**
     * Writes same output as {@code DateTimeFormatter.ISO_LOCAL_DATE_TIME}
     * (if {@code minFractionDigits} is 0).
     *
     * @return Offset after the last character written
     */
    public static int writeLocalDateTime(LocalDateTime value, char[] buf, int offset,
            int minFractionDigits)
    {
        offset = _writeLocalDate(value.toLocalDate(), buf, offset);
        buf[offset++] = 'T';
        return writeLocalTime(value.toLocalTime(), buf, offset, minFractionDigits);
    }

    /**
     * Produces same output as {@code DateTimeFormatter.ISO_OFFSET_DATE_TIME}
     * (if {@code minFractionDigits} is 0).
     */
    public static String offsetDateTime(LocalDateTime dateTime, ZoneOffset zoneOffset,
            int minFractionDigits)
    {
        final char[] buf = new char[MAX_LOCAL_DATE_TIME_LENGTH + MAX_OFFSET_LENGTH];
        int offset = writeLocalDateTime(dateTime, buf, 0, minFractionDigits);
        // Id is same as what `DateTimeFormatterBuilder.appendOffsetId()` writes:
        // "Z", "+HH:mm" or "+HH:mm:ss"
        return new String(buf, 0, _writeString(zoneOffset.getId(), buf, offset));
    }

    /**
     * Produces same output as {@code DateTimeFormatter.ISO_ZONED_DATE_TIME}
     * (if {@code minFractionDigits} is 0): that is, one from {@link #offsetDateTime}
     * followed by zone id in square brackets, unless zone is just an offset.
     */
    public static String zonedDateTime(ZonedDateTime value, int minFractionDigits)
    {
        final ZoneId zone = value.getZone();
        final String zoneId = (zone instanceof ZoneOffset) ? null : zone.getId();
        final char[] buf = new char[MAX_LOCAL_DATE_TIME_LENGTH + MAX_OFFSET_LENGTH
                + ((zoneId == null) ? 0 : (zoneId.length() + 2))];
        int offset = writeLocalDateTime(value.toLocalDateTime(), buf, 0, minFractionDigits);
        offset = _writeString(value.getOffset().getId(), buf, offset);
        if (zoneId != null) {
            buf[offset++] = '[';
            offset = _writeString(zoneId, buf, offset);
            buf[offset++] = ']';
        }
        return new String(buf, 0, offset);
    }

    /**
     * Produces same output as {@code Instant.toString()} (which is that of
     * {@code DateTimeFormatter.ISO_INSTANT}: fraction, if any, has 3, 6 or 9
     * digits), or, if {@code alwaysWriteSubSecondDigits} is {@code true},
     * as {@link #offsetDateTime} does for UTC with minimum of 3 fraction digits.
     *
     * @return Textual representation; or {@code null} if value is outside of
     *    years 0000 to 9999 (for which caller needs to use regular handling)
     */
    public static String instant(Instant value, boolean alwaysWriteSubSecondDigits)
    {
        final long seconds = value.getEpochSecond();
        if ((seconds < MIN_INSTANT_SECONDS) || (seconds > MAX_INSTANT_SECONDS)) {
            return null;
        }
        final int nanos = value.getNano();
        final int minFractionDigits;
        if (alwaysWriteSubSecondDigits) {
            minFractionDigits = 3;
        } else if (nanos == 0) {
            minFractionDigits = 0;
        } else if ((nanos % 1_000_000) == 0) {
            minFractionDigits = 3;
        } else {
            minFractionDigits = ((nanos % 1_000) == 0) ? 6 : 9;
        }
        return offsetDateTime(LocalDateTime.ofEpochSecond(seconds, nanos, ZoneOffset.UTC),
                ZoneOffset.UTC, minFractionDigits);
    }

    /*
    /**********************************************************************
    /* Internal helper methods
    /**********************************************************************
     */

    // As per `DateTimeFormatter.ISO_LOCAL_DATE`: year has at least 4 digits, and
    // sign if negative, or if more than 4 digits
    private static int _writeLocalDate(LocalDate value, char[] buf, int offset)
    {
        int year = value.getYear();
        if (year < 0) {
            buf[offset++] = '-';
            year = -year;
        } else if (year > 9999) {
            buf[offset++] = '+';
        }
        if (year > 9999) {
            offset = _writeString(Integer.toString(year), buf, offset);
        } else {
            offset = _write2Digits(year / 100, buf, offset);
            offset = _write2Digits(year % 100, buf, offset);
        }
        buf[offset++] = '-';
        offset = _write2Digits(value.getMonthValue(), buf, offset);
        buf[offset++] = '-';
        return _write2Digits(value.getDayOfMonth(), buf, offset);
    }

    private static int _writeString(String value, char[] buf, int offset)
    {
        value.getChars(0, value.length(), buf, offset);
        return offset + value.length();
    }

    // Writes decimal point and given number of digits; nothing if no digits
    private static int _writeFraction(int value, int digits, char[] buf, int offset)
    {
        if (digits == 0) {
            return offset;
        }
        buf[offset] = '.';
        final int end = offset + 1 + digits;
        for (int i = end; --i > offset; ) {
            buf[i] = (char) ('0' + (value % 10));
            value /= 10;
        }
        return end;
    }

    private static int _write2Digits(int value, char[] buf, int offset)
    {
        buf[offset] = (char) ('0' + (value / 10));
        buf[offset + 1] = (char) ('0' + (value % 10));
        return offset + 2;
    }
}
