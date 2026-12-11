package tools.jackson.databind.ext.jdk9;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

// for [databind#2900]
public class Java9ListsTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = JsonMapper.builder()
            .activateDefaultTypingAsProperty(
                    NoCheckSubTypeValidator.instance,
                    DefaultTyping.NON_FINAL,
                 "@class"
            ).build();

    @Test
    public void testUnmodifiableList() throws Exception
    {
        for (List<String> list : List.of(
                Collections.unmodifiableList(Collections.singletonList("a")),
                Collections.unmodifiableList(List.of("a")))) {
            final String actualJson = MAPPER.writeValueAsString(list);
            final List<?> output = MAPPER.readValue(actualJson, List.class);
            assertEquals(1, output.size(), "Input: "+list.getClass().getName());
        }
    }

    @Test
    public void testJava9ListOf() throws Exception
    {
        ObjectWriter w = MAPPER.writerFor(List.class);
        for (List<String> list : List.of(List.of("a"), List.of("a", "b"),
                List.of("a", "b", "c"), List.<String>of())) {
            List<?> output = MAPPER.readValue(w.writeValueAsString(list), List.class);
            assertEquals(list.size(), output.size(), "Input: "+list);
        }
    }

    @Test
    public void testJava9MapOf() throws Exception
    {
        ObjectWriter w = MAPPER.writerFor(Map.class);
        for (Map<String,String> map : List.of(Map.of("key", "value"),
                Map.of("key", "value", "foo", "bar"),
                Map.of("key", "value", "foo", "bar", "last", "one"),
                Map.<String,String>of())) {
            Map<?,?> output = MAPPER.readValue(w.writeValueAsString(map), Map.class);
            assertEquals(map.size(), output.size(), "Input: "+map);
        }
    }

    // [databind#3344]
    @Test
    public void testJava9SetOf() throws Exception
    {
        ObjectWriter w = MAPPER.writerFor(Set.class);
        Set<?> set = Set.of("a", "b", "c");
        String actualJson = w.writeValueAsString(set);
        Set<?> output = MAPPER.readValue(actualJson, Set.class);
        assertInstanceOf(Set.class, output);
        assertEquals(set, output);
    }
}
