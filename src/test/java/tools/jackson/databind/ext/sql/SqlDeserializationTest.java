package tools.jackson.databind.ext.sql;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests for deserialization of {@code java.sql.Date} and {@code java.sql.Timestamp}.
 */
public class SqlDeserializationTest
    extends DatabindTestUtil
{
    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @SuppressWarnings("deprecation")
    @Test
    public void testDateSql() throws Exception
    {
        java.sql.Date value = new java.sql.Date(0L);
        value.setYear(99); // 1999
        value.setDate(19);
        value.setMonth(Calendar.APRIL);
        long now = value.getTime();

        // First from long
        assertEquals(value, MAPPER.readValue(String.valueOf(now), java.sql.Date.class));

        // then from default java.sql.Date String serialization:

        java.sql.Date result = MAPPER.readValue(q(value.toString()), java.sql.Date.class);
        Calendar c = gmtCalendar(result.getTime());
        assertEquals(1999, c.get(Calendar.YEAR));
        assertEquals(Calendar.APRIL, c.get(Calendar.MONTH));
        assertEquals(19, c.get(Calendar.DAY_OF_MONTH));

        /* [JACKSON-200]: looks like we better add support for regular date
         *   formats as well
         */
        String expStr = "1981-07-13";
        result = MAPPER.readValue(q(expStr), java.sql.Date.class);
        c.setTimeInMillis(result.getTime());
        assertEquals(1981, c.get(Calendar.YEAR));
        assertEquals(Calendar.JULY, c.get(Calendar.MONTH));
        assertEquals(13, c.get(Calendar.DAY_OF_MONTH));

        /* 20-Nov-2009, tatus: I'll be damned if I understand why string serialization
         *   is off-by-one, but day-of-month does seem to be one less. My guess is
         *   that something is funky with timezones (i.e. somewhere local TZ is
         *   being used), but just can't resolve it. Hence, need to comment this:
         */
//        assertEquals(expStr, result.toString());
    }

    @Test
    public void testDatesWithEmptyStrings() throws Exception
    {
        assertNull(MAPPER.readValue(q(""), java.sql.Date.class));
    }

    // As for TestDateDeserialization except we don't need to test date conversion routines, so
    // just check we pick up timestamp class
    @Test
    public void testTimestampUtil() throws Exception
    {
        // Then from String. This is bit tricky, since JDK does not really
        // suggest a 'standard' format. So let's try using something...
        final DateFormat df = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

        long now = 123456789L;
        java.sql.Timestamp value = new java.sql.Timestamp(now);
        // First from long
        assertEquals(value, MAPPER.readValue(""+now, java.sql.Timestamp.class));
        java.sql.Timestamp result = MAPPER.readValue(q(df.format(value)), java.sql.Timestamp.class);
        assertEquals(value.getTime(), result.getTime());

        // and then as single-element arrays (fresh mapper, to resolve deserializer anew)
        final ObjectReader r = newJsonMapper().readerFor(java.sql.Timestamp.class)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        now = System.currentTimeMillis();
        value = new java.sql.Timestamp(now);
        assertEquals(value, r.readValue("["+now+"]"));
        result = r.readValue("["+q(df.format(value))+"]");
        assertEquals(value.getTime(), result.getTime());
    }

    private static Calendar gmtCalendar(long time)
    {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
        c.setTimeInMillis(time);
        return c;
    }

}
