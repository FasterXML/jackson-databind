package tools.jackson.databind.jsontype.vld;

import java.io.Serializable;
import java.net.URL;
import java.time.LocalDate;
import java.util.*;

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
                Integer.TYPE, UUID.class, AnEnum.class, ArrayList.class, HashMap.class,
                Optional.class, LocalDate.class, NotAllowed[].class }) {
            assertTrue(PolymorphicTypeValidator.isKnownSafeType(tf.constructType(cls)),
                    "Should be known safe: "+cls.getName());
        }
        for (Class<?> cls : new Class<?>[] { NotAllowed.class, Allowed.class,
                Serializable.class, URL.class, Timer.class }) {
            assertFalse(PolymorphicTypeValidator.isKnownSafeType(tf.constructType(cls)),
                    "Should not be known safe: "+cls.getName());
        }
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
                "[L"+name+";" }) {
            assertThrows(InvalidTypeIdException.class,
                    () -> MAPPER.readValue("""
                            {"value":["%s",[]]}
                            """.formatted(typeId), Wrapper.class),
                    "Should deny type id: "+typeId);
        }
        assertEquals(List.of(), INSTANTIATIONS);
    }
}
