package tools.jackson.databind.format;

import java.time.LocalDate;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that {@code @JsonFormat} {@code locale} property
 * correctly handles compound locale strings (language + country),
 * such as {@code "de_DE"} or {@code "en-US"}.
 *<p>
 * See <a href="https://github.com/FasterXML/jackson-databind/issues/3316">[databind#3316]</a>.
 */
public class DateFormatLocale3316Test extends DatabindTestUtil
{
    // Bean using locale with underscore separator (e.g. "de_DE")
    static class DateWithLocaleUnderscore {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMM yyyy",
                locale = "de_DE",
                timezone = "UTC")
        public Date value;

        protected DateWithLocaleUnderscore() { }
        DateWithLocaleUnderscore(Date v) { value = v; }
    }

    // Bean using locale with hyphen separator (e.g. "de-DE")
    static class DateWithLocaleHyphen {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMM yyyy",
                locale = "de-DE",
                timezone = "UTC")
        public Date value;

        protected DateWithLocaleHyphen() { }
        DateWithLocaleHyphen(Date v) { value = v; }
    }

    // Bean using language-only locale (should still work as before)
    static class DateWithLocaleLanguageOnly {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMM yyyy",
                locale = "de",
                timezone = "UTC")
        public Date value;

        protected DateWithLocaleLanguageOnly() { }
        DateWithLocaleLanguageOnly(Date v) { value = v; }
    }

    // Bean using Italian locale with variant
    static class DateWithLocaleVariant {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMM yyyy",
                locale = "it_IT_POSIX",
                timezone = "UTC")
        public Date value;

        protected DateWithLocaleVariant() { }
        DateWithLocaleVariant(Date v) { value = v; }
    }

    // Bean using java.time.LocalDate with compound locale
    static class LocalDateWithLocale {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMM yyyy",
                locale = "de_DE")
        public LocalDate value;
    }

    // Bean using French locale with underscore
    static class DateWithFrenchLocale {
        @JsonFormat(shape = JsonFormat.Shape.STRING,
                pattern = "dd MMMM yyyy",
                locale = "fr_FR",
                timezone = "UTC")
        public Date value;

        protected DateWithFrenchLocale() { }
        DateWithFrenchLocale(Date v) { value = v; }
    }

    private final static ObjectMapper MAPPER = newJsonMapper();

    // Use a known date: 2022-10-15 (15 October 2022)
    // In German, "Oktober" abbreviated is "Okt" (or "Okt." depending on JDK)
    // In French, "octobre" is the full month name

    private Date date20221015() {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.clear();
        cal.set(2022, Calendar.OCTOBER, 15);
        return cal.getTime();
    }

    // [databind#3316]: compound locales ("de_DE", "de-DE", "it_IT_POSIX", "fr_FR")
    // should produce localized month names, as should language-only locale
    @Test
    public void testSerializationWithLocale() throws Exception
    {
        final Date date = date20221015();
        // German month abbreviation should be "Okt" (or "Okt."), not English "Oct"
        _verifyContains(new DateWithLocaleUnderscore(date), "Okt");
        _verifyContains(new DateWithLocaleHyphen(date), "Okt");
        _verifyContains(new DateWithLocaleLanguageOnly(date), "Okt");
        // Italian abbreviation for October is "ott" (or "ott.")
        _verifyContains(new DateWithLocaleVariant(date), "ott");
        // French full month name for October is "octobre"
        _verifyContains(new DateWithFrenchLocale(date), "octobre");
    }

    // [databind#3316]: round-trip with "de_DE" locale (underscore), and
    // deserialization with "fr_FR" locale
    @Test
    public void testDeserializationWithCompoundLocale() throws Exception
    {
        String json = MAPPER.writeValueAsString(new DateWithLocaleUnderscore(date20221015()));
        _assertDate20221015(MAPPER.readValue(json, DateWithLocaleUnderscore.class).value);

        json = a2q("{'value':'15 octobre 2022'}");
        _assertDate20221015(MAPPER.readValue(json, DateWithFrenchLocale.class).value);
    }

    // [databind#3316]: java.time.LocalDate with compound locale should also work
    @Test
    public void testLocalDateWithCompoundLocale() throws Exception
    {
        LocalDateWithLocale input = new LocalDateWithLocale();
        input.value = LocalDate.of(2022, 10, 15);

        String json = MAPPER.writeValueAsString(input);
        assertTrue(json.contains("Okt"),
                "Should contain German month abbreviation 'Okt', got: " + json);

        LocalDateWithLocale result = MAPPER.readValue(json, LocalDateWithLocale.class);
        assertEquals(LocalDate.of(2022, 10, 15), result.value);
    }

    // German check is case-sensitive ("Okt"), others are case-insensitive as before
    private void _verifyContains(Object bean, String expMonth) throws Exception
    {
        String json = MAPPER.writeValueAsString(bean);
        String actual = Character.isUpperCase(expMonth.charAt(0)) ? json : json.toLowerCase(Locale.ROOT);
        assertTrue(actual.contains(expMonth),
                bean.getClass().getSimpleName()+": should contain month '"+expMonth+"', got: " + json);
    }

    private void _assertDate20221015(Date date)
    {
        assertNotNull(date);
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.setTime(date);
        assertEquals(2022, cal.get(Calendar.YEAR));
        assertEquals(Calendar.OCTOBER, cal.get(Calendar.MONTH));
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH));
    }
}
