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
import java.time.YearMonth;
import java.time.temporal.Temporal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class YearMonthSerializationTest
	extends DateTimeTestBase
{
    private static class SimpleAggregate
    {
        @JsonProperty("yearMonth")
        @JsonFormat(pattern = "yyMM")
        final YearMonth yearMonth;

        @JsonCreator
        SimpleAggregate(@JsonProperty("yearMonth") YearMonth yearMonth)
        {
            this.yearMonth = yearMonth;
        }
    }

    private final ObjectMapper MAPPER = newMapper();

    @Test
    public void testSerializationAsTimestampAndString() throws Exception
    {
        final ObjectWriter tsW = MAPPER.writer().with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        final ObjectWriter strW = MAPPER.writer().without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);

        YearMonth yearMonth = YearMonth.of(1986, Month.JANUARY);
        assertEquals("[1986,1]", tsW.writeValueAsString(yearMonth));
        assertEquals(q(yearMonth.toString()), strW.writeValueAsString(yearMonth));

        yearMonth = YearMonth.of(2013, Month.AUGUST);
        assertEquals("[2013,8]", tsW.writeValueAsString(yearMonth));
        assertEquals(q(yearMonth.toString()), strW.writeValueAsString(yearMonth));
    }

    @Test
    public void testDeserializationAsTimestampAndString() throws Exception
    {
        assertEquals(YearMonth.of(1986, Month.JANUARY), MAPPER.readValue("[1986,1]", YearMonth.class));
        assertEquals(YearMonth.of(2013, Month.AUGUST), MAPPER.readValue("[2013,8]", YearMonth.class));
        for (YearMonth yearMonth : new YearMonth[] {
                YearMonth.of(1986, Month.JANUARY), YearMonth.of(2013, Month.AUGUST) }) {
            assertEquals(yearMonth, MAPPER.readValue(q(yearMonth.toString()), YearMonth.class));
        }
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        YearMonth yearMonth = YearMonth.of(2005, Month.NOVEMBER);
        final String json = "[\"" + YearMonth.class.getName() + "\",\"" + yearMonth.toString() + "\"]";
        ObjectMapper mapper = newMapperBuilder()
        		.configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
               .addMixIn(Temporal.class, MockObjectConfiguration.class)
        		.build();
        assertEquals(json, mapper.writeValueAsString(yearMonth));

        // and deserialization
        mapper = newMapperBuilder()
        		.addMixIn(Temporal.class, MockObjectConfiguration.class)
        		.build();
        Temporal value = mapper.readValue(json, Temporal.class);
        assertInstanceOf(YearMonth.class, value, "The value should be a YearMonth.");
        assertEquals(yearMonth, value);
    }

    @Test
    public void testSerializationWithPattern() throws Exception
    {
        YearMonth yearMonth = YearMonth.of(2013, Month.AUGUST);
        String json = MAPPER.writeValueAsString(new SimpleAggregate(yearMonth));
        assertEquals("{\"yearMonth\":\"1308\"}", json);

        SimpleAggregate value = MAPPER.readValue(json, SimpleAggregate.class);
        assertEquals(yearMonth, value.yearMonth);
    }
}
