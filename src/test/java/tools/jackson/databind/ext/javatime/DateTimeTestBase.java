package tools.jackson.databind.ext.javatime;

import java.time.ZoneId;
import java.util.*;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.MapperBuilder;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DateTimeTestBase
    extends tools.jackson.databind.testutil.DatabindTestUtil
{
    protected static final ZoneId UTC = ZoneId.of("UTC");

    protected static final ZoneId Z_CHICAGO = ZoneId.of("America/Chicago");
    protected static final ZoneId Z_BUDAPEST = ZoneId.of("Europe/Budapest");

    // 14-Mar-2016, tatu: Serialization of trailing zeroes may change [datatype-jsr310#67]
    //   Note, tho, that "0.0" itself is special case; need to avoid scientific notation:
    final protected static String NO_NANOSECS_SER = "0.0";
    final protected static String NO_NANOSECS_SUFFIX = ".000000000";

    protected static ObjectMapper newMapper() {
        return newMapperBuilder().build();
    }

    protected static MapperBuilder<?,?> newMapperBuilder() {
        return jsonMapperBuilder()
                .defaultLocale(Locale.ENGLISH)
                .disable(JsonWriteFeature.ESCAPE_FORWARD_SLASHES);
    }

    protected static MapperBuilder<?,?> newMapperBuilder(TimeZone tz) {
        return jsonMapperBuilder()
                .defaultLocale(Locale.ENGLISH)
                .defaultTimeZone(tz)
                .disable(JsonWriteFeature.ESCAPE_FORWARD_SLASHES);
    }

    protected static ObjectMapper newMapper(TimeZone tz) {
        return newMapperBuilder(tz).build();
    }

    protected static JsonMapper.Builder mapperBuilder() {
        return JsonMapper.builder()
                .defaultLocale(Locale.ENGLISH)
                .disable(JsonWriteFeature.ESCAPE_FORWARD_SLASHES);
    }

    protected static <T> Map<T, String> asMap(T key, String value) {
        return Collections.singletonMap(key, value);
    }

    protected static String mapAsString(String key, String value) {
        return "{\"%s\":\"%s\"}".formatted(key, value);
    }

    /**
     * Verifies that with default (lenient) settings both JSON null and
     * empty String are deserialized as {@code null} (as Map values)
     */
    protected static void verifyLenientNullAndEmptyString(Class<?> valueType) {
        final ObjectMapper mapper = newMapper();
        final ObjectReader r = _mapReader(mapper, valueType);
        Map<?,?> result = r.readValue(mapper.writeValueAsString(asMap("value", null)));
        assertNull(result.get("value"));
        result = r.readValue(mapper.writeValueAsString(asMap("value", "")));
        assertNull(result.get("value"), "empty String failed to deserialize to null with lenient setting");
    }

    /**
     * Verifies that with given "strict" mapper (by default, one with leniency
     * disabled for type) JSON null is still deserialized as {@code null},
     * but empty String is not accepted.
     */
    protected static MismatchedInputException verifyStrictNullAndEmptyString(Class<?> valueType) {
        return verifyStrictNullAndEmptyString(mapperBuilder()
                .withConfigOverride(valueType,
                        o -> o.setFormat(JsonFormat.Value.forLeniency(false)))
                .build(), valueType);
    }

    protected static MismatchedInputException verifyStrictNullAndEmptyString(ObjectMapper strictMapper,
            Class<?> valueType) {
        final ObjectReader r = _mapReader(strictMapper, valueType);
        // even with strict, null value should be deserialized without throwing an exception
        Map<?,?> result = r.readValue(strictMapper.writeValueAsString(asMap("value", null)));
        assertNull(result.get("value"));
        final String doc = strictMapper.writeValueAsString(asMap("value", ""));
        return assertThrows(MismatchedInputException.class, () -> r.readValue(doc));
    }

    private static ObjectReader _mapReader(ObjectMapper mapper, Class<?> valueType) {
        return mapper.readerFor(mapper.getTypeFactory()
                .constructMapType(Map.class, String.class, valueType));
    }
}
