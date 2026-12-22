package tools.jackson.databind.deser.jdk;

import java.beans.ConstructorProperties;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.OptBoolean;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class DateDeserializationTest
{
    static class DateAsStringBean
    {
        @JsonFormat(shape=JsonFormat.Shape.STRING, pattern="/yyyy/MM/dd/")
        public Date date;
    }

    static class DateAsStringBeanGermany
    {
        @JsonFormat(shape=JsonFormat.Shape.STRING, pattern="/yyyy/MM/dd/", locale="fr_FR")
        public Date date;
    }

    static class CalendarAsStringBean
    {
        @JsonFormat(shape=JsonFormat.Shape.STRING, pattern=";yyyy/MM/dd;")
        public Calendar cal;
    }

    static class DateInCETBean {
        @JsonFormat(shape=JsonFormat.Shape.STRING, pattern="yyyy-MM-dd,HH", timezone="CET")
        public Date date;
    }

    static class DateShapeNumberBean {
        @JsonFormat(shape=JsonFormat.Shape.NUMBER)
        public Date date;
    }

    static class DateShapeNumberIntBean {
        @JsonFormat(shape=JsonFormat.Shape.NUMBER_INT)
        public Date date;
    }

    static class CalendarBean {
        Calendar _v;
        void setV(Calendar v) { _v = v; }
    }

    static class LenientCalendarBean {
        @JsonFormat(lenient=OptBoolean.TRUE)
        public Calendar value;
    }

    static class StrictCalendarBean {
        @JsonFormat(lenient=OptBoolean.FALSE)
        public Calendar value;
    }

    // [databind#1722]
    public static class Date1722 {
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss.SSS")
        private Date date;

        @JsonIgnore
        private String foo;

        @ConstructorProperties({"date", "foo"})
        public Date1722(Date date, String foo) {
            this.date = date;
            this.foo = foo;
        }

        public Date getDate() {
            return this.date;
        }

        public void setDate(Date date) {
            this.date = date;
        }

        public String getFoo() {
            return this.foo;
        }

        public void setFoo(String foo) {
            this.foo = foo;
        }
    }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void dateFromTimestamps() throws Exception
    {
        long now = 123456789L;
        java.util.Date value = new java.util.Date(now);

        // First from long
        assertEquals(value, MAPPER.readValue(""+now, java.util.Date.class));

        // then from String
        String dateStr = dateToString(value);
        java.util.Date result = MAPPER.readValue("\""+dateStr+"\"", java.util.Date.class);

        assertEquals(value.getTime(), result.getTime(),
            "Date: expect "+value+" ("+value.getTime()+"), got "+result+" ("+result.getTime()+")");

        // Should be ok to pass as JSON String, as long
        // as it is plain timestamp (all numbers, 64-bit)
        // #267: should handle negative timestamps too; like 12 hours before 1.1.1970
        for (long ts : new long[] { 1321992375446L, - (24 * 3600 * 1000L), -1383043669935L }) {
            String json = q(String.valueOf(ts));
            assertEquals(ts, MAPPER.readValue(json, java.util.Date.class).getTime());
            assertEquals(ts, MAPPER.readValue(json, Calendar.class).getTimeInMillis());
        }

        assertThrows(InvalidFormatException.class,
                () -> MAPPER.readValue(q("+1383043669935"), Date.class));
        assertThrows(InvalidFormatException.class,
                () -> MAPPER.readValue(q("+1383043669935"), Calendar.class));
    }

    @Test
    public void dateUtilRFC1123() throws Exception
    {
        DateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
        // let's use an arbitrary value...
        String inputStr = "Sat, 17 Jan 2009 06:13:58 +0000";
        java.util.Date inputDate = fmt.parse(inputStr);
        assertEquals(inputDate, MAPPER.readValue("\""+inputStr+"\"", java.util.Date.class));

        // and should work with non-US default Locale too
        Locale old = Locale.getDefault();
        Locale.setDefault(Locale.GERMAN);
        try {
            assertEquals(inputDate, MAPPER.readValue("\""+inputStr+"\"", java.util.Date.class));
        } finally {
            Locale.setDefault(old);
        }
    }

    /**
     * ISO8601 is supported as well; verify fields in GMT
     */
    @Test
    public void dateUtilISO8601() throws Exception
    {
        // let's use simple baseline value, arbitrary date in GMT,
        // using the standard notation
        _verifyGMT("1972-12-28T00:00:00.000+0000", 1972, Calendar.DECEMBER, 28, 0, 0, 0, 0);
        // And then the same, but using 'Z' as alias for +0000 (very common)
        _verifyGMT("1972-12-28T00:00:00.000Z", 1972, Calendar.DECEMBER, 28, 0, 0, 0, 0);
        // Same but using colon in timezone
        _verifyGMT("1972-12-28T00:00:00.000+00:00", 1972, Calendar.DECEMBER, 28, 0, 0, 0, 0);
        // Same but only passing hour difference as timezone
        _verifyGMT("1972-12-28T00:00:00.000+00", 1972, Calendar.DECEMBER, 28, 0, 0, 0, 0);
        _verifyGMT("1984-11-30T00:00:00.000Z", 1984, Calendar.NOVEMBER, 30, 0, 0, 0, 0);

        // ok, Zebra, no milliseconds
        for (String inputStr : new String[] {
               "2010-06-28T23:34:22Z",
               "2010-06-28T23:34:22+0000",
               "2010-06-28T23:34:22+00:00",
               "2010-06-28T23:34:22+00",
        }) {
            _verifyGMT(inputStr, 2010, Calendar.JUNE, 28, 23, 34, 22, 0);
        }

        // [Databind#570]: partial milliseconds
        _verifyGMT("2014-10-03T18:00:00.6-05:00", 2014, Calendar.OCTOBER, 3, 18 + 5, 0, 0, 600);
        _verifyGMT("2014-10-03T18:00:00.61-05:00", 2014, Calendar.OCTOBER, 3, 18 + 5, 0, 0, 610);
        _verifyGMT("1997-07-16T19:20:30.45+01:00", 1997, Calendar.JULY, 16, 19 - 1, 20, 30, 450);
        // 14-Sep-2015, tatu: Colon for timezone offset is optional, verify
        _verifyGMT("1997-07-16T19:20:30.45+0100", 1997, Calendar.JULY, 16, 19 - 1, 20, 30, 450);
        // plus may also just have hour part
        _verifyGMT("1997-07-16T19:20:30.45+01", 1997, Calendar.JULY, 16, 19 - 1, 20, 30, 450);

        // Also: minutes-part of offset need not be all zeroes: [databind#1788]
        _verifyGMT("1997-07-16T19:20:30.45+01:30", 1997, Calendar.JULY, 16, 19 - 2, 50, 30, 450);

        // [databind#1745]: should truncate; not error or round
        _verifyGMT("2014-10-03T18:00:00.3456-05:00", 2014, Calendar.OCTOBER, 3, 18 + 5, 0, 0, 345);
        // But! Still limit to 9 digits (nanoseconds)
        try {
            MAPPER.readValue(q("2014-10-03T18:00:00.1234567890-05:00"), java.util.Date.class);
        } catch (InvalidFormatException e) {
            verifyException(e, "invalid fractional seconds");
            verifyException(e, "can use at most 9 digits");
        }

        // Missing seconds
        _verifyGMT("1997-07-16T19:20+01:00", 1997, Calendar.JULY, 16, 19 - 1, 20, 0, 0);
        // 14-Sep-2015, tatu: Colon for timezone offset is optional, verify
        _verifyGMT("1997-07-16T19:20+0200", 1997, Calendar.JULY, 16, 19 - 2, 20, 0, 0);
        // or just hour
        _verifyGMT("1997-07-16T19:20+04", 1997, Calendar.JULY, 16, 19 - 4, 20, 0, 0);

        // Timezone itself is optional as well...
        _verifyGMT("1984-11-13T00:00:09", 1984, Calendar.NOVEMBER, 13, 0, 0, 9, 0);
        // [databind#338]: as are milliseconds
        _verifyGMT("2013-10-31T17:27:00", 2013, Calendar.OCTOBER, 31, 17, 27, 0, 0);
        // Plain date (no time)
        _verifyGMT("1972-12-28", 1972, Calendar.DECEMBER, 28, 0, 0, 0, 0);
    }

    private void _verifyGMT(String input, int... fields) throws Exception
    {
        Date inputDate = MAPPER.readValue(q(input), java.util.Date.class);
        _verifyGMT(inputDate.getTime(), input, fields);
    }

    // Verifies year, month, day[, hour, minute, second, millis] of given timestamp in GMT
    private static void _verifyGMT(long timestamp, String desc, int... fields)
    {
        final int[] calFields = { Calendar.YEAR, Calendar.MONTH, Calendar.DAY_OF_MONTH,
                Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND };
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
        c.setTimeInMillis(timestamp);
        for (int i = 0; i < fields.length; ++i) {
            assertEquals(fields[i], c.get(calFields[i]), "Field #"+i+" of '"+desc+"'");
        }
    }

    // [databind#1657]: no timezone should use configured default
    @Test
    public void testDateUtilISO8601NoTimezoneNonDefault() throws Exception
    {
        // In first case, no timezone -> SHOULD use configured timezone
        ObjectReader r = MAPPER.readerFor(Date.class);
        TimeZone tz = TimeZone.getTimeZone("GMT-2");
        Date date1 = r.with(tz)
                .readValue(q("1970-01-01T00:00:00.000"));
        // Second case, should use specified timezone, not configured
        Date date2 = r.with(TimeZone.getTimeZone("GMT+5"))
                .readValue(q("1970-01-01T00:00:00.000-02:00"));
        assertEquals(date1, date2);

        // also verify actual value, in GMT
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
        c.setTime(date1);
        assertEquals(1970, c.get(Calendar.YEAR));
        assertEquals(Calendar.JANUARY, c.get(Calendar.MONTH));
        assertEquals(1, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(2, c.get(Calendar.HOUR_OF_DAY));
    }

    // [databind#1722]: combination of `@ConstructorProperties` and `@JsonIgnore`
    //  should work fine.
    @Test
    public void testFormatAndCtors1722() throws Exception
    {
        Date1722 input = new Date1722(new Date(0L), "bogus");
        String json = MAPPER.writeValueAsString(input);
        Date1722 result = MAPPER.readValue(json, Date1722.class);
        assertNotNull(result);
    }

    @Test
    public void testCalendar() throws Exception
    {
        // not ideal, to use (ever-changing) current date, but...
        java.util.Calendar value = Calendar.getInstance();
        long l = 12345678L;
        value.setTimeInMillis(l);

        // First from long
        Calendar result = MAPPER.readValue(""+l, Calendar.class);
        assertEquals(l, result.getTimeInMillis());

        // Then from serialized String
        String dateStr = dateToString(new Date(l));
        result = MAPPER.readValue(q(dateStr), Calendar.class);

        // note: representation may differ (wrt timezone etc), but underlying value must remain the same:
        if (l != result.getTimeInMillis()) {
            fail("Expected timestamp %d, got %d, for '%s'".formatted(
                    l, result.getTimeInMillis(), dateStr));
        }
    }

    @Test
    public void testCustom() throws Exception
    {
        DateFormat df = new SimpleDateFormat("yyyy-MM-dd'X'HH:mm:ss");
        df.setTimeZone(TimeZone.getTimeZone("PST"));
        ObjectMapper mapper = jsonMapperBuilder()
                .defaultDateFormat(df)
                .build();

        String dateStr = "1972-12-28X15:45:00";
        java.util.Date exp = df.parse(dateStr);
        java.util.Date result = mapper.readValue("\""+dateStr+"\"", java.util.Date.class);
        assertEquals(exp, result);
    }

    /**
     * Test for [JACKSON-203]: make empty Strings deserialize as nulls by default,
     * without need to turn on feature (which may be added in future)
     */
    @Test
    public void testDatesWithEmptyStrings() throws Exception
    {
        assertNull(MAPPER.readValue(q(""), java.util.Date.class));
        assertNull(MAPPER.readValue(q(""), java.util.Calendar.class));
    }

    @Test
    public void testTimeZone() throws Exception
    {
        TimeZone result = MAPPER.readValue(q("PST"), TimeZone.class);
        assertEquals("PST", result.getID());
    }

    @Test
    public void customDateWithAnnotation() throws Exception
    {
        final String INPUT = "{\"date\":\"/2005/05/25/\"}";
        DateAsStringBean result = MAPPER.readValue(INPUT, DateAsStringBean.class);
        _verifyGMT(result.date.getTime(), "default", 2005, Calendar.MAY, 25);

        // 27-Mar-2014, tatu: Let's verify that changing Locale won't break it;
        //   either via context Locale
        result = MAPPER.readerFor(DateAsStringBean.class)
                .with(Locale.GERMANY)
                .readValue(INPUT);
        _verifyGMT(result.date.getTime(), "context Locale", 2005, Calendar.MAY, 25);

        // or, via annotations
        DateAsStringBeanGermany result2 = MAPPER.readerFor(DateAsStringBeanGermany.class).readValue(INPUT);
        _verifyGMT(result2.date.getTime(), "annotation Locale", 2005, Calendar.MAY, 25);
    }

    @Test
    public void customCalendarWithAnnotation() throws Exception
    {
        CalendarAsStringBean cbean = MAPPER.readValue("{\"cal\":\";2007/07/13;\"}",
                CalendarAsStringBean.class);
        Calendar c = cbean.cal;
        assertEquals(2007, c.get(Calendar.YEAR));
        assertEquals(Calendar.JULY, c.get(Calendar.MONTH));
        assertEquals(13, c.get(Calendar.DAY_OF_MONTH));

        // And then with different TimeZone: CET is +01:00 from GMT -- read as CET
        DateInCETBean cet = MAPPER.readValue("{\"date\":\"2001-01-01,10\"}",
                DateInCETBean.class);
        // so, going to UTC/GMT should reduce hour by one
        _verifyGMT(cet.date.getTime(), "CET", 2001, Calendar.JANUARY, 1, 9);
    }

    @Test
    public void dateAsNumber() throws Exception
    {
        DateShapeNumberIntBean dsn = MAPPER.readValue("{\"date\":-1383043669935}",
                DateShapeNumberIntBean.class);
        _verifyGMT(dsn.date.getTime(), "NUMBER_INT", 1926, Calendar.MARCH, 5, 13, 12, 10);

        DateShapeNumberBean dsn2 = MAPPER.readValue("{\"date\":-1383043669935}",
                DateShapeNumberBean.class);
        _verifyGMT(dsn2.date.getTime(), "NUMBER", 1926, Calendar.MARCH, 5, 13, 12, 10);

        //the number could be mistaken for a compact ISO-8601 date
        //but it is meant as a Unix style date as long
        dsn = MAPPER.readValue("{\"date\":20260305}", DateShapeNumberIntBean.class);
        assertEquals(new Date(20260305), dsn.date);
    }

    // [databind#1651]
    @Test
    public void testDateEndingWithZNonDefTZ1651() throws Exception
    {
        String json = q("1970-01-01T00:00:00.000Z");

        // Standard mapper with timezone UTC: shared instance should be ok.
        // ... but, Travis manages to have fails, so insist on newly created
        ObjectMapper mapper = newJsonMapper();
        Date dateUTC = mapper.readValue(json, Date.class);  // 1970-01-01T00:00:00.000+00:00

        // Mapper with timezone GMT-2
        // note: must construct new one, not share
        mapper = jsonMapperBuilder()
            .defaultTimeZone(TimeZone.getTimeZone("GMT-2"))
            .build();
        Date dateGMT1 = mapper.readValue(json, Date.class);  // 1970-01-01T00:00:00.000-02:00

        // Underlying timestamps should be the same
        assertEquals(dateUTC.getTime(), dateGMT1.getTime());
    }

    /*
    /**********************************************************
    /* Context timezone use (or not)
    /**********************************************************
     */

    // for [databind#204]
    @Test
    public void testContextTimezone() throws Exception
    {
        String inputStr = "1997-07-16T19:20:30.45+0100";
        final String tzId = "PST";

        // this is enabled by default:
        assertTrue(MAPPER.isEnabled(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE));
        final ObjectReader r = MAPPER
                .readerFor(Calendar.class)
                .with(TimeZone.getTimeZone(tzId));

        // by default use contextual timezone:
        Calendar cal = r.readValue(q(inputStr));
        TimeZone tz = cal.getTimeZone();
        assertEquals(tzId, tz.getID());

        assertEquals(1997, cal.get(Calendar.YEAR));
        assertEquals(Calendar.JULY, cal.get(Calendar.MONTH));
        assertEquals(16, cal.get(Calendar.DAY_OF_MONTH));

        // Translated from original into PST differs:
        assertEquals(20, cal.get(Calendar.MINUTE));
        assertEquals(30, cal.get(Calendar.SECOND));
        assertEquals(11, cal.get(Calendar.HOUR_OF_DAY));

        // but if disabled, should use what's been sent in:
        cal = r.without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .readValue(q(inputStr));

        // 23-Jun-2017, tatu: Actually turns out to be hard if not impossible to do ...
        //    problem being SimpleDateFormat does not really retain timezone offset.
        //    But if we match fields... we perhaps could use it?

        // !!! TODO: would not yet pass
/*
        System.err.println("CAL/2 == "+cal);

        System.err.println("tz == "+cal.getTimeZone());
        */
    }

    /*
    /**********************************************************
    /* Test(s) for array unwrapping
    /**********************************************************
     */

    @Test
    public void testCalendarArrayUnwrap() throws Exception
    {
        ObjectReader reader = new ObjectMapper()
                .readerFor(CalendarBean.class)
                .without(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        final String inputDate = "1972-12-28T00:00:00.000+0000";
        final String input = a2q("{'v':['"+inputDate+"']}");
        try {
            reader.readValue(input);
            fail("Did not throw exception when reading a value from a single value array with the UNWRAP_SINGLE_VALUE_ARRAYS feature disabled");
        } catch (MismatchedInputException exp) {
            verifyException(exp, "Cannot deserialize");
            verifyException(exp, "from Array value (token `JsonToken.START_ARRAY`)");
        }

        reader = reader.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        CalendarBean bean = reader.readValue(input);
        assertNotNull(bean._v);
        assertEquals(1972, bean._v.get(Calendar.YEAR));

        // and finally, a fail due to multiple values:
        try {
            reader.readValue(a2q("{'v':['"+inputDate+"','"+inputDate+"']}"));
            fail("Did not throw exception while reading a value from a multi value array with UNWRAP_SINGLE_VALUE_ARRAY feature enabled");
        } catch (MismatchedInputException exp) {
            verifyException(exp, "Attempted to unwrap");
        }
    }

    /*
    /**********************************************************
    /* Tests for leniency
    /**********************************************************
     */

    @Test
    public void lenientJDKDateTypes() throws Exception
    {
        final String JSON = a2q("{'value':'2015-11-32'}");

        // with lenient, can parse fine
        LenientCalendarBean lenBean = MAPPER.readValue(JSON, LenientCalendarBean.class);
        assertEquals(Calendar.DECEMBER, lenBean.value.get(Calendar.MONTH));
        assertEquals(2, lenBean.value.get(Calendar.DAY_OF_MONTH));

        // with strict, ought to produce exception
        _verifyStrictFail(() -> MAPPER.readValue(JSON, StrictCalendarBean.class), "java.util.Calendar");

        // similarly with Date...
        ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(java.util.Date.class,
                        o -> o.setFormat(JsonFormat.Value.forLeniency(Boolean.FALSE)))
                .build();
        _verifyStrictFail(() -> mapper.readValue(q("2015-11-32"), java.util.Date.class), "java.util.Date");
    }

    @Test
    public void lenientJDKDateTypesViaGlobal() throws Exception
    {
        final String JSON = q("2015-11-32");

        // with lenient, can parse fine
        Calendar value = MAPPER.readValue(JSON, Calendar.class);
        assertEquals(Calendar.DECEMBER, value.get(Calendar.MONTH));
        assertEquals(2, value.get(Calendar.DAY_OF_MONTH));

        // but not so if default leniency disabled
        ObjectMapper strictMapper = jsonMapperBuilder()
                .defaultLeniency(false)
                .build();
        _verifyStrictFail(() -> strictMapper.readValue(JSON, java.util.Date.class), "java.util.Date");

        // Unless we actually had per-type override too
        ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(Calendar.class,
                        o -> o.setFormat(JsonFormat.Value.forLeniency(Boolean.TRUE)))
                .defaultLeniency(false)
                .build();

        value = mapper.readValue(JSON, Calendar.class);
        assertEquals(Calendar.DECEMBER, value.get(Calendar.MONTH));
        assertEquals(2, value.get(Calendar.DAY_OF_MONTH));
    }

    private void _verifyStrictFail(org.junit.jupiter.api.function.Executable call, String typeDesc)
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class, call,
                "Should not pass with invalid (with strict) date value");
        verifyException(e, "Cannot deserialize value of type `"+typeDesc+"`");
        verifyException(e, "from String \"2015-11-32\"");
        verifyException(e, "expected format");
    }

    /*
    /**********************************************************************
    /* Tests to verify failing cases
    /**********************************************************************
     */

    @Test
    public void testInvalidFormat() throws Exception
    {
        try {
            MAPPER.readValue(q("foobar"), Date.class);
            fail("Should have failed with an exception");
        } catch (InvalidFormatException e) {
            verifyException(e, "Cannot deserialize value of type `java.util.Date` from String");
            assertEquals("foobar", e.getValue());
            assertEquals(Date.class, e.getTargetType());
        } catch (Exception e) {
            fail("Wrong type of exception ("+e.getClass().getName()+"), should get "
                    +InvalidFormatException.class.getName());
        }
    }

    // [databind#5429]
    @Test
    public void dateRoundTripWithExtremeValues() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder()
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();

        for (long ts : new long[] { Long.MAX_VALUE, Long.MIN_VALUE }) {
            Date original = new Date(ts);
            String json = mapper.writeValueAsString(original);
            Date parsed = mapper.readValue(json, Date.class);
            assertEquals(original.getTime(), parsed.getTime(), json);
        }
    }

    /*
    /**********************************************************
    /* Helper methods
    /**********************************************************
     */

    private String dateToString(java.util.Date value)
    {
        // Then from String. This is bit tricky, since JDK does not really
        // suggest a 'standard' format. So let's try using something...
        DateFormat df = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
        return df.format(value);
    }
}
