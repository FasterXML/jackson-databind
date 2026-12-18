package tools.jackson.databind.ser.jdk;

import java.text.FieldPosition;
import java.util.Calendar;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdDateFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6534]: DateTimeFeature.WRITE_UTC_AS_OFFSET must be honored
// when DateTimeSerializerBase.createContextual() applies a contextual format
public class DateTimeFeatureWriteUtcAsOffset6534Test extends DatabindTestUtil
{
    private static final long TIMESTAMP = 40_821L;

    private static final String UTC_AS_OFFSET = "1970-01-01T00:00:40.821+00:00";
    private static final String UTC_AS_Z = "1970-01-01T00:00:40.821Z";
    private static final String SHANGHAI = "1970-01-01T08:00:40.821+08:00";

    // All types that use `DateTimeSerializerBase`
    @JsonPropertyOrder({ "utilDate", "sqlDate", "calendar" })
    static class ShapeStringValues {
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public Date utilDate = new Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public java.sql.Date sqlDate = new java.sql.Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public Calendar calendar = new Calendar.Builder().setInstant(TIMESTAMP).build();
    }

    // Other `@JsonFormat` properties that trigger contextualization
    @JsonPropertyOrder({ "locale", "timezone" })
    static class LocaleAndTimezoneValues {
        @JsonFormat(locale = "fr")
        public Date locale = new Date(TIMESTAMP);

        @JsonFormat(timezone = "UTC")
        public Date timezone = new Date(TIMESTAMP);
    }

    static class TimezoneShanghaiBean {
        @JsonFormat(timezone = "Asia/Shanghai")
        public Date value = new Date(TIMESTAMP);
    }

    static class PlainDateBean {
        public Date value = new Date(TIMESTAMP);
    }

    static class CustomPatternBean {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        public Date value = new Date(TIMESTAMP);
    }

    // Does not override `withZeroOffsetAsZ()`, which returns plain `StdDateFormat`
    @SuppressWarnings("serial")
    static class CustomStdDateFormat extends StdDateFormat {
        @Override
        public StringBuffer format(Date date, StringBuffer sb, FieldPosition pos) {
            return sb.append("CUSTOM");
        }

        @Override
        public CustomStdDateFormat clone() {
            return new CustomStdDateFormat();
        }
    }

    private final ObjectMapper DEFAULT_MAPPER = newJsonMapper();

    private final ObjectMapper OFFSET_MAPPER = jsonMapperBuilder()
            .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
            .build();

    @Test
    public void utcAsOffsetHonoredWithContextualAnnotations() throws Exception
    {
        ObjectMapper jackson2DefaultsMapper = JsonMapper.builderWithJackson2Defaults()
                .build();

        for (ObjectMapper mapper : new ObjectMapper[] { OFFSET_MAPPER, jackson2DefaultsMapper }) {
            assertEquals(shapeStringJson(UTC_AS_OFFSET),
                    mapper.writeValueAsString(new ShapeStringValues()));
            assertEquals(localeAndTimezoneJson(UTC_AS_OFFSET),
                    mapper.writeValueAsString(new LocaleAndTimezoneValues()));
        }
    }

    @Test
    public void utcAsOffsetHonoredWithConfigOverride() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .withConfigOverride(Date.class,
                        cfg -> cfg.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.STRING)))
                .build();
        assertEquals(q(UTC_AS_OFFSET), mapper.writeValueAsString(new Date(TIMESTAMP)));

        // Also via config override for property values
        assertEquals(valueJson(UTC_AS_OFFSET), mapper.writeValueAsString(new PlainDateBean()));
    }

    @Test
    public void disabledFeatureKeepsZWithContextualAnnotations() throws Exception
    {
        assertEquals(shapeStringJson(UTC_AS_Z),
                DEFAULT_MAPPER.writeValueAsString(new ShapeStringValues()));
        assertEquals(localeAndTimezoneJson(UTC_AS_Z),
                DEFAULT_MAPPER.writeValueAsString(new LocaleAndTimezoneValues()));
    }

    @Test
    public void nonUtcTimezoneUnchangedWithContextualAnnotations() throws Exception
    {
        assertEquals(valueJson(SHANGHAI),
                DEFAULT_MAPPER.writeValueAsString(new TimezoneShanghaiBean()));
        assertEquals(valueJson(SHANGHAI),
                OFFSET_MAPPER.writeValueAsString(new TimezoneShanghaiBean()));

        // Non-UTC default timezone with contextual STRING shape
        ObjectMapper shanghaiMapper = jsonMapperBuilder()
                .defaultTimeZone(TimeZone.getTimeZone("Asia/Shanghai"))
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(shapeStringJson(SHANGHAI),
                shanghaiMapper.writeValueAsString(new ShapeStringValues()));
    }

    @Test
    public void customPatternStillControlsOutput() throws Exception
    {
        assertEquals(valueJson(UTC_AS_Z),
                OFFSET_MAPPER.writeValueAsString(new CustomPatternBean()));
    }

    @Test
    public void explicitStdDateFormatConfigurationPreserved() throws Exception
    {
        // Feature disabled: explicit withZeroOffsetAsZ(false) must not be reset to "Z"
        StdDateFormat offsetFormat = StdDateFormat.instance.withZeroOffsetAsZ(false);
        ObjectMapper offsetFormatMapper = jsonMapperBuilder()
                .defaultDateFormat(offsetFormat)
                .build();
        assertEquals(shapeStringJson(UTC_AS_OFFSET),
                offsetFormatMapper.writeValueAsString(new ShapeStringValues()));

        // Explicitly provided custom StdDateFormat via ObjectWriter
        // (new mapper since format is retained by cached contextual serializer)
        assertEquals(shapeStringJson(UTC_AS_OFFSET),
                newJsonMapper().writer(offsetFormat)
                        .writeValueAsString(new ShapeStringValues()));

        // Feature enabled: colon configuration of custom StdDateFormat is preserved
        ObjectMapper noColonMapper = jsonMapperBuilder()
                .defaultDateFormat(new StdDateFormat().withColonInTimeZone(false))
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(shapeStringJson("1970-01-01T00:00:40.821+0000"),
                noColonMapper.writeValueAsString(new ShapeStringValues()));
    }

    // Feature must not replace custom sub-class with plain `StdDateFormat`
    @Test
    public void customStdDateFormatSubClassPreserved() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .defaultDateFormat(new CustomStdDateFormat())
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(shapeStringJson("CUSTOM"),
                mapper.writeValueAsString(new ShapeStringValues()));
        // And without contextual format: both as value and as Map key
        assertEquals(valueJson("CUSTOM"),
                mapper.writeValueAsString(new PlainDateBean()));
        assertEquals("""
                {"CUSTOM":1}""",
                mapper.writeValueAsString(Map.of(new Date(TIMESTAMP), 1)));
    }

    // Contextual serializers are cached and shared by writers: result must not
    // depend on which writer is used first, so need new mapper for each order

    @Test
    public void writerOverrideWithCachedSerializerDisabledFirst() throws Exception
    {
        ObjectMapper mapper = newJsonMapper();
        ObjectWriter offsetWriter = mapper.writer()
                .with(DateTimeFeature.WRITE_UTC_AS_OFFSET);

        assertEquals(shapeStringJson(UTC_AS_Z),
                mapper.writeValueAsString(new ShapeStringValues()));
        assertEquals(shapeStringJson(UTC_AS_OFFSET),
                offsetWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(shapeStringJson(UTC_AS_Z),
                mapper.writeValueAsString(new ShapeStringValues()));
    }

    @Test
    public void writerOverrideWithCachedSerializerEnabledFirst() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        ObjectWriter zWriter = mapper.writer()
                .without(DateTimeFeature.WRITE_UTC_AS_OFFSET);

        assertEquals(shapeStringJson(UTC_AS_OFFSET),
                mapper.writeValueAsString(new ShapeStringValues()));
        assertEquals(shapeStringJson(UTC_AS_Z),
                zWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(shapeStringJson(UTC_AS_OFFSET),
                mapper.writeValueAsString(new ShapeStringValues()));
    }

    private static String shapeStringJson(String dateTime) {
        return """
            {"utilDate":"%1$s","sqlDate":"%1$s","calendar":"%1$s"}""".formatted(dateTime);
    }

    private static String localeAndTimezoneJson(String dateTime) {
        return """
            {"locale":"%1$s","timezone":"%1$s"}""".formatted(dateTime);
    }

    private static String valueJson(String dateTime) {
        return """
            {"value":"%s"}""".formatted(dateTime);
    }
}
