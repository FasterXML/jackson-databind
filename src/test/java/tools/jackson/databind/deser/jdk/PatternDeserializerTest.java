package tools.jackson.databind.deser.jdk;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.module.SimpleModule;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

/**
 * Tests for {@link PatternDeserializer}.
 */
public class PatternDeserializerTest
{
    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void patternDeser() throws Exception
    {
        Pattern exp = Pattern.compile("abc:\\s?(\\d+)");
        // Ok: easiest way is to just serialize first; problem
        // is the backslash
        String json = MAPPER.writeValueAsString(exp);
        Pattern result = MAPPER.readValue(json, Pattern.class);
        assertEquals(exp.pattern(), result.pattern());

        // [databind#3290]: actually need to retain at least trailing space
        // (and since we do that, just retain all...)
        exp = Pattern.compile("^WIN\\ ");
        json = MAPPER.writeValueAsString(exp);
        result = MAPPER.readValue(json, Pattern.class);
        assertEquals(exp.pattern(), result.pattern());

        // [databind#3598]: should also handle invalid pattern serialization
        // somewhat gracefully
        try {
            MAPPER.readValue(q("[abc"), Pattern.class);
            fail("Should not pass");
        } catch (InvalidFormatException e) {
            verifyException(e, "Cannot deserialize value of type `java.util.regex.Pattern` from String \"[abc\"");
            verifyException(e, "Invalid pattern, problem");
        }
    }

    @Test
    public void patternLengthLimits() throws Exception
    {
        // No length limit by default
        String longPattern = _longPattern(50_000);
        assertEquals(longPattern, MAPPER.readValue(q(longPattern), Pattern.class).pattern());

        // Maximum length is configurable by explicitly registering the deserializer
        ObjectMapper mapper = _mapperWithMaxLength(10);
        assertEquals("a".repeat(10),
                mapper.readValue(q("a".repeat(10)), Pattern.class).pattern());
        InvalidFormatException e = assertThrows(InvalidFormatException.class,
                () -> mapper.readValue(q("a".repeat(11)), Pattern.class));
        verifyException(e, "regex pattern length (11) exceeds maximum (10)");

        // Length checking can be disabled altogether with UNLIMITED_PATTERN_LENGTH
        assertEquals(longPattern, _mapperWithMaxLength(PatternDeserializer.UNLIMITED_PATTERN_LENGTH)
                .readValue(q(longPattern), Pattern.class).pattern());

        // Invalid max length values
        assertThrows(IllegalArgumentException.class, () -> new PatternDeserializer(0));
        assertThrows(IllegalArgumentException.class, () -> new PatternDeserializer(-2));
        // but -1 means "unlimited", and is accepted
        assertNotNull(new PatternDeserializer(PatternDeserializer.UNLIMITED_PATTERN_LENGTH));
    }

    // Long pattern that starts with a non-literal: JDK's `Pattern.compile()` takes
    // quadratic time (~1 second for 50k chars) to optimize long leading literals
    private static String _longPattern(int literalLength) {
        return "." + "a".repeat(literalLength);
    }

    private ObjectMapper _mapperWithMaxLength(int maxPatternLength) {
        SimpleModule module = new SimpleModule();
        module.addDeserializer(Pattern.class, new PatternDeserializer(maxPatternLength));
        return jsonMapperBuilder().addModule(module).build();
    }
}
