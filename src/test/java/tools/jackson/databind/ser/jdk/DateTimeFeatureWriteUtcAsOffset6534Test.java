package tools.jackson.databind.ser.jdk;

import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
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

    private static final String UTC_OFFSET_JSON =
            "{'utilDate':'1970-01-01T00:00:40.821+00:00',"
            + "'sqlDate':'1970-01-01T00:00:40.821+00:00',"
            + "'calendar':'1970-01-01T00:00:40.821+00:00'}";

    private static final String UTC_Z_JSON =
            "{'utilDate':'1970-01-01T00:00:40.821Z',"
            + "'sqlDate':'1970-01-01T00:00:40.821Z',"
            + "'calendar':'1970-01-01T00:00:40.821Z'}";

    private static final String SHANGHAI_JSON =
            "{'utilDate':'1970-01-01T08:00:40.821+08:00',"
            + "'sqlDate':'1970-01-01T08:00:40.821+08:00',"
            + "'calendar':'1970-01-01T08:00:40.821+08:00'}";

    @JsonPropertyOrder({ "utilDate", "sqlDate", "calendar" })
    static class ShapeStringValues {
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public Date utilDate = new Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public java.sql.Date sqlDate = new java.sql.Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public Calendar calendar = utcCalendar(TIMESTAMP);
    }

    @JsonPropertyOrder({ "utilDate", "sqlDate", "calendar" })
    static class LocaleValues {
        @JsonFormat(locale = "fr")
        public Date utilDate = new Date(TIMESTAMP);

        @JsonFormat(locale = "fr")
        public java.sql.Date sqlDate = new java.sql.Date(TIMESTAMP);

        @JsonFormat(locale = "fr")
        public Calendar calendar = utcCalendar(TIMESTAMP);
    }

    @JsonPropertyOrder({ "utilDate", "sqlDate", "calendar" })
    static class TimezoneUtcValues {
        @JsonFormat(timezone = "UTC")
        public Date utilDate = new Date(TIMESTAMP);

        @JsonFormat(timezone = "UTC")
        public java.sql.Date sqlDate = new java.sql.Date(TIMESTAMP);

        @JsonFormat(timezone = "UTC")
        public Calendar calendar = utcCalendar(TIMESTAMP);
    }

    @JsonPropertyOrder({ "utilDate", "sqlDate", "calendar" })
    static class TimezoneShanghaiValues {
        @JsonFormat(shape = JsonFormat.Shape.STRING, timezone = "Asia/Shanghai")
        public Date utilDate = new Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING, timezone = "Asia/Shanghai")
        public java.sql.Date sqlDate = new java.sql.Date(TIMESTAMP);

        @JsonFormat(shape = JsonFormat.Shape.STRING, timezone = "Asia/Shanghai")
        public Calendar calendar = utcCalendar(TIMESTAMP);
    }

    static class PlainDateBean {
        public Date value = new Date(TIMESTAMP);
    }

    static class CustomPatternBean {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        public Date value = new Date(TIMESTAMP);
    }

    @Test
    public void utcAsOffsetHonoredWithContextualAnnotations() throws Exception
    {
        ObjectMapper explicitMapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        ObjectMapper jackson2DefaultsMapper = JsonMapper.builderWithJackson2Defaults()
                .build();

        for (ObjectMapper mapper : new ObjectMapper[] { explicitMapper, jackson2DefaultsMapper }) {
            assertEquals(a2q(UTC_OFFSET_JSON),
                    mapper.writeValueAsString(new ShapeStringValues()));
            assertEquals(a2q(UTC_OFFSET_JSON),
                    mapper.writeValueAsString(new LocaleValues()));
            assertEquals(a2q(UTC_OFFSET_JSON),
                    mapper.writeValueAsString(new TimezoneUtcValues()));
        }
    }

    @Test
    public void utcAsOffsetHonoredWithConfigOverride() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .withConfigOverride(Date.class,
                        cfg -> cfg.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.STRING)))
                .build();
        assertEquals(q("1970-01-01T00:00:40.821+00:00"),
                mapper.writeValueAsString(new Date(TIMESTAMP)));

        // Also via config override for property values
        assertEquals(a2q("{'value':'1970-01-01T00:00:40.821+00:00'}"),
                mapper.writeValueAsString(new PlainDateBean()));
    }

    @Test
    public void disabledFeatureKeepsZWithContextualAnnotations() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder().build();

        assertEquals(a2q(UTC_Z_JSON), mapper.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_Z_JSON), mapper.writeValueAsString(new LocaleValues()));
        assertEquals(a2q(UTC_Z_JSON), mapper.writeValueAsString(new TimezoneUtcValues()));
    }

    @Test
    public void nonUtcTimezoneUnchangedWithContextualAnnotations() throws Exception
    {
        ObjectMapper disabledMapper = JsonMapper.builder()
                .build();
        ObjectMapper enabledMapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();

        assertEquals(a2q(SHANGHAI_JSON),
                disabledMapper.writeValueAsString(new TimezoneShanghaiValues()));
        assertEquals(a2q(SHANGHAI_JSON),
                enabledMapper.writeValueAsString(new TimezoneShanghaiValues()));

        // Non-UTC default timezone with contextual STRING shape
        ObjectMapper shanghaiMapper = JsonMapper.builder()
                .defaultTimeZone(TimeZone.getTimeZone("Asia/Shanghai"))
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(a2q(SHANGHAI_JSON),
                shanghaiMapper.writeValueAsString(new ShapeStringValues()));
    }

    @Test
    public void customPatternStillControlsOutput() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(a2q("{'value':'1970-01-01T00:00:40.821Z'}"),
                mapper.writeValueAsString(new CustomPatternBean()));
    }

    @Test
    public void explicitStdDateFormatConfigurationPreserved() throws Exception
    {
        // Feature disabled: explicit withZeroOffsetAsZ(false) must not be reset to "Z"
        ObjectMapper offsetMapper = JsonMapper.builder()
                .defaultDateFormat(StdDateFormat.instance.withZeroOffsetAsZ(false))
                .build();
        assertEquals(a2q(UTC_OFFSET_JSON),
                offsetMapper.writeValueAsString(new ShapeStringValues()));

        // Explicitly provided custom StdDateFormat via ObjectWriter
        ObjectMapper defaultMapper = JsonMapper.builder().build();
        assertEquals(a2q(UTC_OFFSET_JSON),
                defaultMapper.writer(StdDateFormat.instance.withZeroOffsetAsZ(false))
                        .writeValueAsString(new ShapeStringValues()));
        // Shared StdDateFormat.instance itself is not modified
        assertEquals("1970-01-01T00:00:40.821Z",
                StdDateFormat.instance.format(new Date(TIMESTAMP)));

        // Feature enabled: colon configuration of custom StdDateFormat is preserved
        ObjectMapper noColonMapper = JsonMapper.builder()
                .defaultDateFormat(new StdDateFormat().withColonInTimeZone(false))
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        assertEquals(a2q(UTC_OFFSET_JSON.replace("+00:00", "+0000")),
                noColonMapper.writeValueAsString(new ShapeStringValues()));
    }

    @Test
    public void writerLevelUtcOffsetOverrideWithCachedSerializer() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder().build();
        ObjectWriter defaultWriter = mapper.writer();
        ObjectWriter offsetWriter = mapper.writer()
                .with(DateTimeFeature.WRITE_UTC_AS_OFFSET);

        assertEquals(a2q(UTC_Z_JSON),
                defaultWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_OFFSET_JSON),
                offsetWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_Z_JSON),
                defaultWriter.writeValueAsString(new ShapeStringValues()));

        ObjectMapper enabledMapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        ObjectWriter zWriter = enabledMapper.writer()
                .without(DateTimeFeature.WRITE_UTC_AS_OFFSET);
        assertEquals(a2q(UTC_Z_JSON),
                zWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_OFFSET_JSON),
                enabledMapper.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_Z_JSON),
                zWriter.writeValueAsString(new ShapeStringValues()));
    }

    @Test
    public void enabledFirstThenDisabledWriterWithCachedSerializer() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(DateTimeFeature.WRITE_UTC_AS_OFFSET)
                .build();
        ObjectWriter enabledWriter = mapper.writer();
        ObjectWriter zWriter = mapper.writer()
                .without(DateTimeFeature.WRITE_UTC_AS_OFFSET);

        // Enabled writer first triggers createContextual() and caches serializer;
        // feature must not be baked into the cached contextual StdDateFormat
        assertEquals(a2q(UTC_OFFSET_JSON),
                enabledWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_Z_JSON),
                zWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_OFFSET_JSON),
                enabledWriter.writeValueAsString(new ShapeStringValues()));
        assertEquals(a2q(UTC_Z_JSON),
                zWriter.writeValueAsString(new ShapeStringValues()));
    }

    private static Calendar utcCalendar(long timestamp) {
        Calendar cal = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        cal.setTimeInMillis(timestamp);
        return cal;
    }
}
