package tools.jackson.databind.tofix;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.failure.JacksonTestFailureExpected;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Follow-up to [databind#6689]: prefix/suffix of `@JsonUnwrapped` is not applied to
// polymorphic values, since `TypeDeserializer` looks up deserializer of the actual
// subtype without "unwrapping" it. So regular properties are not matched, and
// any-setter gets names with prefix, as well as properties of the enclosing bean.
class UnwrappedPolymorphicPrefix6689Test extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Fish.class, name = "FISH") })
    static class Swimmer {
        public int size;

        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    static class Fish extends Swimmer { }

    static class NewFish {
        @JsonUnwrapped(prefix = "fish_")
        public Swimmer fish;

        @JsonAnySetter
        public Map<String, Object> other = new LinkedHashMap<>();
    }

    static class Tank {
        @JsonUnwrapped(prefix = "fish_")
        public Swimmer fish;
    }

    static class NewTank {
        @JsonUnwrapped(prefix = "tank_")
        public Tank tank;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @JacksonTestFailureExpected
    @Test
    void prefixRemovedForRegularProperty() throws Exception
    {
        NewFish result = MAPPER.readValue("""
                {"kind":"FISH","fish_size":3}
                """, NewFish.class);
        assertEquals(3, result.fish.size);
    }

    @JacksonTestFailureExpected
    @Test
    void prefixRemovedForAnySetter() throws Exception
    {
        NewFish result = MAPPER.readValue("""
                {"kind":"FISH","fish_color":"red"}
                """, NewFish.class);
        assertEquals(Map.of("color", "red"), result.fish.extra);
    }

    @JacksonTestFailureExpected
    @Test
    void prefixRemovedForAnySetterNested() throws Exception
    {
        NewTank result = MAPPER.readValue("""
                {"kind":"FISH","tank_fish_color":"red"}
                """, NewTank.class);
        assertEquals(Map.of("color", "red"), result.tank.fish.extra);
    }

    @JacksonTestFailureExpected
    @Test
    void outerPropertiesNotPassedToAnySetter() throws Exception
    {
        NewFish result = MAPPER.readValue("""
                {"kind":"FISH","note":"hi"}
                """, NewFish.class);
        assertEquals(Map.of("note", "hi"), result.other);
        assertEquals(Map.of(), result.fish.extra);
    }
}
