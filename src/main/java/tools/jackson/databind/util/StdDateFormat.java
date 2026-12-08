package tools.jackson.databind.util;

import java.text.DateFormat;
import java.text.FieldPosition;
import java.text.ParseException;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.core.io.NumberInput;

/**
 * Jackson's internal {@link DateFormat} implementation used by standard Date
 * serializers and deserializers to implement default behavior: does <b>NOT</b>
 * fully implement all aspects expected by {@link DateFormat} and as a consequence
 * <b>SHOULD NOT</b> to be used by code outside core Jackson databind functionality.
 * In particular, {@code ParsePosition} argument of {@link #parse(String, ParsePosition)}
 * and {@link #format(Date, StringBuffer, FieldPosition)} methods is fully ignored;
 * Jackson itself never calls these methods.
 * For serialization defaults to using
 * an ISO-8601 compliant format (format String "yyyy-MM-dd'T'HH:mm:ss.SSSX")
 * and for deserialization, both ISO-8601 and RFC-1123.
 *<br>
 * Note that `X` in format String refers to ISO-8601 timezone offset notation which produces
 * values like "-08:00" -- that is, full minute/hour combo without colon, not using `Z`
 * as alias for "+00:00".
 *<p>
 * Note also that to enable use of colon in timezone offset is possible by using method
 * {@link #withColonInTimeZone} for creating new differently configured format instance.
 */
@SuppressWarnings("serial")
public class StdDateFormat
    extends DateFormat
{
    private final static long MILLIS_PER_DAY = 24 * 60 * 60 * 1000L;

    // Optimized handling (which does not use `Calendar`) is only used for years
    // 1583 to 9999: that is, after Gregorian calendar cut-over, and 4 digits

    private final static int MIN_OPTIMIZED_YEAR = 1583;

    private final static long MIN_OPTIMIZED_TIMESTAMP =
            LocalDate.of(MIN_OPTIMIZED_YEAR, 1, 1).toEpochDay() * MILLIS_PER_DAY;

    private final static long MAX_OPTIMIZED_TIMESTAMP =
            (LocalDate.of(9999, 12, 31).toEpochDay() + 1) * MILLIS_PER_DAY - 1;

    // Length of what optimized formatting may produce: "yyyy-MM-ddTHH:mm:ss.SSS+HH:mm"
    private final static int MAX_OPTIMIZED_LENGTH = 29;

    // Marker used by optimized parsing to indicate input was not handled
    private final static long NOT_PARSED = Long.MIN_VALUE;

    /**
     * Maximum number of characters formatting of a {@link Date} can produce: needed
     * when using {@link #format(Date, char[], int)}.
     *
     * @since 3.4
     */
    public final static int MAX_FORMATTED_LENGTH = 40;

    protected final static String PATTERN_PLAIN_STR = "\\d\\d\\d\\d[-]\\d\\d[-]\\d\\d";

    protected final static Pattern PATTERN_PLAIN = Pattern.compile(PATTERN_PLAIN_STR);

    // [databind#5429]: Extended year format (4+ digits, optional +/- prefix)
    protected final static String PATTERN_YEAR_STR = "(?:[+-]?\\d{4,})";

    protected final static Pattern PATTERN_ISO8601;
    static {
        Pattern p = null;
        try {
            p = Pattern.compile(PATTERN_YEAR_STR + "[-]\\d\\d[-]\\d\\d"
                    +"[T]\\d\\d[:]\\d\\d(?:[:]\\d\\d)?" // hours, minutes, optional seconds
                    +"(\\.\\d+)?" // optional second fractions
                    +"(Z|[+-]\\d\\d(?:[:]?\\d\\d)?)?" // optional timeoffset/Z
            );
        } catch (Exception t) {
            throw new RuntimeException(t);
        }
        PATTERN_ISO8601 = p;
    }

    /**
     * Defines a commonly used date format that conforms
     * to ISO-8601 date formatting standard, when it includes basic undecorated
     * timezone definition.
     */
    public final static String DATE_FORMAT_STR_ISO8601 = "yyyy-MM-dd'T'HH:mm:ss.SSSX";

    /**
     * ISO-8601 with just the Date part, no time: needed for error messages
     */
    protected final static String DATE_FORMAT_STR_PLAIN = "yyyy-MM-dd";

    /**
     * This constant defines the date format specified by
     * RFC 1123 / RFC 822. Used for parsing via `SimpleDateFormat` as well as
     * error messages.
     */
    protected final static String DATE_FORMAT_STR_RFC1123 = "EEE, dd MMM yyyy HH:mm:ss zzz";

    /**
     * For error messages we'll also need a list of all formats.
     */
    protected final static String[] ALL_FORMATS = new String[] {
        DATE_FORMAT_STR_ISO8601,
        "yyyy-MM-dd'T'HH:mm:ss.SSS", // ISO-8601 but no timezone
        DATE_FORMAT_STR_RFC1123,
        DATE_FORMAT_STR_PLAIN
    };

    /**
     * By default we use UTC for everything
     */
    protected final static TimeZone DEFAULT_TIMEZONE;
    static {
        DEFAULT_TIMEZONE = TimeZone.getTimeZone("UTC");
    }

    protected final static Locale DEFAULT_LOCALE = Locale.US;

    // 01-Sep-2026, franz1981: [databind#6182] Built lazily, not in <clinit>: constructing a
    //   SimpleDateFormat reaches DecimalFormatSymbols, which calls String.charAt on the
    //   locale per-mille sign -- a UTF-16 String. String.charAt has one process-wide
    //   MethodData and C2 prunes its isLatin1 branch only at a zero UTF-16 count, so that
    //   one call leaves a cold StringUTF16.charAt in every ASCII charAt loop compiled
    //   later, including UTF8JsonGenerator._writeStringSegment. MapperBuilder's <clinit>
    //   references StdDateFormat.instance, so building an ObjectMapper was enough to
    //   trigger it. Only parseAsRFC1123() reads this.
    private static final class RFC1123Holder {
        /* Let's construct "blueprint" date format instance: cannot be used
         * as is, due to thread-safety issues, but can be used for constructing
         * actual instances more cheaply (avoids re-parsing).
         */
        static final DateFormat DATE_FORMAT_RFC1123;
        static {
            // Another important thing: let's force use of default timezone for
            // baseline DataFormat objects
            DATE_FORMAT_RFC1123 = new SimpleDateFormat(DATE_FORMAT_STR_RFC1123, DEFAULT_LOCALE);
            DATE_FORMAT_RFC1123.setTimeZone(DEFAULT_TIMEZONE);
        }
    }

    /**
     * A singleton instance can be used for cloning purposes, as a blueprint of sorts.
     */
    public final static StdDateFormat instance = new StdDateFormat();

    /**
     * Blueprint "Calendar" instance for use during formatting. Cannot be used as is,
     * due to thread-safety issues, but can be used for constructing actual instances
     * more cheaply by cloning.
     */
    protected static final Calendar CALENDAR = new GregorianCalendar(DEFAULT_TIMEZONE, DEFAULT_LOCALE);

    /**
     * Caller may want to explicitly override timezone to use; if so,
     * we will have non-null value here.
     */
    protected transient TimeZone _timezone;

    protected final Locale _locale;

    /**
     * Explicit override for leniency, if specified.
     *<p>
     * Cannot be `final` because {@link #setLenient(boolean)} returns
     * `void`.
     */
    protected Boolean _lenient;

    /**
     * Lazily instantiated calendar used by this instance for serialization ({@link #format(Date)}).
     */
    private transient Calendar _calendar;

    private transient DateFormat _formatRFC1123;

    /**
     * Whether the TZ offset must be formatted with a colon between hours and minutes ({@code HH:mm} format)
     *<p>
     * NOTE: default changed to `true` in Jackson 3.0; was `false` earlier.
     */
    protected boolean _tzSerializedWithColon = true;

    /**
     * Whether zero timezone offset should be serialized as "Z" (true, default in 3.x)
     * or as numeric offset "+00:00"/"+0000" (false, legacy 2.x behavior).
     *<p>
     * NOTE: Applies to ALL timezones with zero offset, not just UTC TimeZone ID.
     *<p>
     * Default is {@code true} in Jackson 3.0; was effectively {@code false} in 2.x.
     *
     * @since 3.1
     */
    protected boolean _writeZeroOffsetAsZ = true;

    /*
    /**********************************************************************
    /* Life cycle, accessing singleton "standard" formats
    /**********************************************************************
     */

    public StdDateFormat() {
        // NOTE: _timezone intentionally left null (means "use default when needed")
        // Default 3.x behavior: colon in offset ("+HH:mm") and "Z" for zero offset
        this(null, DEFAULT_LOCALE, null, true, true);
    }

    protected StdDateFormat(TimeZone tz, Locale loc, Boolean lenient,
            boolean formatTzOffsetWithColon) {
        this(tz, loc, lenient, formatTzOffsetWithColon, true);
    }

    /**
     * @since 3.1
     */
    protected StdDateFormat(TimeZone tz, Locale loc, Boolean lenient,
            boolean formatTzOffsetWithColon, boolean writeZeroOffsetAsZ) {
        _timezone = tz;
        _locale = loc;
        _lenient = lenient;
        _tzSerializedWithColon = formatTzOffsetWithColon;
        _writeZeroOffsetAsZ = writeZeroOffsetAsZ;
    }

    public static TimeZone getDefaultTimeZone() {
        return DEFAULT_TIMEZONE;
    }

    /**
     * Method used for creating a new instance with specified timezone;
     * if no timezone specified, defaults to the default timezone (UTC).
     */
    public StdDateFormat withTimeZone(TimeZone tz) {
        if (tz == null) {
            tz = DEFAULT_TIMEZONE;
        }
        if ((tz == _timezone) || tz.equals(_timezone)) {
            return this;
        }
        return new StdDateFormat(tz, _locale, _lenient, _tzSerializedWithColon, _writeZeroOffsetAsZ);
    }

    /**
     * "Mutant factory" method that will return an instance that uses specified
     * {@code Locale}:
     * either {@code this} instance (if setting would not change), or newly
     * constructed instance with different {@code Locale} to use.
     */
    public StdDateFormat withLocale(Locale loc) {
        if (loc.equals(_locale)) {
            return this;
        }
        return new StdDateFormat(_timezone, loc, _lenient, _tzSerializedWithColon, _writeZeroOffsetAsZ);
    }

    /**
     * "Mutant factory" method that will return an instance that has specified leniency
     * setting: either {@code this} instance (if setting would not change), or newly
     * constructed instance.
     */
    public StdDateFormat withLenient(Boolean b) {
        if (_equals(b, _lenient)) {
            return this;
        }
        return new StdDateFormat(_timezone, _locale, b, _tzSerializedWithColon, _writeZeroOffsetAsZ);
    }

    /**
     * "Mutant factory" method that will return an instance that has specified
     * handling of colon when serializing timezone (timezone either written
     * like {@code +0500} or {@code +05:00}):
     * either {@code this} instance (if setting would not change), or newly
     * constructed instance with desired setting for colon inclusion.
     *<p>
     * NOTE: does NOT affect deserialization as colon is optional accepted
     * but not required -- put another way, either serialization is accepted
     * by this class.
     */
    public StdDateFormat withColonInTimeZone(boolean b) {
        if (_tzSerializedWithColon == b) {
            return this;
        }
        return new StdDateFormat(_timezone, _locale, _lenient, b, _writeZeroOffsetAsZ);
    }

    /**
     * "Mutant factory" method that returns an instance that controls whether
     * zero timezone offset is serialized as "Z" ({@code true}) or as numeric
     * offset "+00:00"/"+0000" ({@code false}).
     *<p>
     * NOTE: Applies to ALL timezones with zero offset, not just UTC TimeZone ID.
     *<p>
     * When writing numeric offset, the colon inclusion is controlled by
     * {@link #withColonInTimeZone(boolean)}.
     *
     * @since 3.1
     */
    public StdDateFormat withZeroOffsetAsZ(boolean b) {
        if (_writeZeroOffsetAsZ == b) {
            return this;
        }
        return new StdDateFormat(_timezone, _locale, _lenient,
                _tzSerializedWithColon, b);
    }

    @Override
    public StdDateFormat clone() {
        // Although there isn't that much state to share, we do need to
        // orchestrate a bit, mostly since timezones may be changed
        return new StdDateFormat(_timezone, _locale, _lenient, _tzSerializedWithColon, _writeZeroOffsetAsZ);
    }

    /*
    /**********************************************************************
    /* Public API, configuration
    /**********************************************************************
     */

    @Override
    public TimeZone getTimeZone() {
        return _timezone;
    }

    @Override
    public void setTimeZone(TimeZone tz)
    {
        // DateFormats are timezone-specific (via Calendar contained),
        // so need to reset instances if timezone changes:
        if (!tz.equals(_timezone)) {
            _clearFormats();
            _timezone = tz;
        }
    }

    /**
     * Need to override since we need to keep track of leniency locally,
     * and not via underlying {@link Calendar} instance like base class
     * does.
     */
    @Override
    public void setLenient(boolean enabled) {
        Boolean newValue = Boolean.valueOf(enabled);
        if (!_equals(newValue, _lenient)) {
            _lenient = newValue;
            // and since leniency settings may have been used:
            _clearFormats();
        }
    }

    @Override
    public boolean isLenient() {
        // default is, I believe, true
        return (_lenient == null) || _lenient;
    }

    /**
     * Accessor for checking whether this instance would include colon
     * within timezone serialization or not: if {code true}, timezone offset
     * is serialized like {@code -06:00}; if {code false} as {@code -0600}.
     *<p>
     * NOTE: only relevant for serialization (formatting), as deserialization
     * (parsing) always accepts optional colon but does not require it, regardless
     * of this setting.
     *
     * @return {@code true} if a colon is to be inserted between the hours and minutes
     * of the TZ offset when serializing as String; otherwise {@code false}
     */
    public boolean isColonIncludedInTimeZone() {
        return _tzSerializedWithColon;
    }

    /*
    /**********************************************************************
    /* Public API, parsing
    /**********************************************************************
     */

    @Override
    public Date parse(String dateStr) throws ParseException
    {
        dateStr = dateStr.trim();
        ParsePosition pos = new ParsePosition(0);
        Date dt = _parseDate(dateStr, pos);
        if (dt != null) {
            return dt;
        }
        StringBuilder sb = new StringBuilder();
        for (String f : ALL_FORMATS) {
            if (sb.length() > 0) {
                sb.append("\", \"");
            } else {
                sb.append('"');
            }
            sb.append(f);
        }
        sb.append('"');
        throw new ParseException
            ("Cannot parse date \"%s\": not compatible with any of standard forms (%s)".formatted(
                dateStr, sb.toString()), pos.getErrorIndex());
    }

    // 24-Jun-2017, tatu: I don't think this ever gets called. So could... just not implement?
    @Override
    public Date parse(String dateStr, ParsePosition pos)
    {
        try {
            return _parseDate(dateStr, pos);
        } catch (ParseException e) {
            // may look weird but this is what `DateFormat` suggest to do...
        }
        return null;
    }

    protected Date _parseDate(String dateStr, ParsePosition pos) throws ParseException
    {
        if (looksLikeISO8601(dateStr)) { // also includes "plain"
            return parseAsISO8601(dateStr, pos);
        }
        // Also consider "stringified" simple time stamp
        int i = dateStr.length();
        while (--i >= 0) {
            char ch = dateStr.charAt(i);
            if (ch < '0' || ch > '9') {
                // 07-Aug-2013, tatu: And [databind#267] points out that negative numbers should also work
                if (i > 0 || ch != '-') {
                    break;
                }
            }
        }
        if ((i < 0)
            // let's just assume negative numbers are fine (can't be RFC-1123 anyway); check length for positive
                && (dateStr.charAt(0) == '-' || NumberInput.inLongRange(dateStr, false))) {
            return _parseDateFromLong(dateStr, pos);
        }
        // Otherwise, fall back to using RFC 1123. NOTE: call will NOT throw, just returns `null`
        return parseAsRFC1123(dateStr, pos);
    }

    /*
    /**********************************************************************
    /* Public API, writing
    /**********************************************************************
     */

    @Override
    public StringBuffer format(Date date, StringBuffer toAppendTo,
            FieldPosition fieldPosition)
    {
        TimeZone tz = _timezone;
        if (tz == null) {
            tz = DEFAULT_TIMEZONE;
        }
        _format(tz, _locale, date, toAppendTo);
        return toAppendTo;
    }

    /**
     * Alternative to {@link #format(Date)} that writes output directly into given
     * buffer, without constructing intermediate objects.
     *
     * @param date Value to format
     * @param buf Buffer to write formatted value in; must have room for at least
     *    {@link #MAX_FORMATTED_LENGTH} characters, starting from {@code offset}
     * @param offset Offset of the first character to write
     *
     * @return Offset after the last character written
     *
     * @since 3.4
     */
    public int format(Date date, char[] buf, int offset)
    {
        final TimeZone tz = (_timezone == null) ? DEFAULT_TIMEZONE : _timezone;
        final long timestamp = date.getTime();
        final int tzOffset = tz.getOffset(timestamp);
        final long localTimestamp = timestamp + tzOffset;
        if ((localTimestamp >= MIN_OPTIMIZED_TIMESTAMP) && (localTimestamp <= MAX_OPTIMIZED_TIMESTAMP)) {
            return _formatOptimized(localTimestamp, tzOffset, buf, offset);
        }
        // Otherwise regular handling
        final String str = format(date);
        str.getChars(0, str.length(), buf, offset);
        return offset + str.length();
    }

    protected void _format(TimeZone tz, Locale loc, Date date,
            StringBuffer buffer)
    {
        // Optimized handling for the common case: use of `Calendar` is slow
        final long timestamp = date.getTime();
        int offset = tz.getOffset(timestamp);
        final long localTimestamp = timestamp + offset;
        if ((localTimestamp >= MIN_OPTIMIZED_TIMESTAMP) && (localTimestamp <= MAX_OPTIMIZED_TIMESTAMP)) {
            final char[] buf = new char[MAX_OPTIMIZED_LENGTH];
            buffer.append(buf, 0, _formatOptimized(localTimestamp, offset, buf, 0));
            return;
        }

        Calendar cal = _getCalendar(tz);
        cal.setTime(date);
        // [databind#2167]: handle range beyond [1, 9999]
        final int year = cal.get(Calendar.YEAR);

        // Assuming GregorianCalendar, special handling needed for BCE (aka BC)
        if (cal.get(Calendar.ERA) == GregorianCalendar.BC) {
            _formatBCEYear(buffer, year);
        } else {
            if (year > 9999) {
                // 22-Nov-2018, tatu: Handling beyond 4-digits is not well specified wrt ISO-8601, but
                //   it seems that plus prefix IS mandated. Padding is an open question, but since agreeement
                //   for max length would be needed, we ewould need to limit to arbitrary length
                //   like five digits (erroring out if beyond or padding to that as minimum).
                //   Instead, let's just print number out as is and let decoder try to make sense of it.
                buffer.append('+');
            }
            pad4(buffer, year);
        }
        buffer.append('-');
        pad2(buffer, cal.get(Calendar.MONTH) + 1);
        buffer.append('-');
        pad2(buffer, cal.get(Calendar.DAY_OF_MONTH));
        buffer.append('T');
        pad2(buffer, cal.get(Calendar.HOUR_OF_DAY));
        buffer.append(':');
        pad2(buffer, cal.get(Calendar.MINUTE));
        buffer.append(':');
        pad2(buffer, cal.get(Calendar.SECOND));
        buffer.append('.');
        pad3(buffer, cal.get(Calendar.MILLISECOND));

        _formatOffset(buffer, tz.getOffset(cal.getTimeInMillis()));
    }

    private void _formatOffset(StringBuffer buffer, int offset)
    {
        if (offset != 0) {
            _appendOffset(buffer, offset);
        } else {
            // [databind#3284]: Allow legacy format via _writeZeroOffsetAsZ toggle
            if (_writeZeroOffsetAsZ) {
                // 06-Mar-2020, tatu: Jackson versions 2.x forced use of numeric offset even
                //    for Zulu; for 3.0 `Z` is used.
                buffer.append('Z');
            } else {
                _appendOffset(buffer, 0);
            }
        }
    }

    /**
     * Optimized alternative to use of {@link Calendar} for writing date, time and
     * offset, for timestamps in range where calculation is simple.
     *
     * @param localTimestamp Timestamp to write, with timezone offset already added
     * @param tzOffset Timezone offset, in milliseconds
     *
     * @return Offset after the last character written (at most
     *    {@code MAX_OPTIMIZED_LENGTH} characters are written)
     */
    private int _formatOptimized(long localTimestamp, int tzOffset, char[] buf, int offset)
    {
        final LocalDate date = LocalDate.ofEpochDay(Math.floorDiv(localTimestamp, MILLIS_PER_DAY));
        int msecs = (int) Math.floorMod(localTimestamp, MILLIS_PER_DAY);
        final int year = date.getYear();
        _write2D(buf, offset, year / 100);
        _write2D(buf, offset + 2, year % 100);
        buf[offset + 4] = '-';
        _write2D(buf, offset + 5, date.getMonthValue());
        buf[offset + 7] = '-';
        _write2D(buf, offset + 8, date.getDayOfMonth());
        buf[offset + 10] = 'T';
        _write2D(buf, offset + 11, msecs / 3_600_000);
        buf[offset + 13] = ':';
        msecs %= 3_600_000;
        _write2D(buf, offset + 14, msecs / 60_000);
        buf[offset + 16] = ':';
        msecs %= 60_000;
        _write2D(buf, offset + 17, msecs / 1000);
        buf[offset + 19] = '.';
        msecs %= 1000;
        buf[offset + 20] = (char) ('0' + (msecs / 100));
        _write2D(buf, offset + 21, msecs % 100);
        offset += 23;

        // And then offset: same logic as in `_formatOffset()`
        if ((tzOffset == 0) && _writeZeroOffsetAsZ) {
            buf[offset++] = 'Z';
            return offset;
        }
        final int totalMinutes = tzOffset / (60 * 1000);
        buf[offset++] = (tzOffset < 0) ? '-' : '+';
        _write2D(buf, offset, Math.abs(totalMinutes / 60));
        offset += 2;
        if (_tzSerializedWithColon) {
            buf[offset++] = ':';
        }
        _write2D(buf, offset, Math.abs(totalMinutes % 60));
        return offset + 2;
    }

    private static void _write2D(char[] buf, int offset, int value) {
        buf[offset] = (char) ('0' + (value / 10));
        buf[offset + 1] = (char) ('0' + (value % 10));
    }

    /**
     * Helper to append timezone offset in +HH:mm or +HHmm format.
     * Reused for both zero and non-zero offsets.
     *
     * @param buffer destination buffer
     * @param offsetMillis offset in milliseconds; truncated to whole minutes (as per original logic)
     */
    private void _appendOffset(StringBuffer buffer, int offsetMillis) {
        // Simplified calculation: divide once, then extract hours/minutes
        int totalMinutes = offsetMillis / (60 * 1000);
        int hours = Math.abs(totalMinutes / 60);
        int minutes = Math.abs(totalMinutes % 60);
        buffer.append(offsetMillis < 0 ? '-' : '+');
        pad2(buffer, hours);
        if (_tzSerializedWithColon) {
            buffer.append(':');
        }
        pad2(buffer, minutes);
    }

    protected void _formatBCEYear(StringBuffer buffer, int bceYearNoSign) {
        // Ok. First of all, BCE 1 output (given as value `1` in era BCE) needs to become
        // "+0000", but rest (from `2` up, in that era) need minus sign.
        if (bceYearNoSign == 1) {
            buffer.append("+0000");
            return;
        }
        final int isoYear = bceYearNoSign - 1;
        buffer.append('-');
        // as with CE, 4 digit variant needs padding; beyond that not (although that part is
        // open to debate, needs agreement with receiver)
        // But `pad4()` deals with "big" numbers now so:
        pad4(buffer, isoYear);
    }

    private static void pad2(StringBuffer buffer, int value) {
        int tens = value / 10;
        if (tens == 0) {
            buffer.append('0');
        } else {
            buffer.append((char) ('0' + tens));
            value -= 10 * tens;
        }
        buffer.append((char) ('0' + value));
    }

    private static void pad3(StringBuffer buffer, int value) {
        int h = value / 100;
        if (h == 0) {
            buffer.append('0');
        } else {
            buffer.append((char) ('0' + h));
            value -= (h * 100);
        }
        pad2(buffer, value);
    }

    private static void pad4(StringBuffer buffer, int value) {
        int h = value / 100;
        if (h == 0) {
            buffer.append('0').append('0');
        } else {
            if (h > 99) { // [databind#2167]: handle above 9999 correctly
                buffer.append(h);
            } else {
                pad2(buffer, h);
            }
            value -= (100 * h);
        }
        pad2(buffer, value);
    }

    /*
    /**********************************************************************
    /* Std overrides
    /**********************************************************************
     */

    @Override
    public String toString() {
        return "DateFormat %s: (timezone: %s, locale: %s, lenient: %s)".formatted(
                getClass().getName(), _timezone, _locale, _lenient);
    }

    public String toPattern() { // same as SimpleDateFormat
        StringBuilder sb = new StringBuilder(100);
        sb.append("[one of: '")
            .append(DATE_FORMAT_STR_ISO8601)
            .append("', '")
            .append(DATE_FORMAT_STR_RFC1123)
            .append("' (")
            ;
        sb.append(Boolean.FALSE.equals(_lenient) ?
                "strict" : "lenient")
            .append(")]");
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return (o == this);
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }

    /*
    /**********************************************************************
    /* Helper methods, parsing
    /**********************************************************************
     */

    /**
     * Helper method used to figure out if input looks like valid
     * ISO-8601 string.
     */
    protected boolean looksLikeISO8601(String dateStr)
    {
        if (dateStr.length() >= 7) { // really need 10, but...
            final char c = dateStr.charAt(0);
            // [databind#5429]: extended year may have +/- prefix
            if (c == '+' || c == '-') {
                // [databind#5729] avoid stringified timestamps
                if (_isAllDigits(dateStr, 1)) {
                    return false;
                }
                return (dateStr.length() >= 11)
                    && Character.isDigit(dateStr.charAt(1));
            }
            return Character.isDigit(c)
                && Character.isDigit(dateStr.charAt(3))
                && dateStr.charAt(4) == '-'
                && Character.isDigit(dateStr.charAt(5));
        }
        return false;
    }

    // @since 2.21.2 (for [databind#5729])
    private static boolean _isAllDigits(String str, int offset)
    {
        final int len = str.length();
        for (int i = offset; i < len; ++i) {
            if (!Character.isDigit(str.charAt(i))) {
                return false;
            }
        }
        // return false if no digits past leading sign
        return (offset < len);
    }

    private Date _parseDateFromLong(String longStr, ParsePosition pos) throws ParseException
    {
        long ts;
        try {
            ts = NumberInput.parseLong(longStr);
        } catch (NumberFormatException e) {
            throw new ParseException("Timestamp value %s out of 64-bit value range".formatted(longStr),
                    pos.getErrorIndex());
        }
        return new Date(ts);
    }

    protected Date parseAsISO8601(String dateStr, ParsePosition pos)
        throws ParseException
    {
        // Optimized handling for common valid cases; anything else is left for
        // regular handling (which also takes care of error reporting)
        final long timestamp = _parseAsISO8601Optimized(dateStr);
        if (timestamp != NOT_PARSED) {
            return new Date(timestamp);
        }
        try {
            return _parseAsISO8601(dateStr, pos);
        } catch (IllegalArgumentException e) {
            throw new ParseException("Cannot parse date \"%s\", problem: %s".formatted(
                    dateStr, e.getMessage()),
                    pos.getErrorIndex());
        }
    }

    /**
     * Optimized alternative to {@link #_parseAsISO8601} (which uses regular expressions
     * and {@link Calendar}) for the most common valid forms:
     * {@code yyyy-MM-dd} and {@code yyyy-MM-ddTHH:mm[:ss[.SSS]]}, latter optionally
     * followed by {@code Z} or offset ({@code +HH}, {@code +HHmm} or {@code +HH:mm}).
     * Without {@code Z} or offset, only if timezone to use is UTC.
     *
     * @return Timestamp parsed; or {@link #NOT_PARSED} if input is not one of
     *    forms handled, or has values out of range
     */
    private long _parseAsISO8601Optimized(String str)
    {
        final int len = str.length();
        if ((len < 10) || (str.charAt(4) != '-') || (str.charAt(7) != '-')) {
            return NOT_PARSED;
        }
        final int year = (_parse2DChecked(str, 0) * 100) + _parse2DChecked(str, 2);
        final int month = _parse2DChecked(str, 5);
        final int day = _parse2DChecked(str, 8);
        // NOTE: negative value for any non-digit means year is below minimum too
        if ((year < MIN_OPTIMIZED_YEAR) || (month < 1) || (month > 12) || (day < 1)
                || ((day > 28) && (day > YearMonth.of(year, month).lengthOfMonth()))) {
            return NOT_PARSED;
        }
        long timestamp = LocalDate.of(year, month, day).toEpochDay() * MILLIS_PER_DAY;
        int i = 10;
        if (len > 10) {
            if ((len < 16) || (str.charAt(10) != 'T') || (str.charAt(13) != ':')) {
                return NOT_PARSED;
            }
            final int hour = _parse2DChecked(str, 11);
            final int minute = _parse2DChecked(str, 14);
            if ((hour < 0) || (hour > 23) || (minute < 0) || (minute > 59)) {
                return NOT_PARSED;
            }
            int seconds = 0;
            int msecs = 0;
            i = 16;
            if ((len >= 19) && (str.charAt(16) == ':')) {
                seconds = _parse2DChecked(str, 17);
                if ((seconds < 0) || (seconds > 59)) {
                    return NOT_PARSED;
                }
                i = 19;
                if ((len > 19) && (str.charAt(19) == '.')) {
                    // 1 to 9 digits; ones beyond milliseconds ignored
                    int weight = 100;
                    int d;
                    while ((++i < len) && ((d = str.charAt(i) - '0') >= 0) && (d <= 9)) {
                        msecs += (weight * d);
                        weight /= 10;
                    }
                    final int digits = i - 20;
                    if ((digits == 0) || (digits > 9)) {
                        return NOT_PARSED;
                    }
                }
            }
            timestamp += (((hour * 60L) + minute) * 60L + seconds) * 1000L + msecs;
        }
        if (i == len) {
            // No offset: only handled for UTC (no need to resolve local time)
            final TimeZone tz = _timezone;
            if ((tz == null) || (tz == DEFAULT_TIMEZONE) || "UTC".equals(tz.getID())) {
                return timestamp;
            }
            return NOT_PARSED;
        }
        final char c = str.charAt(i);
        final int offsetLen = len - i;
        if (c == 'Z') {
            return (offsetLen == 1) ? timestamp : NOT_PARSED;
        }
        if ((c != '+') && (c != '-')) {
            return NOT_PARSED;
        }
        int offsetMinutes = 0;
        if (offsetLen == 5) { // "+HHmm"
            offsetMinutes = _parse2DChecked(str, i + 3);
        } else if (offsetLen == 6) { // "+HH:mm"
            if (str.charAt(i + 3) != ':') {
                return NOT_PARSED;
            }
            offsetMinutes = _parse2DChecked(str, i + 4);
        } else if (offsetLen != 3) { // "+HH"
            return NOT_PARSED;
        }
        final int offsetHours = _parse2DChecked(str, i + 1);
        // Limit on hours is to stay within what `Calendar` accepts
        if ((offsetHours < 0) || (offsetHours > 12) || (offsetMinutes < 0) || (offsetMinutes > 59)) {
            return NOT_PARSED;
        }
        final long offset = ((offsetHours * 60L) + offsetMinutes) * 60_000L;
        return (c == '-') ? (timestamp + offset) : (timestamp - offset);
    }

    // @return Value of 2 digits at given index; or negative number (below -1000)
    //   if either is not an ASCII digit
    private static int _parse2DChecked(String str, int index) {
        final int d1 = str.charAt(index) - '0';
        final int d2 = str.charAt(index + 1) - '0';
        if ((d1 < 0) || (d1 > 9) || (d2 < 0) || (d2 > 9)) {
            return -100_000;
        }
        return (10 * d1) + d2;
    }

    protected Date _parseAsISO8601(String dateStr, ParsePosition bogus)
        throws IllegalArgumentException, ParseException
    {
        final int totalLen = dateStr.length();
        // actually, one short-cut: if we end with "Z", must be UTC
        TimeZone tz = DEFAULT_TIMEZONE;
        if ((_timezone != null) && ('Z' != dateStr.charAt(totalLen-1))) {
            tz = _timezone;
        }
        Calendar cal = _getCalendar(tz);
        cal.clear();
        String formatStr;
        if (totalLen <= 10) {
            Matcher m = PATTERN_PLAIN.matcher(dateStr);
            if (m.matches()) {
                int year = _parse4D(dateStr, 0);
                int month = _parse2D(dateStr, 5)-1;
                int day = _parse2D(dateStr, 8);

                cal.set(year, month, day, 0, 0, 0);
                cal.set(Calendar.MILLISECOND, 0);
                return cal.getTime();
            }
            formatStr = DATE_FORMAT_STR_PLAIN;
        } else {
            Matcher m = PATTERN_ISO8601.matcher(dateStr);
            if (m.matches()) {
                // [databind#5429]: handle extended year (5+ digits with optional +/- prefix)
                // by locating where year ends (first hyphen for year-month separator)
                int yearEnd = (dateStr.charAt(0) == '-') ? dateStr.indexOf('-', 1) : dateStr.indexOf('-');
                int year = (yearEnd <= 4) ? _parse4D(dateStr, 0)
                        : Integer.parseInt(dateStr.substring(0, yearEnd));
                final int offset = yearEnd - 4; // adjustment for extended year
                int month = _parse2D(dateStr, 5 + offset)-1;
                int day = _parse2D(dateStr, 8 + offset);
                int hour = _parse2D(dateStr, 11 + offset);
                int minute = _parse2D(dateStr, 14 + offset);
                int seconds = ((totalLen > (16 + offset)) && dateStr.charAt(16 + offset) == ':')
                        ? _parse2D(dateStr, 17 + offset) : 0;

                // Important! START with optional time zone; otherwise Calendar will explode
                int start = m.start(2);
                int end = m.end(2);
                int len = end-start;
                if (len > 1) { // 0 -> none, 1 -> 'Z'
                    // NOTE: first char is sign; then 2 digits, then optional colon, optional 2 digits
                    int offsetSecs = _parse2D(dateStr, start+1) * 3600; // hours
                    if (len >= 5) {
                        offsetSecs += _parse2D(dateStr, end-2) * 60; // minutes
                    }
                    if (dateStr.charAt(start) == '-') {
                        offsetSecs *= -1000;
                    } else {
                        offsetSecs *= 1000;
                    }
                    cal.set(Calendar.ZONE_OFFSET, offsetSecs);
                    // 23-Jun-2017, tatu: Not sure why, but this appears to be needed too:
                    cal.set(Calendar.DST_OFFSET, 0);
                }

                cal.set(year, month, day, hour, minute, seconds);

                // Optional milliseconds
                start = m.start(1) + 1;
                end = m.end(1);
                int msecs = 0;
                if (start >= end) { // no fractional
                    cal.set(Calendar.MILLISECOND, 0);
                } else {
                    // first char is '.', but rest....
                    msecs = 0;
                    final int fractLen = end-start;
                    switch (fractLen) {
                    default: // [databind#1745] Allow longer fractions... for now, cap at nanoseconds tho

                        if (fractLen > 9) { // only allow up to nanos
                            throw new ParseException(String.format(
                                    "Cannot parse date \"%s\": invalid fractional seconds '%s'; can use at most 9 digits",
                                    dateStr, m.group(1).substring(1)
                            ), start);
                        }
                        // fall through
                    case 3:
                        msecs += (dateStr.charAt(start+2) - '0');
                    case 2:
                        msecs += 10 * (dateStr.charAt(start+1) - '0');
                    case 1:
                        msecs += 100 * (dateStr.charAt(start) - '0');
                        break;
                    case 0:
                        break;
                    }
                    cal.set(Calendar.MILLISECOND, msecs);
                }
                return cal.getTime();
            }
            formatStr = DATE_FORMAT_STR_ISO8601;
        }

        throw new ParseException
        ("Cannot parse date \"%s\": while it seems to fit format '%s', parsing fails (leniency? %s)".formatted(
                dateStr, formatStr, _lenient),
                // [databind#1742]: Might be able to give actual location, some day, but for now
                //  we can't give anything more indicative
                0);
    }

    private static int _parse4D(String str, int index) {
        return (1000 * (str.charAt(index) - '0'))
                + (100 * (str.charAt(index+1) - '0'))
                + (10 * (str.charAt(index+2) - '0'))
                + (str.charAt(index+3) - '0');
    }

    private static int _parse2D(String str, int index) {
        return (10 * (str.charAt(index) - '0'))
                + (str.charAt(index+1) - '0');
    }

    protected Date parseAsRFC1123(String dateStr, ParsePosition pos)
    {
        if (_formatRFC1123 == null) {
            _formatRFC1123 = _cloneFormat(RFC1123Holder.DATE_FORMAT_RFC1123, DATE_FORMAT_STR_RFC1123,
                    _timezone, _locale, _lenient);
        }
        return _formatRFC1123.parse(dateStr, pos);
    }

    /*
    /**********************************************************************
    /* Helper methods, other
    /**********************************************************************
     */

    private final static DateFormat _cloneFormat(DateFormat df, String format,
            TimeZone tz, Locale loc, Boolean lenient)
    {
        if (!loc.equals(DEFAULT_LOCALE)) {
            df = new SimpleDateFormat(format, loc);
            df.setTimeZone((tz == null) ? DEFAULT_TIMEZONE : tz);
        } else {
            df = (DateFormat) df.clone();
            if (tz != null) {
                df.setTimeZone(tz);
            }
        }
        if (lenient != null) {
            df.setLenient(lenient.booleanValue());
        }
        return df;
    }

    protected void _clearFormats() {
        _formatRFC1123 = null;
    }

    protected Calendar _getCalendar(TimeZone tz) {
        Calendar cal = _calendar;
        if (cal == null ) {
            _calendar = cal = (Calendar)CALENDAR.clone();
        }
        if (!cal.getTimeZone().equals(tz) ) {
            cal.setTimeZone(tz);
        }
        cal.setLenient(isLenient());
        return cal;
    }

    protected static <T> boolean _equals(T value1, T value2) {
        if (value1 == value2) {
            return true;
        }
        return (value1 != null) && value1.equals(value2);
    }
}
