package tools.jackson.databind.deser.jdk;

import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonMerge;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class SetDuplicateElements6177Test extends DatabindTestUtil
{
    private static final DeserializationFeature FEATURE =
            DeserializationFeature.FAIL_ON_DUPLICATE_SET_ELEMENTS;

    private static final TypeReference<Set<String>> STRING_SET = new TypeReference<>() { };
    private static final TypeReference<Set<Integer>> INT_SET = new TypeReference<>() { };

    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectReader STRICT_READER = MAPPER.reader().with(FEATURE);

    enum Color {
        @JsonAlias("rouge")
        RED,
        BLUE
    }

    static class StringValues {
        @JsonSetter(contentNulls = Nulls.SKIP)
        public Set<String> values;

        @JsonDeserialize(contentUsing = LowerCaseDeserializer.class)
        public Set<String> normalized;
    }

    static class LowerCaseDeserializer extends StdDeserializer<String> {
        LowerCaseDeserializer() { super(String.class); }

        @Override
        public String deserialize(JsonParser p, DeserializationContext ctxt) {
            return p.getString().toLowerCase(Locale.ROOT);
        }
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id")
    static class Item {
        public int id;
    }

    // All instances equal, regardless of id
    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id")
    static class EqualItem {
        public int id;

        @Override
        public boolean equals(Object o) { return o instanceof EqualItem; }

        @Override
        public int hashCode() { return 1; }
    }

    static class MergedReferences {
        @JsonMerge
        public Set<EqualItem> values = new HashSet<>(Set.of(new EqualItem()));
        public EqualItem target;
    }

    static class Strict {
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<Integer> ints;
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<String> strings;
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public EnumSet<Color> enums;
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<Item> items;
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public List<Set<Integer>> nested;
        @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public ArrayBlockingQueue<Integer> queue;
        // Value to update is a Set, although declared type is not
        @JsonMerge
        @JsonFormat(with = { JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS,
                JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY })
        public Collection<Integer> merged = new HashSet<>(Set.of(1));

        public Set<Integer> plain;
    }

    static class Lenient {
        @JsonFormat(without = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<Integer> ints;
        @JsonFormat(without = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<String> strings;
        @JsonFormat(without = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public EnumSet<Color> enums;
        @JsonFormat(without = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
        public Set<Item> items;
    }

    @JsonFormat(with = JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS)
    static class StrictIntSet extends LinkedHashSet<Integer> {
        private static final long serialVersionUID = 1L;
    }

    static class References {
        public Set<Item> values;
        public Item target;
    }

    @Test
    void duplicatesAllowedByDefault() {
        assertEquals(Set.of("a"), MAPPER.readValue("[\"a\",\"a\"]", STRING_SET));
        assertEquals(Set.of(1), MAPPER.readValue("[1,1]", INT_SET));
        assertEquals(EnumSet.of(Color.RED), MAPPER.readValue("[\"RED\",\"rouge\"]",
                new TypeReference<EnumSet<Color>>() { }));
    }

    @Test
    void duplicatesInListsArePreserved() {
        assertEquals(List.of("a", "a"), STRICT_READER.forType(new TypeReference<List<String>>() { })
                .readValue("[\"a\",\"a\"]"));
        assertEquals(List.of(1, 1), STRICT_READER.forType(new TypeReference<List<Integer>>() { })
                .readValue("[1,1]"));
    }

    @Test
    void duplicateAfterCoercion() {
        ObjectReader reader = STRICT_READER.forType(INT_SET);
        assertEquals(Set.of(1, 2), reader.readValue("[1,2]"));
        _assertDuplicate(reader, "[1,\"1\"]", 1);
        assertEquals(Set.of(1), reader.without(FEATURE).readValue("[1,\"1\"]"));
    }

    @Test
    void duplicateIndexWithExceptionWrappingDisabled() {
        ObjectReader reader = STRICT_READER.forType(INT_SET)
                .without(DeserializationFeature.WRAP_EXCEPTIONS);
        _assertDuplicateMessage(reader, "[1,1]", 1);
    }

    @Test
    void duplicateNullElement() {
        _assertDuplicate(STRICT_READER.forType(INT_SET), "[null,null]", 1);
    }

    @Test
    void skippedNullStillCountsTowardArrayIndex() {
        ObjectReader reader = STRICT_READER.forType(StringValues.class);
        StringValues unique = reader.readValue("{\"values\":[\"a\",null,\"b\"]}");
        assertEquals(Set.of("a", "b"), unique.values);

        MismatchedInputException e = _assertDuplicate(reader,
                "{\"values\":[\"a\",null,\"a\"]}", 2);
        assertEquals("values", e.getPath().get(0).getPropertyName());
    }

    @Test
    void duplicateAfterCustomStringDeserialization() {
        _assertDuplicate(STRICT_READER.forType(StringValues.class),
                "{\"normalized\":[\"A\",\"a\"]}", 1);
    }

    @Test
    void duplicateEnumConstantThroughAlias() {
        _assertDuplicate(STRICT_READER.forType(new TypeReference<EnumSet<Color>>() { }),
                "[\"RED\",\"rouge\"]", 1);
    }

    @Test
    void pathIndexWhenReadingNextEnumFails() {
        ObjectReader reader = STRICT_READER.forType(new TypeReference<EnumSet<Color>>() { });
        JacksonException e = assertThrows(JacksonException.class, () -> reader.readValue("[x]"));
        assertEquals(0, e.getPath().get(0).getIndex());
        e = assertThrows(JacksonException.class, () -> reader.readValue("[\"RED\",x]"));
        assertEquals(1, e.getPath().get(0).getIndex());
    }

    @Test
    void duplicateAccordingToExistingSetsComparator() {
        SortedSet<String> existing = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        existing.add("a");
        ObjectReader reader = STRICT_READER.forType(STRING_SET).withValueToUpdate(existing);
        _assertDuplicate(reader, "[\"A\"]", 0);
    }

    @Test
    void duplicateForwardReference() {
        _assertDuplicateMessage(STRICT_READER.forType(References.class),
                "{\"values\":[1,1],\"target\":{\"id\":1}}", -1);
    }

    @Test
    void duplicateBufferedBehindForwardReference() {
        _assertDuplicateMessage(STRICT_READER.forType(References.class),
                "{\"values\":[1,{\"id\":2},2],\"target\":{\"id\":1}}", -1);
    }

    @Test
    void singleValueDuplicatesExistingElement() {
        _assertSingleValueDuplicate(INT_SET, () -> new HashSet<>(Set.of(1)), "1", "2");
        _assertSingleValueDuplicate(STRING_SET, () -> new HashSet<>(Set.of("a")), "\"a\"", "\"b\"");
        _assertSingleValueDuplicate(new TypeReference<EnumSet<Color>>() { },
                () -> EnumSet.of(Color.RED), "\"rouge\"", "\"BLUE\"");
    }

    @Test
    void singleValueDuplicatesExistingNull() {
        // Empty String coerced to `null` Integer
        _assertSingleValueDuplicate(INT_SET, () -> new HashSet<>(Collections.singleton(null)),
                "\"\"", "1");
    }

    @Test
    void singleValueWithObjectIdDuplicatesExistingElement() {
        ObjectReader reader = STRICT_READER.forType(MergedReferences.class)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
        _assertDuplicateWithObjectId(reader, """
                {"values":{"id":1}}
                """, 0);
        // and via forward reference
        String json = """
                {"values":1,"target":{"id":1}}
                """;
        _assertDuplicateMessage(reader, json, -1);
        MergedReferences result = reader.without(FEATURE).readValue(json);
        assertEquals(1, result.values.size());
    }

    // // // Per-property and per-type overrides

    @Test
    void propertyOverrideEnables() {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        _assertDuplicate(reader, """
                {"ints":[1,1]}
                """, 1);
        _assertDuplicate(reader, """
                {"strings":["a","a"]}
                """, 1);
        _assertDuplicate(reader, """
                {"enums":["RED","rouge"]}
                """, 1);
        _assertDuplicateWithObjectId(reader, """
                {"items":[{"id":1},1]}
                """, 1);
        // Other properties not affected
        assertEquals(Set.of(1), reader.<Strict>readValue("""
                {"plain":[1,1]}
                """).plain);
    }

    @Test
    void propertyOverrideDisables() {
        Lenient result = STRICT_READER.forType(Lenient.class).readValue("""
                {"ints":[1,1], "strings":["a","a"], "enums":["RED","rouge"], "items":[{"id":1},1]}
                """);
        assertEquals(Set.of(1), result.ints);
        assertEquals(Set.of("a"), result.strings);
        assertEquals(EnumSet.of(Color.RED), result.enums);
        assertEquals(1, result.items.size());
    }

    @Test
    void propertyOverrideWithNestedAndNonSets() {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        // Like other format features, applies to nested values too
        _assertDuplicate(reader, """
                {"nested":[[1],[2,2]]}
                """, 1);
        Strict result = reader.readValue("""
                {"nested":[[1],[1]], "queue":[1,1]}
                """);
        assertEquals(List.of(Set.of(1), Set.of(1)), result.nested);
        assertEquals(List.of(1, 1), new ArrayList<>(result.queue));
    }

    @Test
    void propertyOverrideWhenMergingIntoSet() {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        _assertDuplicate(reader, """
                {"merged":[2,1]}
                """, 1);
        _assertDuplicate(reader, """
                {"merged":1}
                """, 0);
        assertEquals(Set.of(1, 2), reader.<Strict>readValue("""
                {"merged":2}
                """).merged);
    }

    @Test
    void classAnnotationEnables() {
        _assertDuplicate(MAPPER.readerFor(StrictIntSet.class), "[1,1]", 1);
    }

    @Test
    void configOverrideForType() {
        JsonFormat.Value strict = JsonFormat.Value.empty()
                .withFeature(JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS);
        ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(Set.class, o -> o.setFormat(strict))
                .withConfigOverride(EnumSet.class, o -> o.setFormat(strict))
                .build();
        _assertDuplicate(mapper.readerFor(INT_SET), "[1,1]", 1);
        _assertDuplicate(mapper.readerFor(STRING_SET), """
                ["a","a"]
                """, 1);
        _assertDuplicate(mapper.readerFor(new TypeReference<EnumSet<Color>>() { }), """
                ["RED","rouge"]
                """, 1);
        // but property annotation has precedence
        assertEquals(Set.of(1), mapper.readerFor(Lenient.class).<Lenient>readValue("""
                {"ints":[1,1]}
                """).ints);
    }

    private <T> void _assertSingleValueDuplicate(TypeReference<? extends Set<T>> type,
            Supplier<? extends Set<T>> existing, String duplicate, String unique)
    {
        ObjectReader reader = STRICT_READER.forType(type)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
        _assertDuplicate(reader.withValueToUpdate(existing.get()), duplicate, 0);

        Set<T> updated = reader.withValueToUpdate(existing.get()).readValue(unique);
        assertEquals(2, updated.size());
        updated = reader.without(FEATURE).withValueToUpdate(existing.get()).readValue(duplicate);
        assertEquals(existing.get(), updated);
    }

    private MismatchedInputException _assertDuplicate(ObjectReader reader, String json, int index) {
        MismatchedInputException e = _assertDuplicateMessage(reader, json, index);
        assertEquals(index, e.getPath().get(e.getPath().size() - 1).getIndex());
        return e;
    }

    // With Object Ids index is only included in path, not in message
    private void _assertDuplicateWithObjectId(ObjectReader reader, String json, int index) {
        MismatchedInputException e = _assertDuplicateMessage(reader, json, -1);
        assertEquals(index, e.getPath().get(e.getPath().size() - 1).getIndex());
    }

    private MismatchedInputException _assertDuplicateMessage(ObjectReader reader, String json, int index) {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> reader.readValue(json));
        verifyException(e, "Duplicate element for Set"
                + ((index < 0) ? "" : " at array index " + index)
                + ": not allowed when `FAIL_ON_DUPLICATE_SET_ELEMENTS` enabled");
        return e;
    }
}
