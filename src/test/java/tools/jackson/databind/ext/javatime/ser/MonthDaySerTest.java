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

import java.time.Month;
import java.time.MonthDay;
import java.time.temporal.TemporalAccessor;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import com.fasterxml.jackson.annotation.JsonFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MonthDaySerTest
    extends DateTimeTestBase
{
    private ObjectMapper MAPPER = newMapper();

    static class ShapeIntWrapper {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
        public MonthDay value;
        public ShapeIntWrapper() { }
        public ShapeIntWrapper(MonthDay v) { value = v; }
    }

    static class NoShapeIntWrapper {
        public MonthDay value;
        public NoShapeIntWrapper() { }
        public NoShapeIntWrapper(MonthDay v) { value = v; }
    }

    static class FrBean {
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "MMM-dd", locale = "fr")
        public MonthDay value;
        public FrBean() { }
        public FrBean(MonthDay v) { value = v; }
    }

    static class ShapeArrayBean {
        @JsonFormat(shape = JsonFormat.Shape.ARRAY)
        public MonthDay value;
        public ShapeArrayBean() { }
        public ShapeArrayBean(MonthDay v) { value = v; }
    }

    @Test
    public void testSerialization() throws Exception
    {
        assertEquals("\"--01-17\"",
                MAPPER.writeValueAsString(MonthDay.of(Month.JANUARY, 17)));
        assertEquals("\"--08-21\"",
                MAPPER.writeValueAsString(MonthDay.of(Month.AUGUST, 21)));
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final ObjectMapper mapper = mapperBuilder()
                .addMixIn(TemporalAccessor.class, MockObjectConfiguration.class)
                .build();
        String value = mapper.writeValueAsString(MonthDay.of(Month.NOVEMBER, 5));
        assertEquals("[\"" + MonthDay.class.getName() + "\",\"--11-05\"]", value);
    }

    @Test
    public void testSerializationWithFormat() throws Exception
    {
        // One with shape
        assertEquals("{\"value\":[3,17]}",
                MAPPER.writeValueAsString(new ShapeIntWrapper(MonthDay.of(Month.MARCH, 17))));
        // One without shape
        assertEquals("{\"value\":\"--03-17\"}",
                MAPPER.writeValueAsString(new NoShapeIntWrapper(MonthDay.of(Month.MARCH, 17))));
        // Shape.ARRAY
        assertEquals("{\"value\":[12,31]}",
                MAPPER.writeValueAsString(new ShapeArrayBean(MonthDay.of(Month.DECEMBER, 31))));
        // Pattern with French locale
        assertEquals("{\"value\":\"mars-17\"}",
                MAPPER.writeValueAsString(new FrBean(MonthDay.of(Month.MARCH, 17))));
    }
}
