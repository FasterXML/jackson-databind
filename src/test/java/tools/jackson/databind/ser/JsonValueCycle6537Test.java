package tools.jackson.databind.ser;

import java.util.*;
import java.util.concurrent.*;

import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
public class JsonValueCycle6537Test
{
    record OptionalNode(@JsonValue Optional<OptionalNode> next) {}
    record DirectNode(@JsonValue DirectNode next) {}

    record MutualA(@JsonValue Optional<MutualB> b) {}
    record MutualB(@JsonValue Optional<MutualA> a) {}

    record ListNode(@JsonValue List<ListNode> children) {}
    record MapNode(@JsonValue Map<String, MapNode> children) {}
    record ArrayNode(@JsonValue ArrayNode[] children) {}

    static class NonFinalOptionalNode {
        @JsonValue
        Optional<NonFinalOptionalNode> next;

        NonFinalOptionalNode(Optional<NonFinalOptionalNode> n) { next = n; }
    }

    record OptionalNodeHolder(OptionalNode node) {}

    record PlainRecursiveRecord(Optional<PlainRecursiveRecord> next) {}

    record GenericValue<T>(@JsonValue T value) {}

    static class BaseValue {
        public String base = "base";
    }

    @JsonPropertyOrder({ "base", "derived" })
    static class DerivedValue extends BaseValue {
        public String derived = "derived";
    }

    record Wrapper(GenericValue<GenericValue<BaseValue>> value) {}

    @JsonPropertyOrder({ "base", "child" })
    static class RecursiveDeclaredTypeBaseContent {
        public String base = "base";
        public RecursiveDeclaredTypeNode child;

        RecursiveDeclaredTypeBaseContent(RecursiveDeclaredTypeNode child) {
            this.child = child;
        }
    }

    @JsonPropertyOrder({ "base", "child", "extra" })
    static class RecursiveDeclaredTypeDerivedContent extends RecursiveDeclaredTypeBaseContent {
        public String extra = "extra";

        RecursiveDeclaredTypeDerivedContent(RecursiveDeclaredTypeNode child) {
            super(child);
        }
    }

    static class RecursiveDeclaredTypeNode {
        @JsonValue
        final RecursiveDeclaredTypeBaseContent value;

        RecursiveDeclaredTypeNode(RecursiveDeclaredTypeBaseContent value) {
            this.value = value;
        }
    }

    private static ObjectMapper mapper(boolean staticTyping) {
        JsonMapper.Builder builder = JsonMapper.builder();
        if (staticTyping) {
            builder.enable(MapperFeature.USE_STATIC_TYPING);
        }
        return builder.build();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void optionalNodeEmptyRoot(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("null", mapper.writeValueAsString(new OptionalNode(Optional.empty())));
        assertEquals("null", mapper.writeValueAsString(
                new OptionalNode(Optional.of(new OptionalNode(Optional.empty())))));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void optionalNodeEmptyNestedBean(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("{\"node\":null}", mapper.writeValueAsString(new OptionalNodeHolder(new OptionalNode(Optional.empty()))));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void directNullSelfAccessor(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("null", mapper.writeValueAsString(new DirectNode(null)));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void mutualEmptyOptional(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("null", mapper.writeValueAsString(new MutualA(Optional.empty())));
        assertEquals("null", mapper.writeValueAsString(new MutualB(Optional.empty())));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void listCycleEmptyAndOneLevel(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);

        assertEquals("[]", mapper.writeValueAsString(new ListNode(List.of())));
        assertEquals("[[]]", mapper.writeValueAsString(new ListNode(List.of(new ListNode(List.of())))));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void mapCycleEmptyAndOneLevel(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("{}", mapper.writeValueAsString(new MapNode(Map.of())));
        assertEquals("{\"child\":{}}", mapper.writeValueAsString(new MapNode(Map.of("child", new MapNode(Map.of())))));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void arrayCycleEmptyAndOneLevel(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("[]", mapper.writeValueAsString(new ArrayNode(new ArrayNode[0])));
        assertEquals("[[]]", mapper.writeValueAsString(new ArrayNode(new ArrayNode[]{ new ArrayNode(new ArrayNode[0]) })));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void nonFinalOptionalType(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("null", mapper.writeValueAsString(new NonFinalOptionalNode(Optional.empty())));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void plainRecursiveRecordWithoutJsonValue(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        assertEquals("{\"next\":null}", mapper.writeValueAsString(new PlainRecursiveRecord(Optional.empty())));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void nestedGenericJsonValueFinite(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        GenericValue<GenericValue<BaseValue>> value =
                new GenericValue<>(new GenericValue<BaseValue>(new DerivedValue()));
        String json = mapper.writeValueAsString(new Wrapper(value));
        if (staticTyping) {
            assertEquals("{\"value\":{\"base\":\"base\"}}", json);
        } else {
            assertEquals("{\"value\":{\"base\":\"base\",\"derived\":\"derived\"}}", json);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void concurrentFiniteJsonValueSerialization(boolean staticTyping) throws Exception {
        ObjectMapper mapper = mapper(staticTyping);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Future<Void>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(executor.submit(() -> {
                    for (int j = 0; j < 8; j++) {
                        assertEquals("null", mapper.writeValueAsString(new OptionalNode(Optional.empty())));
                        assertEquals("null", mapper.writeValueAsString(
                                new OptionalNode(Optional.of(new OptionalNode(Optional.empty())))));
                        assertEquals("[[]]", mapper.writeValueAsString(
                                new ListNode(List.of(new ListNode(List.of())))));
                    }
                    return null;
                }));
            }
            for (Future<Void> f : futures) {
                f.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void recursiveDeclaredTypeGlobalTypingWarmOrderIndependent(boolean staticTyping) throws Exception {
        RecursiveDeclaredTypeNode outer = new RecursiveDeclaredTypeNode(
                new RecursiveDeclaredTypeDerivedContent(
                        new RecursiveDeclaredTypeNode(new RecursiveDeclaredTypeDerivedContent(null))));
        String expected = staticTyping
                ? "{\"base\":\"base\",\"child\":{\"base\":\"base\",\"child\":null}}"
                : "{\"base\":\"base\",\"child\":{\"base\":\"base\",\"child\":null,\"extra\":\"extra\"},\"extra\":\"extra\"}";

        ObjectMapper nodeFirst = mapper(staticTyping);
        String nodeFirst1 = nodeFirst.writeValueAsString(outer);
        String nodeFirst2 = nodeFirst.writeValueAsString(outer);

        ObjectMapper baseFirst = mapper(staticTyping);
        String baseFirstPlain = baseFirst.writeValueAsString(
                new RecursiveDeclaredTypeBaseContent(null));
        String baseFirstOuter1 = baseFirst.writeValueAsString(outer);
        String baseFirstOuter2 = baseFirst.writeValueAsString(outer);

        assertAll(
            () -> assertEquals(expected, nodeFirst1),
            () -> assertEquals(expected, nodeFirst2),
            () -> assertEquals("{\"base\":\"base\",\"child\":null}", baseFirstPlain),
            () -> assertEquals(expected, baseFirstOuter1),
            () -> assertEquals(expected, baseFirstOuter2)
        );
    }

}
