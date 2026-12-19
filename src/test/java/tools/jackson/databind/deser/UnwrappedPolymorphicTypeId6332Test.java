package tools.jackson.databind.deser;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// [databind#6332]: `@JsonUnwrapped` value of a polymorphic type with a property-based
// type id. After #650, only names from `collectAllPropertyNamesTo(...)` were routed to
// unwrapped deserializers, so the type id was dropped (or rejected as unknown) even
// though the unwrapped value's type deserializer requires it.
class UnwrappedPolymorphicTypeId6332Test extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY,
            property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Dog.class, name = "DOG"),
        @JsonSubTypes.Type(value = Cat.class, name = "CAT"),
        @JsonSubTypes.Type(value = Puppy.class, name = "PUPPY")
    })
    interface Pet { }

    static class Dog implements Pet {
        final String name;

        @JsonCreator
        Dog(@JsonProperty("name") String name) { this.name = name; }

        public String getName() { return name; }
        public String getType() { return "DOG"; }
    }

    static class Cat implements Pet {
        @JsonCreator
        Cat(@JsonProperty("name") String name) { }

        public String getType() { return "CAT"; }
    }

    static class NewDog {
        @JsonUnwrapped
        Dog dog;

        final String note;

        @JsonCreator
        NewDog(@JsonProperty("note") String note) { this.note = note; }

        public Dog getDog() { return dog; }
        public String getNote() { return note; }
    }

    // Pre-fix workaround: no-op setter makes the type id a regular property name
    static class Puppy implements Pet {
        final String name;

        @JsonCreator
        Puppy(@JsonProperty("name") String name) { this.name = name; }

        public String getName() { return name; }
        public String getType() { return "PUPPY"; }

        @JsonProperty("type")
        private void setType(String ignored) { }
    }

    static class NewPuppy {
        @JsonUnwrapped
        Puppy puppy;

        final String note;

        @JsonCreator
        NewPuppy(@JsonProperty("note") String note) { this.note = note; }
    }

    // Same, but without a Creator (field-based)
    static class NewDogFields {
        @JsonUnwrapped
        public Dog dog;

        public String note;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Bird.class, name = "BIRD") })
    interface Animal { }

    static class Bird implements Animal {
        public String name;
    }

    static class NewBird {
        @JsonUnwrapped
        public Bird bird;

        public String note;
    }

    // [databind#6689]: any-setter only accepts names with prefix, but type id has none
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Fish.class, name = "FISH") })
    static class Swimmer {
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

    // and same, but with polymorphic value nested within another unwrapped value
    static class Tank {
        @JsonUnwrapped(prefix = "fish_")
        public Swimmer fish;
    }

    static class NewTank {
        @JsonUnwrapped(prefix = "tank_")
        public Tank tank;

        @JsonAnySetter
        public Map<String, Object> other = new LinkedHashMap<>();
    }

    // Builder-based parent
    @JsonDeserialize(builder = BuiltDog.Builder.class)
    static class BuiltDog {
        final Dog dog;
        final String note;

        BuiltDog(Dog dog, String note) {
            this.dog = dog;
            this.note = note;
        }

        @JsonPOJOBuilder(withPrefix = "with")
        static class Builder {
            Dog dog;
            String note;

            @JsonUnwrapped
            public Builder withDog(Dog d) { dog = d; return this; }
            public Builder withNote(String n) { note = n; return this; }

            public BuiltDog build() { return new BuiltDog(dog, note); }
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    private final ObjectMapper STRICT_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private static final String DOG_JSON = """
            {"type":"DOG","name":"Rex","note":"hi"}
            """;

    @Test
    void existingPropertyTypeIdWithCreator() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewDog result = mapper.readValue(DOG_JSON, NewDog.class);
            assertEquals("Rex", result.dog.name);
            assertEquals("hi", result.note);
        }
    }

    @Test
    void existingPropertyTypeIdWithFields() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewDogFields result = mapper.readValue(DOG_JSON, NewDogFields.class);
            assertEquals("Rex", result.dog.name);
            assertEquals("hi", result.note);
        }
    }

    @Test
    void propertyTypeId() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewBird result = mapper.readValue("""
                    {"kind":"BIRD","name":"Tweety","note":"hi"}
                    """, NewBird.class);
            assertEquals("Tweety", result.bird.name);
            assertEquals("hi", result.note);
        }
    }

    @Test
    void roundTrip() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .disable(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        NewDog input = new NewDog("hi");
        input.dog = new Dog("Rex");
        NewDog result = mapper.readValue(mapper.writeValueAsString(input), NewDog.class);
        assertEquals("Rex", result.dog.name);
        assertEquals("hi", result.note);
    }

    @Test
    void typeIdAlsoDeclaredAsProperty() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewPuppy result = mapper.readValue("""
                    {"type":"PUPPY","name":"Rex","note":"hi"}
                    """, NewPuppy.class);
            assertEquals("Rex", result.puppy.name);
            assertEquals("hi", result.note);
        }
        assertThrows(InvalidTypeIdException.class, () -> STRICT_MAPPER.readValue(DOG_JSON, NewPuppy.class));
    }

    @Test
    void typeIdStillValidated() throws Exception
    {
        // Sibling subtype is not assignable to unwrapped `Dog`
        assertThrows(InvalidTypeIdException.class, () -> STRICT_MAPPER.readValue("""
                {"type":"CAT","name":"Tom","note":"hi"}
                """, NewDog.class));
        // Missing type id
        assertThrows(InvalidTypeIdException.class, () -> STRICT_MAPPER.readValue("""
                {"name":"Rex","note":"hi"}
                """, NewDog.class));
    }

    // [databind#650] behavior retained: genuinely unknown properties still fail
    @Test
    void unknownPropertyStillFails() throws Exception
    {
        UnrecognizedPropertyException e = assertThrows(UnrecognizedPropertyException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"type":"DOG","name":"Rex","note":"hi","bogus":1}
                        """, NewDog.class));
        assertEquals("bogus", e.getPropertyName());
    }

    @Test
    void builderBasedParent() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            BuiltDog result = mapper.readValue(DOG_JSON, BuiltDog.class);
            assertEquals("Rex", result.dog.name);
            assertEquals("hi", result.note);
        }
        UnrecognizedPropertyException e = assertThrows(UnrecognizedPropertyException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"type":"DOG","name":"Rex","note":"hi","bogus":1}
                        """, BuiltDog.class));
        assertEquals("bogus", e.getPropertyName());
    }

    // [databind#6689]
    @Test
    void typeIdWithPrefixAndAnySetter() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewFish result = mapper.readValue("""
                    {"kind":"FISH","fish_color":"red","note":"hi"}
                    """, NewFish.class);
            assertEquals(Fish.class, result.fish.getClass());
            // NOTE: prefix not (yet) removed for subtypes, see `UnwrappedPolymorphicPrefix6689Test`
            assertTrue(result.fish.extra.containsValue("red"));
            assertFalse(result.fish.extra.containsKey("kind"));
            assertEquals(Map.of("note", "hi"), result.other);
        }
    }

    // [databind#6689]
    @Test
    void typeIdWithPrefixAndAnySetterNested() throws Exception
    {
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER, STRICT_MAPPER }) {
            NewTank result = mapper.readValue("""
                    {"kind":"FISH","tank_fish_color":"red","note":"hi"}
                    """, NewTank.class);
            assertEquals(Fish.class, result.tank.fish.getClass());
            // NOTE: prefix not (yet) removed for subtypes, see `UnwrappedPolymorphicPrefix6689Test`
            assertTrue(result.tank.fish.extra.containsValue("red"));
            assertFalse(result.tank.fish.extra.containsKey("kind"));
            // NOTE: "note" not (yet) passed to outer any-setter: `UnwrappedNestedPrefix6689Test`
        }
    }

    // Type id alone counts as unwrapped content: value is constructed, not left `null`
    @Test
    void typeIdOnlyWithNullForEmptyUnwrapped() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        NewDogFields result = mapper.readValue("""
                {"type":"DOG","note":"hi"}
                """, NewDogFields.class);
        assertNotNull(result.dog);
        assertNull(result.dog.name);
        assertEquals("hi", result.note);

        // but with no unwrapped content at all, value stays `null`
        result = mapper.readValue("""
                {"note":"hi"}
                """, NewDogFields.class);
        assertNull(result.dog);
        assertEquals("hi", result.note);
    }
}
