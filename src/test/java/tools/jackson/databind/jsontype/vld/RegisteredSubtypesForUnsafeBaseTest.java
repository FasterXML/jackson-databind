package tools.jackson.databind.jsontype.vld;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link MapperFeature#REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES}
 */
public class RegisteredSubtypesForUnsafeBaseTest extends DatabindTestUtil
{
    // Names of classes initialized: kept here since accessing a static member of
    // class itself would trigger initialization
    static final List<String> INITIALIZED = Collections.synchronizedList(new ArrayList<>());

    static class Registered {
        public int x = 1;
    }

    static class Unregistered {
        static { INITIALIZED.add("Unregistered"); }
        public int x = 1;
    }

    // Not registered, but content type of registered container type
    static class Element {
        public int x = 1;
    }

    static class RegisteredList extends ArrayList<Element> {
        private static final long serialVersionUID = 1L;
    }

    enum ABC { A, B }

    static class UntypedWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
        public Object value;

        protected UntypedWrapper() { }
        public UntypedWrapper(Object v) { value = v; }
    }

    static class MinimalClassWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.MINIMAL_CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
        public Object value;

        protected MinimalClassWrapper() { }
        public MinimalClassWrapper(Object v) { value = v; }
    }

    static class SerializableWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
        public java.io.Serializable value;
    }

    static class AnnotatedWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
        @JsonSubTypes({ @JsonSubTypes.Type(Registered.class) })
        public Object value;
    }

    // Safe base type: not affected
    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
    static abstract class Base { }

    static class Impl extends Base {
        public int y = 2;
    }

    static class DefaultTypingWrapper {
        public Object value;
    }

    private static final String ID_REGISTERED = Registered.class.getName();
    private static final String ID_UNREGISTERED = Unregistered.class.getName();

    private static JsonMapper.Builder builder() {
        return jsonMapperBuilder()
                .polymorphicTypeValidator(NoCheckSubTypeValidator.instance)
                .enable(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES);
    }

    private final ObjectMapper MAPPER = builder()
            .registerSubtypes(Registered.class, RegisteredList.class)
            .build();

    private static String wrapped(String typeId, String value) {
        return """
                {"value":["%s",%s]}""".formatted(typeId, value);
    }

    private Object readUntyped(String typeId, String value) {
        return MAPPER.readValue(wrapped(typeId, value), UntypedWrapper.class).value;
    }

    private void failUntyped(String typeId, String value, String expMsg) {
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> readUntyped(typeId, value));
        verifyException(e, expMsg);
    }

    /*
    /**********************************************************************
    /* Feature disabled (default)
    /**********************************************************************
     */

    @Test
    public void disabledByDefault() throws Exception
    {
        assertFalse(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES.enabledByDefault());
        ObjectMapper mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(NoCheckSubTypeValidator.instance)
                .build();
        assertFalse(mapper.isEnabled(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES));
        Object value = mapper.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"), UntypedWrapper.class).value;
        assertEquals(Registered.class, value.getClass());
    }

    /*
    /**********************************************************************
    /* Feature enabled, annotated properties
    /**********************************************************************
     */

    @Test
    public void unregisteredDenied() throws Exception
    {
        failUntyped(ID_UNREGISTERED, "{\"x\":3}", "denied resolution");
        assertFalse(INITIALIZED.contains("Unregistered"));
    }

    @Test
    public void unregisteredDeniedForMinimalClass() throws Exception
    {
        final String json = wrapped(ID_UNREGISTERED, "{\"x\":3}");
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue(json, MinimalClassWrapper.class));
        verifyException(e, "denied resolution");
        assertEquals(Registered.class, MAPPER.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"),
                MinimalClassWrapper.class).value.getClass());
    }

    @Test
    public void unregisteredDeniedForOtherUnsafeBaseType() throws Exception
    {
        final String json = wrapped(ABC.class.getName() + "$Missing", "1");
        // sanity check: unknown class is not reported as denied
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue(json, SerializableWrapper.class));
        verifyException(e, "no such class found");

        final String json2 = wrapped("java.util.concurrent.atomic.AtomicInteger", "1");
        e = assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue(json2, SerializableWrapper.class));
        verifyException(e, "denied resolution");
    }

    @Test
    public void registeredAllowed() throws Exception
    {
        Object value = readUntyped(ID_REGISTERED, "{\"x\":3}");
        assertEquals(Registered.class, value.getClass());
        assertEquals(3, ((Registered) value).x);
    }

    @Test
    public void registeredByAnnotationAllowed() throws Exception
    {
        // mapper without subtype registrations
        final ObjectMapper mapper = builder().build();
        Object value = mapper.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"), AnnotatedWrapper.class).value;
        assertEquals(Registered.class, value.getClass());

        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped(ID_UNREGISTERED, "{\"x\":3}"), AnnotatedWrapper.class));
        verifyException(e, "denied resolution");
        // and not registered for other properties
        e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"), UntypedWrapper.class));
        verifyException(e, "denied resolution");
    }

    @Test
    public void safeTypesAllowed() throws Exception
    {
        final UUID uuid = UUID.randomUUID();
        assertEquals(uuid, readUntyped("java.util.UUID", q(uuid.toString())));
        assertEquals("abc", readUntyped("java.lang.String", q("abc")));
        assertEquals(Long.valueOf(3), readUntyped("java.lang.Long", "3"));
        assertEquals(ABC.B, readUntyped(ABC.class.getName(), q("B")));
        assertEquals(Arrays.asList(1, 2), readUntyped("java.util.ArrayList", "[1,2]"));
        assertEquals(Collections.singletonMap("a", 1), readUntyped("java.util.LinkedHashMap", "{\"a\":1}"));
        assertEquals(new HashSet<>(Arrays.asList("a")),
                readUntyped("java.util.HashSet<java.lang.String>", "[\"a\"]"));
        assertArrayEquals(new String[] { "a" },
                (String[]) readUntyped("[Ljava.lang.String;", "[\"a\"]"));
    }

    @Test
    public void containedTypesChecked() throws Exception
    {
        // type parameter
        Object value = readUntyped("java.util.ArrayList<" + ID_REGISTERED + ">", "[{\"x\":3}]");
        assertEquals(Registered.class, ((List<?>) value).get(0).getClass());
        failUntyped("java.util.ArrayList<" + ID_UNREGISTERED + ">", "[{\"x\":3}]",
                "denied resolution of contained type");
        failUntyped("java.util.HashMap<java.lang.String,java.util.List<" + ID_UNREGISTERED + ">>",
                "{}", "denied resolution of contained type");

        // array element type
        value = readUntyped("[L" + ID_REGISTERED + ";", "[{\"x\":3}]");
        assertEquals(Registered[].class, value.getClass());
        failUntyped("[L" + ID_UNREGISTERED + ";", "[{\"x\":3}]",
                "denied resolution of contained type");
        assertFalse(INITIALIZED.contains("Unregistered"));
    }

    // Registration of container type does not by itself cover content type its class
    // declares: as without the feature, that takes explicit approval of the container
    // type by configured validator (or content type being acceptable itself)
    @Test
    public void declaredContentOfRegisteredContainer() throws Exception
    {
        failUntyped(RegisteredList.class.getName(), "[{\"x\":3}]",
                "denied resolution of contained type");

        // content type registered too
        ObjectMapper mapper = builder()
                .registerSubtypes(RegisteredList.class, Element.class)
                .build();
        Object value = mapper.readValue(wrapped(RegisteredList.class.getName(), "[{\"x\":3}]"),
                UntypedWrapper.class).value;
        assertEquals(RegisteredList.class, value.getClass());

        // container type registered, and explicitly allowed by validator
        mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType(RegisteredList.class)
                        .build())
                .enable(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES)
                .registerSubtypes(RegisteredList.class)
                .build();
        value = mapper.readValue(wrapped(RegisteredList.class.getName(), "[{\"x\":3}]"),
                UntypedWrapper.class).value;
        assertEquals(RegisteredList.class, value.getClass());
        assertEquals(3, ((RegisteredList) value).get(0).x);
    }

    @Test
    public void safeBaseTypeNotAffected() throws Exception
    {
        Base value = MAPPER.readValue(MAPPER.writeValueAsString(new Impl()), Base.class);
        assertEquals(Impl.class, value.getClass());
    }

    // Registration does not bypass configured validator
    @Test
    public void configuredValidatorStillApplies() throws Exception
    {
        final ObjectMapper mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType(Unregistered.class)
                        .build())
                .enable(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES)
                .registerSubtypes(Registered.class)
                .build();
        // registered, but not allowed by validator
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"), UntypedWrapper.class));
        verifyException(e, "denied resolution");
        // allowed by validator, but not registered
        e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped(ID_UNREGISTERED, "{\"x\":3}"), UntypedWrapper.class));
        verifyException(e, "denied resolution");
    }

    // Validator that approves base type (all subtypes): limit applies regardless
    @Test
    public void approvedBaseTypeStillLimited() throws Exception
    {
        final ObjectMapper mapper = jsonMapperBuilder()
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .allowIfBaseType(Object.class)
                        .build())
                .enable(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES)
                .registerSubtypes(Registered.class)
                .build();
        assertEquals(Registered.class,
                mapper.readValue(wrapped(ID_REGISTERED, "{\"x\":3}"), UntypedWrapper.class).value.getClass());
        assertEquals(Registered.class, ((List<?>) mapper.readValue(
                wrapped("java.util.ArrayList<" + ID_REGISTERED + ">", "[{\"x\":3}]"),
                UntypedWrapper.class).value).get(0).getClass());
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped(ID_UNREGISTERED, "{\"x\":3}"), UntypedWrapper.class));
        verifyException(e, "denied resolution");
        e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(wrapped("java.util.ArrayList<" + ID_UNREGISTERED + ">", "[]"),
                        UntypedWrapper.class));
        verifyException(e, "denied resolution of contained type");
    }

    /*
    /**********************************************************************
    /* Feature enabled, Default Typing
    /**********************************************************************
     */

    @Test
    public void defaultTyping() throws Exception
    {
        final ObjectMapper mapper = builder()
                .activateDefaultTyping(NoCheckSubTypeValidator.instance, DefaultTyping.NON_FINAL)
                .registerSubtypes(Registered.class)
                .build();
        final String typeId = DefaultTypingWrapper.class.getName();
        DefaultTypingWrapper w = mapper.readValue("""
                ["%s",{"value":["%s",{"x":3}]}]""".formatted(typeId, ID_REGISTERED),
                DefaultTypingWrapper.class);
        assertEquals(Registered.class, w.value.getClass());

        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue("""
                        ["%s",{"value":["%s",{"x":3}]}]""".formatted(typeId, ID_UNREGISTERED),
                        DefaultTypingWrapper.class));
        verifyException(e, "denied resolution");
    }
}
