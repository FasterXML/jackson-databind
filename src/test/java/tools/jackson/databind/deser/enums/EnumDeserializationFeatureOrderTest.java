package tools.jackson.databind.deser.enums;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class EnumDeserializationFeatureOrderTest
    extends DatabindTestUtil
{
    /*
    /**********************************************************
    /* Set up
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    enum EnumFruit
    {
        APPLE,
        BANANA,
        @JsonEnumDefaultValue
        LEMON
    }

    enum EnumLetter
    {
        A,
        @JsonEnumDefaultValue
        @JsonAlias({"singleAlias"})
        B,
        @JsonAlias({"multipleAliases1", "multipleAliases2"})
        C
    }

    /*
    /**********************************************************
    /* Tests
    /**********************************************************
     */


    // USING_DEFAULT_VALUE has precedence over AS_NULL, regardless of order enabled
    @Test
    public void testDeserUnknownUsingDefaultBeforeAsNull() throws Exception {
        ObjectReader reader = MAPPER
                .readerFor(EnumFruit.class)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL);
        assertEquals(EnumFruit.LEMON, reader.readValue(q("")));

        reader = MAPPER
                .readerFor(EnumFruit.class)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE);
        assertEquals(EnumFruit.LEMON, reader.readValue(q("")));

        // also with alias
        ObjectReader letterReader = MAPPER
                .readerFor(EnumLetter.class)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE);
        assertEquals(EnumLetter.B, letterReader.readValue(q("unknownValue")));
    }

    @Test
    public void testDeserUnknownAsNull() throws Exception {
        assertNull(MAPPER
                .readerFor(EnumFruit.class)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                .readValue(q("")));

        // also with alias
        assertNull(MAPPER
                .readerFor(EnumLetter.class)
                .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                .readValue(q("unknownValue")));
    }

    @Test
    public void testDeserUnknownMapKeyUsingDefault() throws Exception {
        String JSON = a2q("{ 'UNknownWhatEver': 'fresh!'}");
        for (TypeReference<?> type : List.of(
                new TypeReference<EnumMap<EnumFruit, String>>() {},
                new TypeReference<Map<EnumFruit, String>>() {})) {
            Map<?, ?> result = MAPPER
                    .readerFor(type)
                    .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                    .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE)
                    .readValue(JSON);
            assertTrue(result.containsKey(EnumFruit.LEMON));
            assertEquals("fresh!", result.get(EnumFruit.LEMON));
        }
    }

    @Test
    public void testDeserUnknownMapKeyAsNull() throws Exception {
        String JSON = a2q("{ 'UNknownWhatEver': 'fresh!'}");
        for (TypeReference<?> type : List.of(
                new TypeReference<EnumMap<EnumFruit, String>>() {},
                new TypeReference<Map<EnumFruit, String>>() {})) {
            Map<?, ?> result = MAPPER
                    .readerFor(type)
                    .with(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
                    .readValue(JSON);

            // EnumMap cannot have null as key
            // 05-Mar-2023, tatu: Will NOT allow null keys because we produce `EnumMap`
            //    when key is Enum, even if not explicitly requested (in Jackson 3.0)
            assertEquals(EnumMap.class, result.getClass());
            assertTrue(result.isEmpty());
        }
    }
}
