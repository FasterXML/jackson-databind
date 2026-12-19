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

import java.time.LocalDateTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.module.SimpleModule;

import static org.junit.jupiter.api.Assertions.*;

public class LocalDateTimeSerTest
    extends DateTimeTestBase
{
    static class LDTWrapper {
        @JsonFormat(pattern="yyyy-MM-dd'A'HH:mm:ss")
        public LocalDateTime value;

        public LDTWrapper(LocalDateTime v) { value = v; }
    }

    /**
     * Sub-class that changes the default textual format via {@code _defaultFormatter()};
     * also has to retain itself through contextualization (see {@code withFormat()}).
     */
    static class CustomDefaultLocalDateTimeSerializer extends LocalDateTimeSerializer {
        private final static DateTimeFormatter DF
            = DateTimeFormatter.ofPattern("yyyy_MM_dd'X'HH:mm:ss");

        @Override
        protected DateTimeFormatter _defaultFormatter() { return DF; }

        @Override
        protected JSR310FormattedSerializerBase<LocalDateTime> withFormat(DateTimeFormatter f,
                Boolean useTimestamp, JsonFormat.Shape shape) {
            return this;
        }
    }

    // 05-Feb-2025, tatu: Use Jackson 2.x defaults wrt as-timestamps
    //   serialization
    private final static ObjectMapper MAPPER = mapperBuilder()
            .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    public void testSerializationAsTimestamp() throws Exception
    {
        assertEquals("[1986,1,17,15,43]",
                MAPPER.writeValueAsString(LocalDateTime.of(1986, Month.JANUARY, 17, 15, 43)));
        assertEquals("[2013,8,21,9,22,57]",
                MAPPER.writeValueAsString(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 57)));

        // Nanosecond vs millisecond precision
        LocalDateTime time = LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57);
        assertEquals("[2013,8,21,9,22,0,57]", MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .writeValueAsString(time));
        assertEquals("[2013,8,21,9,22,0,0]", MAPPER.writer()
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .writeValueAsString(time));

        assertEquals("[2005,11,5,22,31,5,829837]", MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .writeValueAsString(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837)));
        assertEquals("[2005,11,5,22,31,5,422]", MAPPER.writer()
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .writeValueAsString(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 422829837)));
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        final ObjectMapper m = newMapperBuilder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
        assertEquals(q("1986-01-17T15:43:05"),
                m.writeValueAsString(LocalDateTime.of(1986, Month.JANUARY, 17, 15, 43, 05)));
        for (LocalDateTime time : new LocalDateTime[] {
                LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 57),
                LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837) }) {
            assertEquals(q(time.toString()), m.writeValueAsString(time));
        }
    }

    @Test
    public void testSerializationWithFormatOverride() throws Exception
    {
        LocalDateTime time = LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 999000);
        assertEquals(a2q("{'value':'2005-11-05A22:31:05'}"),
                MAPPER.writeValueAsString(new LDTWrapper(time)));

        ObjectMapper m = mapperBuilder().withConfigOverride(LocalDateTime.class,
                cfg -> cfg.setFormat(JsonFormat.Value.forPattern("yyyy-MM-dd'X'HH:mm")))
            .build();
        assertEquals(a2q("'2005-11-05X22:31'"), m.writeValueAsString(time));
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + LocalDateTime.class.getName() + "\",";
        ObjectMapper m = newMapperBuilder()
            .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
            .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, true)
            .addMixIn(Temporal.class, MockObjectConfiguration.class)
            .build();
        LocalDateTime time = LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837);
        assertEquals(prefix + "[2005,11,5,22,31,5,829837]]", m.writeValueAsString(time));

        m = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        assertEquals(prefix + "\"" + time.toString() + "\"]", m.writeValueAsString(time));

        m = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, true)
                .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        time = LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 422829837);
        assertEquals(prefix + "[2005,11,5,22,31,5,422]]", m.writeValueAsString(time));
    }

    // [databind#6151]: default format provided by a sub-class must not be replaced
    //   by `DateTimeFeature.ALWAYS_WRITE_SUBSECOND_DIGITS`
    @Test
    public void serializationWithSubClassDefaultFormat() throws Exception
    {
        LocalDateTime time = LocalDateTime.of(2017, Month.SEPTEMBER, 14, 4, 28, 48);
        ObjectMapper mapper = newMapperBuilder()
                .addModule(new SimpleModule()
                        .addSerializer(new CustomDefaultLocalDateTimeSerializer()))
                .enable(DateTimeFeature.ALWAYS_WRITE_SUBSECOND_DIGITS)
                .build();
        assertEquals(q("2017_09_14X04:28:48"), mapper.writeValueAsString(time));
    }
}
