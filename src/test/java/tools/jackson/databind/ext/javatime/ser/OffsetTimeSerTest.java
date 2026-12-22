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

import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.temporal.Temporal;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class OffsetTimeSerTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();

    @Test
    public void testSerializationAsTimestamp() throws Exception
    {
        final ObjectWriter w = MAPPER.writer().with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        final ObjectWriter nanos = w.with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        final ObjectWriter millis = w.without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);

        assertEquals("[15,43,\"+03:00\"]",
                w.writeValueAsString(OffsetTime.of(15, 43, 0, 0, ZoneOffset.of("+0300"))));
        assertEquals("[9,22,57,\"-06:30\"]",
                w.writeValueAsString(OffsetTime.of(9, 22, 57, 0, ZoneOffset.of("-0630"))));

        OffsetTime time = OffsetTime.of(9, 22, 0, 57, ZoneOffset.of("-0630"));
        assertEquals("[9,22,0,57,\"-06:30\"]", nanos.writeValueAsString(time));
        assertEquals("[9,22,0,0,\"-06:30\"]", millis.writeValueAsString(time));

        assertEquals("[22,31,5,829837,\"+11:00\"]",
                nanos.writeValueAsString(OffsetTime.of(22, 31, 5, 829837, ZoneOffset.of("+1100"))));
        assertEquals("[22,31,5,422,\"+11:00\"]",
                millis.writeValueAsString(OffsetTime.of(22, 31, 5, 422829837, ZoneOffset.of("+1100"))));
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        final ObjectWriter w = MAPPER.writer().without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        for (OffsetTime time : new OffsetTime[] {
                OffsetTime.of(15, 43, 0, 0, ZoneOffset.of("+0300")),
                OffsetTime.of(9, 22, 57, 0, ZoneOffset.of("-0630")),
                OffsetTime.of(22, 31, 5, 829837, ZoneOffset.of("+1100")) }) {
            assertEquals(q(time.toString()), w.writeValueAsString(time));
        }
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + OffsetTime.class.getName() + "\",";
        OffsetTime time = OffsetTime.of(22, 31, 5, 829837, ZoneOffset.of("+1100"));
        ObjectMapper mapper = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
                .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, true)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        assertEquals(prefix + "[22,31,5,829837,\"+11:00\"]]", mapper.writeValueAsString(time));

        mapper = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        assertEquals(prefix + "\"" + time.toString() + "\"]", mapper.writeValueAsString(time));

        mapper = newMapperBuilder()
            .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
            .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
            .addMixIn(Temporal.class, MockObjectConfiguration.class)
            .build();
        assertEquals(prefix + "[22,31,5,422,\"+11:00\"]]",
                mapper.writeValueAsString(OffsetTime.of(22, 31, 5, 422829837, ZoneOffset.of("+1100"))));
    }
}
