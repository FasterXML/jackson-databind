package com.fasterxml.jackson.databind.jsontype.vld;

import java.io.Serializable;
import java.net.URL;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.atomic.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;
import com.fasterxml.jackson.databind.type.TypeFactory;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link PolymorphicTypeValidator#isKnownSafeType} and
 * {@link BasicPolymorphicTypeValidator.Builder#allowIfSubTypeIsKnownSafe()}.
 */
public class BasicPTVKnownSafeTypesTest extends DatabindTestUtil
{
    static final List<String> INSTANTIATIONS = new ArrayList<>();

    public static class Allowed {
        public String x;
    }

    public static class NotAllowed {
        public String x;

        public NotAllowed() {
            INSTANTIATIONS.add(NotAllowed.class.getName());
        }
    }

    public enum AnEnum { A, B }

    public enum EnumWithBody { A { }, B }

    static class Wrapper {
        @JsonTypeInfo(use = Id.CLASS, include = As.WRAPPER_ARRAY)
        public Object value;
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                    .allowIfSubTypeIsKnownSafe()
                    .allowIfSubType(Allowed.class)
                    .build())
            .build();

    // Wraps value with given type id, as JSON
    private static String wrapped(String typeId, String valueJson) {
        return String.format("{\"value\":[\"%s\",%s]}", typeId, valueJson);
    }

    @Test
    void knownSafeTypes()
    {
        final TypeFactory tf = MAPPER.getTypeFactory();
        for (Class<?> cls : new Class<?>[] { Object.class, String.class, Integer.class,
                Integer.TYPE, Number.class, CharSequence.class, UUID.class, AnEnum.class,
                EnumWithBody.class, Enum.class,
                AtomicBoolean.class, AtomicInteger.class, AtomicLong.class, StringBuilder.class,
                StringBuffer.class,
                ArrayList.class, HashMap.class, EnumSet.class, EnumMap.class,
                AtomicReference.class, ConcurrentHashMap.class,
                // JDK-internal implementation type
                Arrays.asList().getClass(),
                LocalDate.class, ZoneId.class,
                Object[].class, String[].class, int[][].class, AnEnum[].class }) {
            assertTrue(PolymorphicTypeValidator.isKnownSafeType(tf.constructType(cls)),
                    "Should be known safe: "+cls.getName());
        }
        assertTrue(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructCollectionType(ArrayList.class, String.class)));
        assertTrue(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructMapType(TreeMap.class, String.class, LocalDate[].class)));

        for (Class<?> cls : new Class<?>[] { NotAllowed.class, Allowed.class,
                Serializable.class, URL.class, Timer.class,
                // not all of `java.time`
                Clock.class,
                // nor classes of enum constants
                EnumWithBody.A.getClass(),
                // nor containers with unsafe type parameter bounds
                DelayQueue.class,
                // arrays only if element type is safe
                NotAllowed[].class, NotAllowed[][].class }) {
            assertFalse(PolymorphicTypeValidator.isKnownSafeType(tf.constructType(cls)),
                    "Should not be known safe: "+cls.getName());
        }
        // ... as are containers, only if key and content types are
        assertFalse(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructCollectionType(ArrayList.class, NotAllowed.class)));
        assertFalse(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructMapType(HashMap.class, NotAllowed.class, String.class)));
        assertFalse(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructMapType(HashMap.class, String.class, NotAllowed[].class)));
        assertFalse(PolymorphicTypeValidator.isKnownSafeType(
                tf.constructReferenceType(AtomicReference.class, tf.constructType(NotAllowed.class))));
    }

    @Test
    void allowsKnownSafeTypes() throws Exception
    {
        Wrapper w = MAPPER.readValue(wrapped("java.util.UUID",
                "\"00000000-0000-0001-0000-000000000002\""), Wrapper.class);
        assertEquals(UUID.class, w.value.getClass());

        w = MAPPER.readValue(wrapped("java.util.TreeMap<java.lang.String,java.lang.Integer>",
                "{\"a\":1}"), Wrapper.class);
        assertEquals(TreeMap.class, w.value.getClass());
        assertEquals(Integer.valueOf(1), ((Map<?,?>) w.value).get("a"));

        w = MAPPER.readValue(wrapped(AnEnum.class.getName(), "\"B\""), Wrapper.class);
        assertEquals(AnEnum.B, w.value);

        w = MAPPER.readValue(wrapped("java.util.EnumSet<"+AnEnum.class.getName()+">",
                "[\"B\"]"), Wrapper.class);
        assertEquals(EnumSet.of(AnEnum.B), w.value);

        w = MAPPER.readValue(wrapped("java.util.concurrent.atomic.AtomicLong", "123"),
                Wrapper.class);
        assertEquals(123L, ((AtomicLong) w.value).get());

        w = MAPPER.readValue(wrapped("java.lang.StringBuilder", "\"abc\""), Wrapper.class);
        assertEquals("abc", ((StringBuilder) w.value).toString());

        w = MAPPER.readValue(wrapped("java.lang.StringBuffer", "\"abc\""), Wrapper.class);
        assertEquals("abc", ((StringBuffer) w.value).toString());

        // `Object` (untyped), `Object[]`, reference types
        w = MAPPER.readValue(wrapped("java.lang.Object", "{\"a\":1}"), Wrapper.class);
        assertEquals(Collections.singletonMap("a", 1), w.value);

        w = MAPPER.readValue(wrapped("[Ljava.lang.Object;", "[\"a\",1]"), Wrapper.class);
        assertArrayEquals(new Object[] { "a", 1 }, (Object[]) w.value);

        w = MAPPER.readValue(wrapped("java.util.concurrent.atomic.AtomicReference<java.lang.String>",
                "\"abc\""), Wrapper.class);
        assertEquals("abc", ((AtomicReference<?>) w.value).get());
    }

    @Test
    void allowsExplicitlyAllowed() throws Exception
    {
        Wrapper w = MAPPER.readValue(wrapped(Allowed.class.getName(), "{\"x\":\"foo\"}"),
                Wrapper.class);
        assertEquals(Allowed.class, w.value.getClass());

        // also as type parameter of a safe container
        w = MAPPER.readValue(wrapped("java.util.ArrayList<"+Allowed.class.getName()+">",
                "[{\"x\":\"foo\"}]"), Wrapper.class);
        assertEquals(Allowed.class, ((List<?>) w.value).get(0).getClass());
    }

    // Arrays only allowed if element type is known safe: not relying on
    // element type being validated separately
    @Test
    void arrayTypes() throws Exception
    {
        Wrapper w = MAPPER.readValue(wrapped("[Ljava.lang.String;", "[\"a\",\"b\"]"),
                Wrapper.class);
        assertArrayEquals(new String[] { "a", "b" }, (String[]) w.value);

        w = MAPPER.readValue(wrapped("[[I", "[[1,2]]"), Wrapper.class);
        assertArrayEquals(new int[][] { { 1, 2 } }, (int[][]) w.value);

        // Arrays of explicitly allowed types are not known safe...
        final String doc = wrapped("[L"+Allowed.class.getName()+";", "[{\"x\":\"foo\"}]");
        assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue(doc, Wrapper.class));

        // ... but may be allowed as such
        ObjectMapper mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .allowIfSubTypeIsKnownSafe()
                        .allowIfSubType(Allowed.class)
                        .allowIfSubTypeIsArray()
                        .build())
                .build();
        w = mapper.readValue(doc, Wrapper.class);
        assertEquals("foo", ((Allowed[]) w.value)[0].x);
    }

    @Test
    void deniesOtherTypes()
    {
        INSTANTIATIONS.clear();
        final String name = NotAllowed.class.getName();
        // directly, as type parameter of safe container, and as array element type
        for (String typeId : new String[] { name, "java.util.ArrayList<"+name+">",
                "[L"+name+";", "java.time.Clock",
                "java.util.concurrent.DelayQueue" }) {
            // NOTE: unlike 3.x, not testing class of enum constant with body as type
            // parameter: type parameters are validated by `DatabindContext` using its own
            // check (on 2.x), which considers it safe (it fails later, as not deserializable)
            // with content, to verify nothing gets instantiated
            assertThrows(InvalidTypeIdException.class,
                    () -> MAPPER.readValue(wrapped(typeId, "[{\"x\":\"foo\"}]"), Wrapper.class),
                    "Should deny type id: "+typeId);
        }
        assertEquals(Collections.emptyList(), INSTANTIATIONS);
    }
}
