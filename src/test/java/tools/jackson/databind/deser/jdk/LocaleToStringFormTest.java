package tools.jackson.databind.deser.jdk;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * [databind#6638]: values written in {@code Locale.toString()} form, which carries the script and
 * the extensions after {@code "_#"}, must read back as the same {@link Locale}.
 */
public class LocaleToStringFormTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = JsonMapper.builder().build();

    // "zh_TW_#Hant", "sr__#Latn", "en_US_#u-ca-buddhist": what 2.x wrote for Locale values and Map
    // keys, and what 3.0 - 3.2 wrote for Map keys.
    @ParameterizedTest
    @ValueSource(strings = { "zh-Hant-TW", "sr-Latn", "en-US-u-ca-buddhist" })
    public void readToStringForm(String tag) throws Exception
    {
        Locale expected = Locale.forLanguageTag(tag);
        String legacy = expected.toString();

        Locale value = MAPPER.readValue(q(legacy), Locale.class);
        Locale key = MAPPER.readValue(a2q("{'"+legacy+"':1}"),
                new TypeReference<Map<Locale, Integer>>() {}).keySet().iterator().next();

        assertEquals(expected, value);
        assertEquals(expected, key);
    }

    @Test
    public void readToStringFormWithScriptAndExtension() throws Exception
    {
        Locale expected = Locale.forLanguageTag("zh-Hant-TW-x-java");
        assertEquals(expected, MAPPER.readValue(q(expected.toString()), Locale.class));
    }

    @Test
    public void plainOldStyleStillWorks() throws Exception
    {
        assertEquals(new Locale("en", "US"), MAPPER.readValue(q("en_US"), Locale.class));
        assertEquals(new Locale("en", "US", "POSIX"),
                MAPPER.readValue(q("en_US_POSIX"), Locale.class));
    }
}
