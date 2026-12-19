package tools.jackson.databind.ext.javatime.ser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.TimeZone;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.deser.*;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for (de)serializers constructed with custom {@link DateTimeFormatter}s.
 */
public class CustomFormatterSerDeserTest
{
    @Test
    public void localDateWithCustomFormatter() throws Exception
    {
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.BASIC_ISO_DATE,
                DateTimeFormatter.ISO_DATE,
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ISO_ORDINAL_DATE,
                DateTimeFormatter.ISO_WEEK_DATE,
                DateTimeFormatter.ofPattern("MM/dd/yyyy") }) {
            _verifyRoundTrip(LocalDate.class, LocalDate.now(), f,
                    LocalDateSerializer::new, LocalDateDeserializer::new);
        }
    }

    @Test
    public void localDateTimeWithCustomFormatter() throws Exception
    {
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.ISO_DATE_TIME,
                DateTimeFormatter.ISO_LOCAL_DATE_TIME }) {
            _verifyRoundTrip(LocalDateTime.class, LocalDateTime.now(), f,
                    LocalDateTimeSerializer::new, LocalDateTimeDeserializer::new);
        }
    }

    @Test
    public void localTimeWithCustomFormatter() throws Exception
    {
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.ISO_LOCAL_TIME,
                DateTimeFormatter.ISO_TIME }) {
            _verifyRoundTrip(LocalTime.class, LocalTime.now(), f,
                    LocalTimeSerializer::new, LocalTimeDeserializer::new);
        }
    }

    @Test
    public void yearMonthWithCustomFormatter() throws Exception
    {
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.ofPattern("uuuu-MM"),
                DateTimeFormatter.ofPattern("uu-M") }) {
            _verifyRoundTrip(YearMonth.class, YearMonth.now(), f,
                    YearMonthSerializer::new, YearMonthDeserializer::new);
        }
    }

    @Test
    public void yearWithCustomFormatter() throws Exception
    {
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.ofPattern("yyyy"),
                DateTimeFormatter.ofPattern("yy") }) {
            _verifyRoundTrip(Year.class, Year.now(), f,
                    YearSerializer::new, YearDeserializer::new);
        }
    }

    @Test
    public void zonedDateTimeWithCustomFormatter() throws Exception
    {
        ZonedDateTime value = ZonedDateTime.now();
        for (DateTimeFormatter f : new DateTimeFormatter[] {
                DateTimeFormatter.ISO_ZONED_DATE_TIME,
                DateTimeFormatter.ISO_OFFSET_DATE_TIME,
                DateTimeFormatter.ISO_LOCAL_DATE_TIME,
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ") }) {
            ObjectMapper mapper = JsonMapper.builder()
                    .addModule(new SimpleModule().addSerializer(new ZonedDateTimeSerializer(f)))
                    .defaultTimeZone(TimeZone.getTimeZone("UTC"))
                    .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                    .build();
            String json = mapper.writeValueAsString(value);
            String expected = value.format(f.withZone(ZoneOffset.UTC));
            assertTrue(json.contains(expected), "Formatter "+f+": expected <"+expected+">, got: "+json);
        }
    }

    private <T extends TemporalAccessor> void _verifyRoundTrip(Class<T> type, T value,
            DateTimeFormatter f,
            Function<DateTimeFormatter, ValueSerializer<T>> serCreator,
            Function<DateTimeFormatter, ValueDeserializer<T>> deserCreator)
        throws Exception
    {
        final String formatted = f.format(value);
        ObjectMapper mapper = JsonMapper.builder()
                .disable(JsonWriteFeature.ESCAPE_FORWARD_SLASHES)
                .addModule(new SimpleModule().addSerializer(serCreator.apply(f)))
                .build();
        assertEquals("\"" + formatted + "\"", mapper.writeValueAsString(value),
                "Formatter: "+f);

        mapper = JsonMapper.builder()
                .addModule(new SimpleModule().addDeserializer(type, deserCreator.apply(f)))
                .build();
        assertEquals(value, mapper.readValue("\"" + formatted + "\"", type),
                "Formatter: "+f);
    }
}
