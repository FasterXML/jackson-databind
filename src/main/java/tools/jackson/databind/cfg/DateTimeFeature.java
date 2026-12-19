package tools.jackson.databind.cfg;

import tools.jackson.databind.DeserializationContext;

/**
 * Configurable on/off features to configure Date/Time handling.
 * Mostly used to configure
 * Java 8 Time ({@code java.time}) type handling (see
 * {@link tools.jackson.databind.ext.javatime.JavaTimeInitializer})
 * but also to "legacy" ({@link java.util.Date}, {@link java.util.Calendar})
 * and Joda Date/Time.
 */
public enum DateTimeFeature implements DatatypeFeature
{
    /**
     * Feature that specifies whether context provided {@link java.util.TimeZone}
     * ({@link DeserializationContext#getTimeZone()} should be used to adjust Date/Time
     * values on deserialization, even if value itself contains timezone information.
     * If enabled, contextual <code>TimeZone</code> will essentially override any other
     * TimeZone information; if disabled, it will only be used if value itself does not
     * contain any TimeZone information.
     *<p>
     * Note that exact behavior depends on date/time types in question; and specifically
     * JDK type of {@link java.util.Date} does NOT have in-built timezone information
     * so this setting has no effect.
     * Further, while {@link java.util.Calendar} does have this information basic
     * JDK {@link java.text.SimpleDateFormat} is unable to retain parsed zone information,
     * and as a result, {@link java.util.Calendar} will always get context timezone
     * adjustment regardless of this setting.
     *<p>
     * Taking above into account, this feature is supported only by extension modules for
     * Joda and Java 8 date/time datatypes.
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.DeserializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     */
    ADJUST_DATES_TO_CONTEXT_TIME_ZONE(true),

    /**
     * Feature that controls whether stringified numbers (Strings that without
     * quotes would be legal JSON Numbers) may be interpreted as
     * timestamps (enabled) or not (disabled), in case where there is an
     * explicitly defined pattern ({@code DateTimeFormatter}, usually by
     * using {@code @JsonFormat} annotation) for value.
     * <p>
     * Note that when the default pattern is used (no custom pattern defined),
     * stringified numbers are always accepted as timestamps regardless of
     * this feature.
     */
    ALWAYS_ALLOW_STRINGIFIED_DATE_TIMESTAMPS(false),

    /**
     * Feature that determines whether sub-second digits are always written when
     * serializing {@link java.time.Instant}, {@link java.time.OffsetDateTime},
     * {@link java.time.ZonedDateTime} and {@link java.time.LocalDateTime} as
     * ISO-8601 Strings using the default format.
     *<p>
     * When disabled (the default), the JDK-provided ISO formatters are used and
     * a zero sub-second value is omitted altogether -- {@code 2017-09-14T04:28:48Z}
     * -- which means that output width varies with the value, breaking systems
     * that expect fixed-precision timestamps (or that sort timestamps as text).
     *<p>
     * When enabled, at least 3 (millisecond) sub-second digits are always written,
     * zero-padded if necessary -- {@code 2017-09-14T04:28:48.000Z}. Higher precision
     * is preserved: up to 9 digits are written, as many as needed to avoid losing
     * information (but with no trailing zeroes beyond the 3 digit minimum, so
     * {@code 123400000} nanoseconds is written as {@code .1234}).
     *<p>
     * Only affects the default format: an explicit {@code DateTimeFormatter} or
     * a {@link com.fasterxml.jackson.annotation.JsonFormat} pattern takes precedence,
     * as does writing values as numeric timestamps.
     *<p>
     * NOTE: only applies to Date/Time values, and NOT to Date/Time values used as
     * {@link java.util.Map} keys: keys are written by separate key serializers that
     * are not affected by this setting.
     *<p>
     * Note, too, that the very extremes of the {@link java.time.Instant} range
     * (notably {@link java.time.Instant#MIN} and {@link java.time.Instant#MAX}, which
     * fall outside the range of {@link java.time.LocalDate}) cannot be written with
     * Date/Time fields at all, and retain default handling regardless of this setting.
     *<p>
     * Default setting is disabled, for backwards compatibility.
     *
     * @since 3.3
     */
    ALWAYS_WRITE_SUBSECOND_DIGITS(false),

    /**
     * Feature that determines whether {@link java.time.ZoneId} is normalized
     * (via call to {@code java.time.ZoneId#normalized()}) when deserializing
     * types like {@link java.time.ZonedDateTime}.
     *<p>
     * Default setting is enabled, for backwards-compatibility with
     * Jackson 2.15.
     */
    NORMALIZE_DESERIALIZED_ZONE_ID(true),

    /**
     * Feature that determines whether {@link java.time.Month} is serialized as
     * and deserialized expected a zero- ({@code false}) or one-based index ({@code true}).
     * For example, {@code Month.JANUARY} would be serialized as {@code 1} when enabled
     * but as {@code 0} when disabled.
     * Conversely JSON Number {@code 1} would be deserialized as {@code Month.JANUARY}
     * when enabled, but as {@code Month.FEBRUARY} when disabled.
     *<p>
     * Note that this feature only affects numeric representation: if String shape is
     * specified (with {@code @JsonFormat(shape = JsonFormat.Shape.STRING)} or config override),
     * {@link java.time.Month} is serialized as Enum name (like {@code "JANUARY"}) regardless
     * of this setting.
     *<p>
     * Default setting is {@code true}, meaning that Month is serialized using one-based index
     * and deserialized expecting one-based index.
     *<p>
     * NOTE: default setting changed between Jackson 2.x (was {@code false}) and Jackson
     * 3.0 (changed to {@code true}).
     */
    ONE_BASED_MONTHS(true),

    /**
     * Feature that controls whether numeric timestamp values are expected
     * to be written using nanosecond timestamps (enabled) or not (disabled),
     * <b>if and only if</b> datatype supports such resolution.
     * Only newer datatypes (such as Java8 Date/Time) support such resolution --
     * older types (pre-Java8 <b>java.util.Date</b> etc) and Joda do not --
     * and this setting <b>has no effect</b> on such types.
     *<p>
     * If disabled, standard millisecond timestamps are assumed.
     * This is the counterpart to {@link DateTimeFeature#WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS}.
     *<p>
     * This is the global default: it may be overridden per-type or per-property with
     * {@code @JsonFormat} (or config override), either by explicit
     * {@code JsonFormat.Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS}, or
     * (if no such feature is specified) by explicit numeric shape:
     * {@code JsonFormat.Shape.NUMBER_INT} means timestamps are read as milliseconds,
     * {@code JsonFormat.Shape.NUMBER_FLOAT} that they are read as nanoseconds
     * (since 3.3).
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.DeserializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is enabled by default, to support most accurate time values possible (where
     * available).
     */
    READ_DATE_TIMESTAMPS_AS_NANOSECONDS(true),

    /**
     * Feature that determines whether time values with nanosecond precision
     * should have their nanoseconds truncated to milliseconds <b>after</b> deserialization,
     * before returning the value to the caller.
     * <p>
     * When enabled, all {@code java.time} types with nanosecond precision
     * ({@link java.time.Instant}, {@link java.time.LocalDateTime}, {@link java.time.LocalTime},
     * {@link java.time.OffsetDateTime}, {@link java.time.OffsetTime}, {@link java.time.ZonedDateTime},
     * {@link java.time.Duration}) will have nanoseconds beyond millisecond precision cleared
     * (nanoseconds 0-999,999,999 will become 0-999,000,000 in multiples of 1,000,000).
     * <p>
     * This feature works independently of {@link #READ_DATE_TIMESTAMPS_AS_NANOSECONDS}
     * and affects all deserialization paths (numeric timestamps AND textual ISO-8601 strings).
     * <p>
     * Feature is disabled by default to preserve full nanosecond precision.
     *
     * @since 3.1
     */
    TRUNCATE_TO_MSECS_ON_READ(false),

    /**
     * Feature that determines whether time values with nanosecond precision
     * should have their nanoseconds truncated to milliseconds <b>before</b> serialization.
     * <p>
     * When enabled, all {@code java.time} types with nanosecond precision
     * ({@link java.time.Instant}, {@link java.time.LocalDateTime}, {@link java.time.LocalTime},
     * {@link java.time.OffsetDateTime}, {@link java.time.OffsetTime}, {@link java.time.ZonedDateTime},
     * {@link java.time.Duration}) will have nanoseconds beyond millisecond precision cleared
     * before serialization (nanoseconds 0-999,999,999 will become 0-999,000,000 in multiples of 1,000,000).
     * <p>
     * This feature works independently of {@link #WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS}
     * and affects all serialization paths (numeric timestamps AND textual ISO-8601 strings).
     * <p>
     * Feature is disabled by default to preserve full nanosecond precision.
     *
     * @since 3.1
     */
    TRUNCATE_TO_MSECS_ON_WRITE(false),

    /**
     * Feature that determines whether the {@link java.util.TimeZone} of the
     * {@link tools.jackson.databind.DeserializationContext} is used
     * when leniently deserializing {@link java.time.LocalDate} or
     * {@link java.time.LocalDateTime} from the UTC/ISO instant format.
     * <p>
     * Default setting is disabled, for backwards-compatibility with
     * Jackson 2.x.
     */
    USE_TIME_ZONE_FOR_LENIENT_DATE_PARSING(false),

    /**
     * Feature that determines whether Date (and date/time) values
     * (and Date-based things like {@link java.util.Calendar}s) are to be
     * serialized as numeric time stamps ({@code true}),
     * or as textual representation ({@code false}).
     * If textual representation is used, the actual format depends on configuration
     * settings including global defaults and possible per-type and/or per-property
     * {@code @JsonFormat} annotation overrides.
     *<p>
     * For "classic" JDK date types ({@link java.util.Date}, {@link java.util.Calendar})
     * the default formatting is provided by {@link tools.jackson.databind.util.StdDateFormat},
     * and corresponds to format String of "yyyy-MM-dd'T'HH:mm:ss.SSSX"
     * (see {@link java.text.DateFormat} for details of format Strings).
     * For Java 8 ({@code java.time.*}) and Joda Date-time textual format
     * configuration differs, but this feature is still used as global
     * default when choosing between numeric time stamps and textual representation.
     *<p>
     * Note: whether {@link java.util.Map} keys are serialized as Strings
     * or not is controlled using {@link #WRITE_DATE_KEYS_AS_TIMESTAMPS} instead of
     * this feature.
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is disabled by default as of Jackson 3.0 (in 2.x it was enabled),
     * so that date/time are by default serialized as textual values NOT timestamps.
     */
    WRITE_DATES_AS_TIMESTAMPS(false),

    /**
     * Feature that determines whether {@link java.util.Date}s
     * (and sub-types) used as {@link java.util.Map} keys are serialized
     * as time stamps or not (if not, will be serialized as textual values).
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is disabled by default, meaning that Date-valued Map keys are serialized
     * as textual (ISO-8601) values.
     */
    WRITE_DATE_KEYS_AS_TIMESTAMPS(false),

    /**
     * Feature that controls whether numeric timestamp values are
     * to be written using nanosecond timestamps (enabled) or not (disabled);
     * <b>if and only if</b> datatype supports such resolution.
     * Only newer datatypes (such as Java8 Date/Time) support such resolution --
     * older types (pre-Java8 <b>java.util.Date</b> etc) and Joda do not --
     * and this setting <b>has no effect</b> on such types.
     *<p>
     * If disabled, standard millisecond timestamps are assumed.
     * This is the counterpart to {@link DateTimeFeature#READ_DATE_TIMESTAMPS_AS_NANOSECONDS}.
     *<p>
     * This is the global default: it may be overridden per-type or per-property with
     * {@code @JsonFormat} (or config override), either by explicit
     * {@code JsonFormat.Feature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS}, or
     * (if no such feature is specified) by explicit numeric shape:
     * {@code JsonFormat.Shape.NUMBER_INT} means timestamps are written as milliseconds,
     * {@code JsonFormat.Shape.NUMBER_FLOAT} that they are written as nanoseconds
     * (since 3.3).
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is enabled by default, to support most accurate time values possible.
     */
    WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS(true),

    /**
     * Feature that determines whether timezone/offset included in zoned date/time
     * values (note: does NOT {@link java.util.Date} will be overridden if there
     * is an explicitly set context time zone.
     * If disabled, timezone/offset value is used-is; if enabled, context time zone
     * is used instead.
     *<p>
     * Note that this setting only affects "Zoned" date/time values of
     * {@code Java 8 date/time} types -- it will have no effect on old
     * {@link java.util} value handling (of which {@link java.util.Date} has no timezone
     * information and must use contextual timezone, implicit or explicit; and
     * {@link java.util.Calendar} which will always use timezone Calendar value has).
     * Setting is also ignored by Joda date/time values.
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is enabled by default for backwards-compatibility purposes
     * (from Jackson 2.x)
     */
    WRITE_DATES_WITH_CONTEXT_TIME_ZONE(true),

    /**
     * Feature that determines whether date/date-time values should be serialized
     * so that they include timezone id, in cases where type itself contains
     * timezone information. Including this information may lead to compatibility
     * issues because ISO-8601 specification does not define formats that include
     * such information.
     *<p>
     * If enabled, Timezone id should be included using format specified
     * with Java 8 <code>DateTimeFormatter#ISO_ZONED_DATE_TIME</code> definition
     * (for example, '2011-12-03T10:15:30+01:00[Europe/Paris]').
     *<p>
     * Note: setting has no relevance if date/time values are serialized as timestamps.
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is disabled by default, so that zone id is NOT included; rather, timezone
     * offset is used for ISO-8601 compatibility (if any timezone information is
     * included in value).
     */
    WRITE_DATES_WITH_ZONE_ID(false),

    /**
     * Feature that determines whether time values that represents time periods
     * (durations, periods, ranges) are to be serialized by default using
     * a numeric (true) or textual (false) representations. Note that numeric
     * representation may mean either simple number, or an array of numbers,
     * depending on type.
     *<p>
     * Feature used to be one of {@link tools.jackson.databind.SerializationFeature}s
     * in Jackson 2.x but was moved here in 3.0.
     *<p>
     * Feature is disabled by default as of Jackson 3.0 (in 2.x it was enabled),
     * so that period/duration are by default serialized as textual values,
     * NOT timestamps.
     */
    WRITE_DURATIONS_AS_TIMESTAMPS(false),

    /**
     * Feature that controls how <b>zero timezone offset</b> ({@code offset == 0})
     * is serialized: as "Z" (disabled) or as numeric offset
     * "+00:00" or "+0000" (enabled).
     *<p>
     * NOTE: the name "UTC" is historical; this feature applies to <b>all timezones
     * where the actual offset is zero</b> at serialization time (e.g., "UTC", "GMT",
     * "Europe/London" in winter), regardless of the timezone ID.
     *<p>
     * This feature only controls zero-offset formatting when using "classic" JDK date
     * types ({@link java.util.Date}, {@link java.util.Calendar}) and with
     * {@link tools.jackson.databind.util.StdDateFormat} (the default).
     * For Java 8 ({@code java.time.*}) and Joda date/time types, formatting is
     * controlled by {@code DateTimeFormatter} configuration and this feature
     * has no effect.
     * Custom {@link java.text.DateFormat} instances are also not modified; this includes
     * sub-classes of {@link tools.jackson.databind.util.StdDateFormat} unless they override
     * {@link tools.jackson.databind.util.StdDateFormat#withZeroOffsetAsZ(boolean)}
     * to return instance of the same sub-class.
     *<p>
     * NOTE: when enabled, this feature overrides any {@code StdDateFormat}
     * configuration set via
     * {@link tools.jackson.databind.util.StdDateFormat#withZeroOffsetAsZ(boolean)}.
     *<p>
     * When enabled, the colon format ("+00:00" vs "+0000") is controlled by
     * {@link tools.jackson.databind.util.StdDateFormat#withColonInTimeZone(boolean)}.
     *<p>
     * Feature is disabled by default to maintain Jackson 3.x standard behavior ("Z");
     * it is usually enabled to achieve behavior similar to Jackson 2.x.
     *
     * @since 3.1
     */
    WRITE_UTC_AS_OFFSET(false),
    ;

    private final static int FEATURE_INDEX = DatatypeFeatures.FEATURE_INDEX_DATETIME;

    /**
     * Whether feature is enabled or disabled by default.
     */
    private final boolean _enabledByDefault;

    private final int _mask;

    private DateTimeFeature(boolean enabledByDefault) {
        _enabledByDefault = enabledByDefault;
        _mask = (1 << ordinal());
    }

    @Override
    public boolean enabledByDefault() { return _enabledByDefault; }

    @Override
    public boolean enabledIn(int flags) { return (flags & _mask) != 0; }

    @Override
    public int getMask() { return _mask; }

    @Override
    public int featureIndex() {
        return FEATURE_INDEX;
    }
}
