package tools.jackson.databind.deser.jdk;

import java.util.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import static tools.jackson.databind.testutil.DatabindTestUtil.newJsonMapper;
import static tools.jackson.databind.testutil.DatabindTestUtil.q;

// Tests for `java.util.Locale`.
// NOTE: warnings are due to JDK 19 deprecating Locale constructors
@SuppressWarnings("deprecation")
public class LocaleDeserializationTest
{
    private final Locale[] LOCALES = new Locale[]
            {Locale.CANADA, Locale.ROOT, Locale.GERMAN, Locale.CHINESE, Locale.KOREA, Locale.TAIWAN};

    /*
    /**********************************************************************
    /* Test methods, old, from Jackson pre-2.13
    /**********************************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void localeFromString() throws Exception
    {
        // Simplest, one part
        assertEquals(new Locale("en"), MAPPER.readValue(q("en"), Locale.class));

        // Simple; language+country
        assertEquals(new Locale("es", "ES"), MAPPER.readValue(q("es-ES"), Locale.class));
        assertEquals(new Locale("es", "ES"), MAPPER.readValue(q("es_ES"), Locale.class));
        assertEquals(new Locale("en", "US"), MAPPER.readValue(q("en-US"), Locale.class));
        assertEquals(new Locale("en", "US"), MAPPER.readValue(q("en_US"), Locale.class));
        assertEquals(Locale.CHINA, MAPPER.readValue(q("zh-CN"), Locale.class));
        assertEquals(Locale.CHINA, MAPPER.readValue(q("zh_CN"), Locale.class));

        // Three-part
        assertEquals(new Locale("FI", "fi", "savo"),
                MAPPER.readValue(q("fi_FI_savo"), Locale.class));

        // [databind#6273]: single-segment values that are not valid BCP-47 tags
        for (String value : new String[] { "x", "1", "zz9", "abcdefghij" }) {
            assertEquals(new Locale(value), MAPPER.readValue(q(value), Locale.class));
        }
    }

    @Test
    public void localeAsMapKey() throws Exception {
        final TypeReference<Map<Locale, Integer>> MAP_TYPE = new TypeReference<Map<Locale, Integer>>() { };
        Locale key = Locale.CHINA;

        // .toString() or .toLanguageTag()?
        Map<Locale, Integer> result = MAPPER.readValue("{ \"" + key.toString() + "\":4}", MAP_TYPE);
        assertEquals(1, result.size());
        Object ob = result.keySet().iterator().next();
        assertEquals(Locale.class, ob.getClass());
        assertEquals(key, ob);

        // [databind#6273]: empty String as Map key should map to `Locale.ROOT`
        result = MAPPER.readValue("""
                {"":1,"de-DE":2}
                """, MAP_TYPE);
        assertEquals(2, result.size());
        assertEquals(Integer.valueOf(1), result.get(Locale.ROOT));
        assertEquals(Integer.valueOf(2), result.get(Locale.GERMANY));

        // [databind#6273]: single-segment values that are not valid BCP-47 tags
        // must still be accepted as Map keys (as they were before 3.2.0)
        result = MAPPER.readValue("""
                {" ":1,"x":2,"abcdefghij":3}
                """, MAP_TYPE);
        assertEquals(3, result.size());
        assertEquals(Integer.valueOf(1), result.get(new Locale(" ")));
        assertEquals(Integer.valueOf(2), result.get(new Locale("x")));
        assertEquals(Integer.valueOf(3), result.get(new Locale("abcdefghij")));
    }

    /*
    /**********************************************************************
    /* Test methods, advanced (2.13+) -- [databind#3259]
    /**********************************************************************
     */

    // Round-trips where only language, country and variant are retained
    @Test
    public void localeRoundTripBaseValues() throws Exception
    {
        for (Locale locale : new Locale[] {
                new Locale("en", "US"),
                new Locale("en"),
                new Locale("en", "US", "VARIANT"),
                // 10-Sep-2021, tatu: Will get serialized as "en_VARIANT" which won't roundtrip
                //     ... same for others
                new Locale("en", "", "VARIANT"),
                // But "unknown" language handling does work
                new Locale("", "US", "VARIANT"),
                new Locale("", "US", ""),
                Locale.forLanguageTag("de-POSIX-x-URP-lvariant-AbcDef"),
                // ill-formed variant
                Locale.forLanguageTag("de-POSIX-x-URP-lvariant-Abc-Def")
        }) {
            assertBaseValues(locale, _roundTrip(locale));
        }
    }

    // Round-trips where script is also retained
    @Test
    public void localeRoundTripWithScript() throws Exception
    {
        for (Locale locale : new Locale[] {
                new Locale.Builder().setLanguage("en").setRegion("GB").setVariant("VARIANT")
                    .setScript("Latn").build(),
                new Locale.Builder().setRegion("IN").setScript("Latn").build(),
                new Locale.Builder().setRegion("CA").setVariant("VARIANT").setScript("Latn").build(),
                // 10-Sep-2021, tatu: Does not round-trip correctly, for whatever reason:
                new Locale.Builder().setLanguage("en").setScript("Latn").build(),
                new Locale.Builder().setLanguage("fr").setRegion("CA").setScript("Latn").build(),
                new Locale.Builder().setLanguage("it").setVariant("VARIANT").setScript("Latn").build(),
                // and with extension
                new Locale.Builder().setRegion("IN").setExtension('x', "dummy").build(),
                new Locale.Builder().setLanguage("fr").setRegion("CA").setExtension('x', "dummy").build(),
                new Locale.Builder().setRegion("CA").setVariant("VARIANT").setExtension('x', "dummy").build(),
                new Locale.Builder().setLanguage("it").setVariant("VARIANT").setExtension('x', "dummy").build(),
                new Locale.Builder().setLanguage("en").setExtension('x', "dummy").build()
        }) {
            assertLocaleWithScript(locale, _roundTrip(locale));
        }

        Locale locale = new Locale.Builder().setLanguage("en").setRegion("GB").setVariant("VARIANT")
                .setExtension('x', "dummy").build();
        assertLocaleWithExtension(locale, _roundTrip(locale));
    }

    // Round-trips where everything (incl. script and extension) is retained
    @Test
    public void localeRoundTripFull() throws Exception {
        List<Locale> locales = new ArrayList<>(List.of(
                // with script and extension
                new Locale.Builder().setLanguage("en").setRegion("GB").setVariant("VARIANT")
                    .setExtension('x', "dummy").setScript("latn").build(),
                new Locale.Builder().setLanguage("en").setExtension('x', "dummy").setScript("latn").build(),
                new Locale.Builder().setRegion("IN").setExtension('x', "dummy").setScript("latn").build(),
                new Locale.Builder().setLanguage("fr").setRegion("CA")
                    .setExtension('x', "dummy").setScript("latn").build(),
                new Locale.Builder().setRegion("CA").setVariant("VARIANT")
                    .setExtension('x', "dummy").setScript("latn").build(),
                new Locale.Builder().setLanguage("it").setVariant("VARIANT")
                    .setExtension('x', "dummy").setScript("latn").build(),
                // from language tags
                Locale.forLanguageTag("en-US-x-debug"),
                Locale.forLanguageTag("en-US-x-lvariant-POSIX"),
                Locale.forLanguageTag("ar-aao"),
                Locale.forLanguageTag("en-abc-def-us"),
                // special cases
                new Locale("ja", "JP", "JP"),
                new Locale("th", "TH", "TH")));
        // Locale constants
        locales.addAll(List.of(LOCALES));

        for (Locale locale : locales) {
            assertLocale(locale, _roundTrip(locale));
        }
    }

    private Locale _roundTrip(Locale locale) {
        return MAPPER.readValue(MAPPER.writeValueAsString(locale), Locale.class);
    }

    // [databind#6638]: `Locale.toString()` form with script and/or extensions,
    // as written by Jackson 2.x (values and Map keys) and Jackson 3.0 - 3.2 (Map keys)
    @ParameterizedTest
    @CsvSource({
        "zh_TW_#Hant, zh-Hant-TW",
        "sr__#Latn, sr-Latn",
        "en_US_#u-ca-buddhist, en-US-u-ca-buddhist",
        "zh_TW_#Hant_x-java, zh-Hant-TW-x-java",
        // multiple extensions (not handled by 2.x)
        "en_US_#a-foo-u-ca-buddhist, en-US-a-foo-u-ca-buddhist",
        "zh_TW_#Hant_a-foo-u-ca-buddhist-x-java, zh-Hant-TW-a-foo-u-ca-buddhist-x-java",
        "en_GB_VARIANT_#Latn_x-dummy, en-Latn-GB-VARIANT-x-dummy",
        "th_TH_TH_#u-nu-thai, th-TH-u-nu-thai-x-lvariant-TH",
        "ja_JP_JP_#u-ca-japanese, ja-JP-u-ca-japanese-x-lvariant-JP"
    })
    public void testLocaleToStringWithScriptOrExtensions(String legacy, String tag) throws Exception
    {
        Locale expected = Locale.forLanguageTag(tag);
        assertEquals(legacy, expected.toString());

        assertEquals(expected, MAPPER.readValue(q(legacy), Locale.class));

        Map<Locale, Integer> map = MAPPER.readValue("{" + q(legacy) + ":1}",
                new TypeReference<Map<Locale, Integer>>() { });
        assertEquals(Collections.singletonMap(expected, 1), map);
    }

    // [databind#6638]: ill-formed values after "_#" still decoded as before
    @ParameterizedTest
    @ValueSource(strings = {
        "#x",
        // nothing after marker
        "#", "#_",
        // language, script, region or variant where only extensions expected
        "#abc-x-java", "#Latn-x-java", "#GB-x-java", "#POSIX-x-java",
        "#Hant_Latn-x-java", "#x-lvariant-foo", "#x-java-lvariant-foo"
    })
    public void testLocaleToStringWithIllFormedExtensions(String variant) throws Exception
    {
        assertEquals(new Locale("en", "US", variant),
                MAPPER.readValue(q("en_US_" + variant), Locale.class));
    }

    // [databind#6638]: `Locale.toString()` never starts with "_#" (empty String
    // if no language or country), so leading marker still decoded as before
    @Test
    public void testLocaleWithLeadingExtMarker() throws Exception
    {
        assertEquals(new Locale("", "#Latn"),
                MAPPER.readValue(q("_#Latn"), Locale.class));
    }

    private void assertBaseValues(Locale expected, Locale actual) {
        assertEquals(expected.getLanguage(), actual.getLanguage(), "Language mismatch for "+expected);
        assertEquals(expected.getCountry(), actual.getCountry(), "Country mismatch for "+expected);
        assertEquals(expected.getVariant(), actual.getVariant(), "Variant mismatch for "+expected);
    }

    private void assertLocaleWithScript(Locale expected, Locale actual) {
        assertBaseValues(expected, actual);
        assertEquals(expected.getScript(), actual.getScript(), "Script mismatch for "+expected);
    }

    private void assertLocaleWithExtension(Locale expected, Locale actual) {
        assertBaseValues(expected, actual);
        assertEquals(expected.getExtension('x'), actual.getExtension('x'), "Extension mismatch for "+expected);
    }

    private void assertLocale(Locale expected, Locale actual) {
        assertLocaleWithExtension(expected, actual);
        assertEquals(expected.getScript(), actual.getScript(), "Script mismatch for "+expected);
    }

    // https://bugs.chromium.org/p/oss-fuzz/issues/detail?id=47034
    // https://bugs.chromium.org/p/oss-fuzz/issues/detail?id=47036
    // @since 2.14
    @Test
    public void localeFuzz47034And47036() throws Exception
    {
        for (String resource : new String[] {
                "/fuzz/oss-fuzz-47034.json", "/fuzz/oss-fuzz-47036.json" }) {
            Locale loc = MAPPER.readerFor(Locale.class)
                    .without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readValue(getClass().getResourceAsStream(resource));
            assertNotNull(loc, resource);
        }
    }

    // [databind#4009] Locale "" is deserialised as NULL if ACCEPT_EMPTY_STRING_AS_NULL_OBJECT is true
    @Test
    public void localeFromEmptyString() throws Exception
    {
        assertEquals(Locale.ROOT,
                MAPPER.readerFor(Locale.class)
                    .without(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
                        .readValue("\"\""));
        // 06-Jul-2023, tatu: as per [databind#4009] should not become 'null'
        //   just because
        assertEquals(Locale.ROOT,
            MAPPER.readerFor(Locale.class)
                .with(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
                    .readValue("\"\""));
    }

    /*
    /**********************************************************************
    /* Test methods, varargs [databind#5231]
    /**********************************************************************
     */

    // [databind#5231]
    public static class DateTimeParserConfig5231 {
        public Locale[] locales;
        private Locale locale;

        public Locale[] getLocales() {
            return locales;
        }

        public void setLocales(Locale... locales) {
            this.locales = locales;
            if (locales != null && locales.length == 1)
                this.locale = this.locales[0];
        }

        protected void setLocale(final Locale locale) {
            this.locale = locale;
        }

        public Locale getLocale() {
            return locale;
        }
    }

    // [databind#5231]
    @Test
    public void localeVararg5231() {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION)
                .build();

        for (Locale[] locales : new Locale[][] {
                { Locale.US, Locale.UK, Locale.ENGLISH },
                { Locale.JAPANESE }
        }) {
            DateTimeParserConfig5231 cfg = new DateTimeParserConfig5231();
            cfg.setLocales(locales);
            String json = mapper.writeValueAsString(cfg);

            DateTimeParserConfig5231 result = mapper.readValue(json, DateTimeParserConfig5231.class);

            assertNotNull(result);
            assertThat(List.of(result.locales))
                    .containsExactlyInAnyOrder(locales);
        }
    }
}
