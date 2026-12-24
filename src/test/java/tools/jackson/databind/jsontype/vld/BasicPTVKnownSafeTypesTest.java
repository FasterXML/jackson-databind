package tools.jackson.databind.jsontype.vld;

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

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.testutil.DatabindTestUtil;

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
                Optional.class, AtomicReference.class, ConcurrentHashMap.class,
                List.of().getClass(),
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
                tf.constructReferenceType(Optional.class, tf.constructType(NotAllowed.class))));
    }

    @Test
    void allowsKnownSafeTypes()
    {
        Wrapper w = MAPPER.readValue("""
                {"value":["java.util.UUID","00000000-0000-0001-0000-000000000002"]}
                """, Wrapper.class);
        assertEquals(UUID.class, w.value.getClass());

        w = MAPPER.readValue("""
                {"value":["java.util.TreeMap<java.lang.String,java.lang.Integer>",{"a":1}]}
                """, Wrapper.class);
        assertEquals(TreeMap.class, w.value.getClass());
        assertEquals(Integer.valueOf(1), ((Map<?,?>) w.value).get("a"));

        w = MAPPER.readValue("""
                {"value":["%s","B"]}
                """.formatted(AnEnum.class.getName()), Wrapper.class);
        assertEquals(AnEnum.B, w.value);

        w = MAPPER.readValue("""
                {"value":["java.util.EnumSet<%s>",["B"]]}
                """.formatted(AnEnum.class.getName()), Wrapper.class);
        assertEquals(EnumSet.of(AnEnum.B), w.value);

        w = MAPPER.readValue("""
                {"value":["java.util.concurrent.atomic.AtomicLong",123]}
                """, Wrapper.class);
        assertEquals(123L, ((AtomicLong) w.value).get());

        w = MAPPER.readValue("""
                {"value":["java.lang.StringBuilder","abc"]}
                """, Wrapper.class);
        assertEquals("abc", ((StringBuilder) w.value).toString());

        w = MAPPER.readValue("""
                {"value":["java.lang.StringBuffer","abc"]}
                """, Wrapper.class);
        assertEquals("abc", ((StringBuffer) w.value).toString());

        // `Object` (untyped), `Object[]`, reference types
        w = MAPPER.readValue("""
                {"value":["java.lang.Object",{"a":1}]}
                """, Wrapper.class);
        assertEquals(Map.of("a", 1), w.value);

        w = MAPPER.readValue("""
                {"value":["[Ljava.lang.Object;",["a",1]]}
                """, Wrapper.class);
        assertArrayEquals(new Object[] { "a", 1 }, (Object[]) w.value);

        w = MAPPER.readValue("""
                {"value":["java.util.Optional<java.lang.String>","abc"]}
                """, Wrapper.class);
        assertEquals(Optional.of("abc"), w.value);
    }

    @Test
    void allowsExplicitlyAllowed()
    {
        Wrapper w = MAPPER.readValue("""
                {"value":["%s",{"x":"foo"}]}
                """.formatted(Allowed.class.getName()), Wrapper.class);
        assertEquals(Allowed.class, w.value.getClass());

        // also as type parameter of a safe container
        w = MAPPER.readValue("""
                {"value":["java.util.ArrayList<%s>",[{"x":"foo"}]]}
                """.formatted(Allowed.class.getName()), Wrapper.class);
        assertEquals(Allowed.class, ((List<?>) w.value).get(0).getClass());
    }

    // Arrays only allowed if element type is known safe: not relying on
    // element type being validated separately
    @Test
    void arrayTypes()
    {
        Wrapper w = MAPPER.readValue("""
                {"value":["[Ljava.lang.String;",["a","b"]]}
                """, Wrapper.class);
        assertArrayEquals(new String[] { "a", "b" }, (String[]) w.value);

        w = MAPPER.readValue("""
                {"value":["[[I",[[1,2]]]}
                """, Wrapper.class);
        assertArrayEquals(new int[][] { { 1, 2 } }, (int[][]) w.value);

        // Arrays of explicitly allowed types are not known safe...
        final String typeId = "[L"+Allowed.class.getName()+";";
        assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue("""
                        {"value":["%s",[{"x":"foo"}]]}
                        """.formatted(typeId), Wrapper.class));

        // ... but may be allowed as such
        ObjectMapper mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .allowIfSubTypeIsKnownSafe()
                        .allowIfSubType(Allowed.class)
                        .allowIfSubTypeIsArray()
                        .build())
                .build();
        w = mapper.readValue("""
                {"value":["%s",[{"x":"foo"}]]}
                """.formatted(typeId), Wrapper.class);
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
                "java.util.concurrent.DelayQueue",
                // class of enum constant with body is not an enum type
                "java.util.ArrayList<"+EnumWithBody.A.getClass().getName()+">" }) {
            // with content, to verify nothing gets instantiated
            assertThrows(InvalidTypeIdException.class,
                    () -> MAPPER.readValue("""
                            {"value":["%s",[{"x":"foo"}]]}
                            """.formatted(typeId), Wrapper.class),
                    "Should deny type id: "+typeId);
        }
        assertEquals(List.of(), INSTANTIATIONS);
    }
}
