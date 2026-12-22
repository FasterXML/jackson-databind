/*
 * Copyright 2013 FasterXML.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may
 * not use this file except in compliance with the License. You may obtain
 * a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the license for the specific language governing permissions and
 * limitations under the license.
 */

package tools.jackson.databind.ext.javatime.deser;

import java.time.Year;
import java.time.temporal.Temporal;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import tools.jackson.core.JsonParser;
import tools.jackson.core.StreamReadCapability;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.JacksonFeatureSet;
import tools.jackson.core.util.JsonParserDelegate;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class YearDeserTest extends DateTimeTestBase
{
    private final TypeReference<Map<String, Year>> MAP_TYPE_REF = new TypeReference<Map<String, Year>>() { };

    static class FormattedYear {
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "'Y'yyyy")
        public Year value;

        protected FormattedYear() {}
        public FormattedYear(Year year) {
            value = year;
        }
    }

    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(Year.class);

    @Test
    public void testDeserializationAsStringOrNumber()
    {
        assertEquals(Year.of(2000), READER.readValue(q("2000")));
        assertEquals(Year.of(1986), READER.readValue("1986"));
        assertEquals(Year.of(2013), READER.readValue("2013"));

        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue(q("notayear")));
        verifyException(e, "Cannot deserialize value of type `java.time.Year` from String \"notayear\"");
    }

    @Test
    public void testDeserializationAsArray()
    {
        // disabled by default
        for (String json : new String[] { "['2000']", "[]" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> read(json), json);
            verifyException(e, "Cannot deserialize value of type `java.time.Year` from Array");
        }
        final ObjectReader unwrapping = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> unwrapping.readValue("[]"));
        verifyException(e, "Cannot deserialize value of type `java.time.Year` from Array");

        // but may be enabled
        assertEquals(Year.of(2000), unwrapping.readValue(a2q("['2000']")));
        assertNull(unwrapping.with(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
             .readValue("[]"));
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        ObjectMapper mapper = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        Temporal value = mapper.readValue("[\"" + Year.class.getName() + "\",2005]", Temporal.class);
        assertInstanceOf(Year.class, value, "The value should be a Year.");
        assertEquals(Year.of(2005), value, "The value is not correct.");
    }

    @Test
    public void testWithCustomFormat() throws Exception
    {
        FormattedYear input = new FormattedYear(Year.of(2018));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("{\"value\":\"Y2018\"}", json);
        FormattedYear result = MAPPER.readValue(json, FormattedYear.class);
        assertEquals(input.value, result.value);

        // and via config override
        ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(Year.class,
                        vc -> vc.setFormat((JsonFormat.Value.forPattern("'X'yyyy"))))
                .build();
        json = mapper.writeValueAsString(Year.of(2018));
        assertEquals("\"X2018\"", json);
        assertEquals(Year.of(2018), mapper.readValue(json, Year.class));
    }

    /*
    /**********************************************************
    /* Tests for specific issues
    /**********************************************************
     */

    // [module-java8#78]
    final static class ObjectTest {
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "'Y'yyyy")
        public Year value;

        protected ObjectTest() { }
        public ObjectTest(Year y) {
            value = y;
        }

        @Override
        public boolean equals(Object o) {
            if (o == this) return true;
            ObjectTest other = (ObjectTest) o;
            return Objects.equals(this.value, other.value);
        }

        // stupid Javac 8 barfs on override missing?!
        @Override
        public int hashCode() { return 42; }
    }

    // [module-java8#78]
    @Test
    public void testWithCustomFormat78() throws Exception
    {
        ObjectTest input = new ObjectTest(Year.of(2018));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("{\"value\":\"Y2018\"}", json);
        ObjectTest result = MAPPER.readValue(json, ObjectTest.class);
        assertEquals(input, result);
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    // minor changes in 2.12
    @Test
    public void testDeserializeFromEmptyString() throws Exception
    {
        final String key = "Year";
        final ObjectReader objectReader = MAPPER.readerFor(MAP_TYPE_REF);

        // First: by default, lenient, so empty String fine
        String doc = MAPPER.writeValueAsString(asMap(key, null));
        Map<String, Year> actualMapFromNullStr = objectReader.readValue(doc);
        assertNull(actualMapFromNullStr.get(key));

        doc = MAPPER.writeValueAsString(asMap("date", ""));
        Map<String, Year> actualMapFromEmptyStr = objectReader.readValue(doc);
        assertNotNull(actualMapFromEmptyStr);

        // But can make strict:
        final ObjectMapper strictMapper = mapperBuilder()
                .withConfigOverride(Year.class, o -> o.setFormat(
                        JsonFormat.Value.forLeniency(false)))
                .build();
        doc = strictMapper.writeValueAsString(asMap("date", ""));
        try {
            actualMapFromEmptyStr = strictMapper.readerFor(MAP_TYPE_REF)
                    .readValue(doc);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "not allowed because 'strict' mode set for");
        }
    }

    /*
    /**********************************************************
    /* Tests for "Timestamp as String" (for XML, CSV, Properties)
    /**********************************************************
     */

    // Formats with "untyped" scalars (XML, CSV, Properties) may pass timestamps
    // as Strings; those are decoded as numbers and not via textual parsing
    @Test
    public void untypedScalarTimestampAsString() throws Exception
    {
        // NOTE: "12345" would NOT pass textual parsing (needs '+' prefix for
        // more than 4 digits), so this verifies the numeric path is taken
        assertEquals(Year.of(12345), _readUntypedScalar(q("12345")));

        // But value that does not fit in `int` must be reported as regular Jackson
        // exception, not as `NumberFormatException`
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> _readUntypedScalar(q("12345678901")));
        verifyException(e, "java.time.Year");
        verifyException(e, "12345678901");
    }

    private Year _readUntypedScalar(String doc) throws Exception {
        try (JsonParser p = new UntypedScalarParser(MAPPER.createParser(doc))) {
            return MAPPER.readValue(p, Year.class);
        }
    }

    static class UntypedScalarParser extends JsonParserDelegate {
        public UntypedScalarParser(JsonParser d) { super(d); }

        @Override
        public JacksonFeatureSet<StreamReadCapability> streamReadCapabilities() {
            return super.streamReadCapabilities().with(StreamReadCapability.UNTYPED_SCALARS);
        }
    }

    /*
    /**********************************************************
    /* Helper methods
    /**********************************************************
     */

    private Year read(final String json) {
        return READER.readValue(a2q(json));
    }
}
