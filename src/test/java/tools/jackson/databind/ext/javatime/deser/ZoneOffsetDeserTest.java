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

import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;


import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.*;

public class ZoneOffsetDeserTest extends DateTimeTestBase
{
    private final static ObjectMapper MAPPER = newMapper();
    private final static ObjectReader READER = MAPPER.readerFor(ZoneOffset.class);

    @Test
    public void testSimpleZoneOffsetDeser() throws Exception
    {
        assertEquals(ZoneOffset.of("Z"), READER.readValue("\"Z\""),
                "The value is not correct.");
        assertEquals(ZoneOffset.of("+0300"), READER.readValue(q("+0300")),
                "The value is not correct.");
        assertEquals(ZoneOffset.of("-0630"), READER.readValue("\"-06:30\""),
                "The value is not correct.");
    }

    @Test
    public void testPolymorphicZoneOffsetDeser() throws Exception
    {
        ObjectMapper mapper = newMapperBuilder()
            .addMixIn(ZoneId.class, MockObjectConfiguration.class)
            .build();
        ZoneId value = mapper.readValue("[\"" + ZoneOffset.class.getName() + "\",\"+0415\"]", ZoneId.class);
        assertInstanceOf(ZoneOffset.class, value);
        assertEquals(ZoneOffset.of("+0415"), value);
    }

    @Test
    public void testBadDeserializationAsString01() throws Throwable
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue("\"notazonedoffset\""));
        verifyException(e, "Invalid ID for ZoneOffset");
    }

    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        // disabled by default
        for (String json : new String[] { "[\"+0300\"]", "[]" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> READER.readValue(json), json);
            verifyException(e, "Cannot deserialize value of type `java.time.ZoneOffset` from Array value");
        }
        final ObjectReader unwrapping = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> unwrapping.readValue("[]"));
        verifyException(e, "Cannot deserialize value of type `java.time.ZoneOffset` from Array value");

        // but may be enabled
        assertEquals(ZoneOffset.of("+0300"), unwrapping.readValue("[\"+0300\"]"));
        assertNull(unwrapping.with(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
               .readValue("[]"));
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(ZoneOffset.class);
        MismatchedInputException e = verifyStrictNullAndEmptyString(mapperBuilder()
                .withCoercionConfig(LogicalType.DateTime,
                        cfg -> cfg.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
                .build(), ZoneOffset.class);
        verifyException(e, "Cannot coerce empty String");
        verifyException(e, ZoneOffset.class.getName());
    }

    // [module-java8#68]
    @Test
    public void testZoneOffsetDeserFromEmpty() throws Exception
    {
        // by default, should be fine
        assertNull(MAPPER.readValue(q("  "), ZoneOffset.class));
        // but fail if coercion illegal
        final ObjectMapper mapper = mapperBuilder()
                .withCoercionConfig(LogicalType.DateTime,
                        cfg -> cfg.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
                .build();
        try {
            mapper.readerFor(ZoneOffset.class)
                .readValue(q(" "));
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot coerce empty String");
            verifyException(e, ZoneOffset.class.getName());
        }
    }
}
