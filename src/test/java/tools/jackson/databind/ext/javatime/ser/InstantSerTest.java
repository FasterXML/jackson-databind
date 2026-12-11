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

package tools.jackson.databind.ext.javatime.ser;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.*;

public class InstantSerTest extends DateTimeTestBase
{
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_INSTANT;

    private final ObjectMapper MAPPER = newMapper();

    @Test
    public void testSerializationAsTimestamp() throws Exception
    {
        final ObjectWriter nanos = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        final ObjectWriter millis = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);

        Instant date = Instant.ofEpochSecond(0L);
        assertEquals(NO_NANOSECS_SER, nanos.writeValueAsString(date));
        assertEquals("0", millis.writeValueAsString(date));

        date = Instant.ofEpochSecond(123456789L, 183917322);
        assertEquals("123456789.183917322", nanos.writeValueAsString(date));
        assertEquals("123456789183", millis.writeValueAsString(date));

        date = Instant.now();
        assertEquals(DecimalUtils.toDecimal(date.getEpochSecond(), date.getNano()),
                nanos.writeValueAsString(date));
        assertEquals(Long.toString(date.toEpochMilli()), millis.writeValueAsString(date));
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        final ObjectWriter w = MAPPER.writer()
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        for (Instant date : new Instant[] {
                Instant.ofEpochSecond(0L),
                Instant.ofEpochSecond(123456789L, 183917322),
                Instant.now() }) {
            assertEquals(q(FORMATTER.format(date)), w.writeValueAsString(date));
        }
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + Instant.class.getName() + "\",";
        Instant date = Instant.ofEpochSecond(123456789L, 183917322);
        ObjectMapper m = newMapperBuilder()
            .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
            .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, true)
            .addMixIn(Temporal.class, MockObjectConfiguration.class)
            .build();
        assertEquals(prefix + "123456789.183917322]", m.writeValueAsString(date));

        m = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
                .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        assertEquals(prefix + "123456789183]", m.writeValueAsString(date));

        date = Instant.now();
        m = newMapperBuilder()
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        assertEquals(prefix + "\"" + FORMATTER.format(date) + "\"]", m.writeValueAsString(date));
    }

    static class Pojo1 {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
        public Instant t1 = Instant.parse("2022-04-27T12:00:00Z");
        public Instant t2 = t1;
    }

    @Test
    public void testShapeInt() throws Exception {
        String json1 = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writeValueAsString(new Pojo1());
        assertEquals("{\"t1\":1651060800000,\"t2\":1651060800.000000000}", json1);
    }
}
