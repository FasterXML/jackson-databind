package com.fasterxml.jackson.databind.deser.jdk;

import java.io.IOException;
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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class SetDuplicateElements6177Test extends DatabindTestUtil
{
    private static final DeserializationFeature FEATURE =
            DeserializationFeature.FAIL_ON_DUPLICATE_SET_ELEMENTS;

    private static final TypeReference<Set<String>> STRING_SET = new TypeReference<Set<String>>() { };
    private static final TypeReference<Set<Integer>> INT_SET = new TypeReference<Set<Integer>>() { };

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
        public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            return p.getText().toLowerCase(Locale.ROOT);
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
        public Set<EqualItem> values = setOf(new EqualItem());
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
        public Collection<Integer> merged = setOf(1);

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

    static class References {
        public Set<Item> values;
        public Item target;
    }

    @Test
    void duplicatesAllowedByDefault() throws Exception {
        assertEquals(setOf("a"), MAPPER.readValue("[\"a\",\"a\"]", STRING_SET));
        assertEquals(setOf(1), MAPPER.readValue("[1,1]", INT_SET));
        assertEquals(EnumSet.of(Color.RED), MAPPER.readValue("[\"RED\",\"rouge\"]",
                new TypeReference<EnumSet<Color>>() { }));
    }

    @Test
    void duplicatesInListsArePreserved() throws Exception {
        assertEquals(Arrays.asList("a", "a"), STRICT_READER.forType(new TypeReference<List<String>>() { })
                .readValue("[\"a\",\"a\"]"));
        assertEquals(Arrays.asList(1, 1), STRICT_READER.forType(new TypeReference<List<Integer>>() { })
                .readValue("[1,1]"));
    }

    @Test
    void duplicateAfterCoercion() throws Exception {
        ObjectReader reader = STRICT_READER.forType(INT_SET);
        assertEquals(setOf(1, 2), reader.readValue("[1,2]"));
        _assertDuplicate(reader, "[1,\"1\"]", 1);
        assertEquals(setOf(1), reader.without(FEATURE).readValue("[1,\"1\"]"));
    }

    @Test
    void duplicateIndexWithExceptionWrappingDisabled() throws Exception {
        ObjectReader reader = STRICT_READER.forType(INT_SET)
                .without(DeserializationFeature.WRAP_EXCEPTIONS);
        _assertDuplicateMessage(reader, "[1,1]", 1);
    }

    @Test
    void duplicateNullElement() throws Exception {
        _assertDuplicate(STRICT_READER.forType(INT_SET), "[null,null]", 1);
    }

    @Test
    void skippedNullStillCountsTowardArrayIndex() throws Exception {
        ObjectReader reader = STRICT_READER.forType(StringValues.class);
        StringValues unique = reader.readValue("{\"values\":[\"a\",null,\"b\"]}");
        assertEquals(setOf("a", "b"), unique.values);

        MismatchedInputException e = _assertDuplicate(reader,
                "{\"values\":[\"a\",null,\"a\"]}", 2);
        assertEquals("values", e.getPath().get(0).getFieldName());
    }

    @Test
    void duplicateAfterCustomStringDeserialization() throws Exception {
        _assertDuplicate(STRICT_READER.forType(StringValues.class),
                "{\"normalized\":[\"A\",\"a\"]}", 1);
    }

    @Test
    void duplicateEnumConstantThroughAlias() throws Exception {
        _assertDuplicate(STRICT_READER.forType(new TypeReference<EnumSet<Color>>() { }),
                "[\"RED\",\"rouge\"]", 1);
    }

    @Test
    void pathIndexWhenReadingNextEnumFails() {
        ObjectReader reader = STRICT_READER.forType(new TypeReference<EnumSet<Color>>() { });
        JsonMappingException e = assertThrows(JsonMappingException.class, () -> reader.readValue("[x]"));
        assertEquals(0, e.getPath().get(0).getIndex());
        e = assertThrows(JsonMappingException.class, () -> reader.readValue("[\"RED\",x]"));
        assertEquals(1, e.getPath().get(0).getIndex());
    }

    @Test
    void duplicateAccordingToExistingSetsComparator() throws Exception {
        SortedSet<String> existing = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        existing.add("a");
        ObjectReader reader = STRICT_READER.forType(STRING_SET).withValueToUpdate(existing);
        _assertDuplicate(reader, "[\"A\"]", 0);
    }

    @Test
    void duplicateForwardReference() throws Exception {
        _assertDuplicateMessage(STRICT_READER.forType(References.class),
                "{\"values\":[1,1],\"target\":{\"id\":1}}", -1);
    }

    @Test
    void duplicateBufferedBehindForwardReference() throws Exception {
        _assertDuplicateMessage(STRICT_READER.forType(References.class),
                "{\"values\":[1,{\"id\":2},2],\"target\":{\"id\":1}}", -1);
    }

    @Test
    void singleValueDuplicatesExistingElement() throws Exception {
        _assertSingleValueDuplicate(INT_SET, () -> setOf(1), "1", "2");
        _assertSingleValueDuplicate(STRING_SET, () -> setOf("a"), "\"a\"", "\"b\"");
        _assertSingleValueDuplicate(new TypeReference<EnumSet<Color>>() { },
                () -> EnumSet.of(Color.RED), "\"rouge\"", "\"BLUE\"");
    }

    @Test
    void singleValueDuplicatesExistingNull() throws Exception {
        // Empty String coerced to `null` Integer
        _assertSingleValueDuplicate(INT_SET, () -> new HashSet<>(Collections.singleton(null)),
                "\"\"", "1");
    }

    @Test
    void singleValueWithObjectIdDuplicatesExistingElement() throws Exception {
        ObjectReader reader = STRICT_READER.forType(MergedReferences.class)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
        _assertDuplicateWithObjectId(reader, "{\"values\":{\"id\":1}}", 0);
        // and via forward reference
        String json = "{\"values\":1,\"target\":{\"id\":1}}";
        _assertDuplicateMessage(reader, json, -1);
        MergedReferences result = reader.without(FEATURE).readValue(json);
        assertEquals(1, result.values.size());
    }

    // // // Per-property and per-type overrides

    @Test
    void propertyOverrideEnables() throws Exception {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        _assertDuplicate(reader, "{\"ints\":[1,1]}", 1);
        _assertDuplicate(reader, "{\"strings\":[\"a\",\"a\"]}", 1);
        _assertDuplicate(reader, "{\"enums\":[\"RED\",\"rouge\"]}", 1);
        _assertDuplicateWithObjectId(reader, "{\"items\":[{\"id\":1},1]}", 1);
        // Other properties not affected
        assertEquals(setOf(1), reader.<Strict>readValue("{\"plain\":[1,1]}").plain);
    }

    @Test
    void propertyOverrideDisables() throws Exception {
        Lenient result = STRICT_READER.forType(Lenient.class).readValue(
                "{\"ints\":[1,1], \"strings\":[\"a\",\"a\"],"
                +" \"enums\":[\"RED\",\"rouge\"], \"items\":[{\"id\":1},1]}");
        assertEquals(setOf(1), result.ints);
        assertEquals(setOf("a"), result.strings);
        assertEquals(EnumSet.of(Color.RED), result.enums);
        assertEquals(1, result.items.size());
    }

    @Test
    void propertyOverrideWithNestedAndNonSets() throws Exception {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        // Like other format features, applies to nested values too
        _assertDuplicate(reader, "{\"nested\":[[1],[2,2]]}", 1);
        Strict result = reader.readValue("{\"nested\":[[1],[1]], \"queue\":[1,1]}");
        assertEquals(Arrays.asList(setOf(1), setOf(1)), result.nested);
        assertEquals(Arrays.asList(1, 1), new ArrayList<>(result.queue));
    }

    @Test
    void propertyOverrideWhenMergingIntoSet() throws Exception {
        ObjectReader reader = MAPPER.readerFor(Strict.class);
        _assertDuplicate(reader, "{\"merged\":[2,1]}", 1);
        _assertDuplicate(reader, "{\"merged\":1}", 0);
        assertEquals(setOf(1, 2), reader.<Strict>readValue("{\"merged\":2}").merged);
    }

    @Test
    void configOverrideForType() throws Exception {
        JsonFormat.Value strict = JsonFormat.Value.empty()
                .withFeature(JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS);
        ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(Set.class, o -> o.setFormat(strict))
                .withConfigOverride(EnumSet.class, o -> o.setFormat(strict))
                .build();
        _assertDuplicate(mapper.readerFor(INT_SET), "[1,1]", 1);
        _assertDuplicate(mapper.readerFor(STRING_SET), "[\"a\",\"a\"]", 1);
        _assertDuplicate(mapper.readerFor(new TypeReference<EnumSet<Color>>() { }), "[\"RED\",\"rouge\"]", 1);
        // but property annotation has precedence
        assertEquals(setOf(1), mapper.readerFor(Lenient.class).<Lenient>readValue("{\"ints\":[1,1]}").ints);
    }

    @SafeVarargs
    private static <T> Set<T> setOf(T... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private <T> void _assertSingleValueDuplicate(TypeReference<? extends Set<T>> type,
            Supplier<? extends Set<T>> existing, String duplicate, String unique)
        throws Exception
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
