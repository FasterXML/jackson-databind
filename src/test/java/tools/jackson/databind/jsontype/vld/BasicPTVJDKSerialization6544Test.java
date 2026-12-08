package tools.jackson.databind.jsontype.vld;

import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * [databind#6544]: {@link BasicPolymorphicTypeValidator} (and mappers using it)
 * must be JDK serializable with any of the rules {@code Builder} adds.
 */
public class BasicPTVJDKSerialization6544Test extends DatabindTestUtil
{
    public static abstract class Base { }

    public static class Allowed extends Base {
        public int x = 1;
    }

    public static class Denied extends Base {
        public int x = 2;
    }

    public static class BaseWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        public Base value;

        protected BaseWrapper() { }
        public BaseWrapper(Base v) { value = v; }
    }

    public static class ObjectWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        public Object value;

        protected ObjectWrapper() { }
        public ObjectWrapper(Object v) { value = v; }
    }

    // // Sub-type rules: `Allowed` accepted, `Denied` not

    @Test
    void subTypeByClass() throws Exception {
        _verifySubTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfSubType(Allowed.class));
    }

    @Test
    void subTypeByPrefix() throws Exception {
        _verifySubTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfSubType(Allowed.class.getName()));
    }

    @Test
    void subTypeByPattern() throws Exception {
        _verifySubTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfSubType(Pattern.compile(Pattern.quote(Allowed.class.getName()))));
    }

    @Test
    void subTypeByCustomLambda() throws Exception {
        _verifySubTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfSubType((ctxt, cls) -> cls == Allowed.class));
    }

    @Test
    void subTypeKnownSafe() throws Exception {
        ObjectMapper mapper = _roundTrip(BasicPolymorphicTypeValidator.builder()
                .allowIfSubTypeIsKnownSafe());
        _verifyAllowed(mapper, new ObjectWrapper(UUID.randomUUID()));
        _verifyDenied(mapper, new ObjectWrapper(new Denied()));
    }

    @Test
    void subTypeWithExplicitDeserializer() throws Exception {
        ObjectMapper mapper = _roundTrip(BasicPolymorphicTypeValidator.builder()
                .allowSubTypesWithExplicitDeserializer());
        _verifyAllowed(mapper, new ObjectWrapper(UUID.randomUUID()));
        _verifyDenied(mapper, new ObjectWrapper(new Denied()));
    }

    // // Base type rules: any subtype of `Base` accepted, but not via `Object`

    @Test
    void baseTypeByClass() throws Exception {
        _verifyBaseTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(Base.class));
    }

    @Test
    void baseTypeByPrefix() throws Exception {
        _verifyBaseTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(Base.class.getName()));
    }

    @Test
    void baseTypeByPattern() throws Exception {
        _verifyBaseTypeRule(BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(Pattern.compile(Pattern.quote(Base.class.getName()))));
    }

    // // Other settings

    @Test
    void deniedBaseTypeAndArrays() throws Exception {
        ObjectMapper mapper = _roundTrip(BasicPolymorphicTypeValidator.builder()
                .denyForExactBaseType(Object.class)
                .allowIfSubTypeIsArray()
                .allowIfSubType(Allowed.class)
                .allowIfSubType(Denied[].class));
        _verifyAllowed(mapper, new BaseWrapper(new Allowed()));
        _verifyDenied(mapper, new BaseWrapper(new Denied()));
        // Denied base type is reported as definition problem
        String json = mapper.writeValueAsString(new ObjectWrapper(new Allowed()));
        InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                () -> mapper.readValue(json, ObjectWrapper.class));
        verifyException(e, "denied resolution of all subtypes");
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private void _verifySubTypeRule(BasicPolymorphicTypeValidator.Builder b) throws Exception {
        ObjectMapper mapper = _roundTrip(b);
        _verifyAllowed(mapper, new ObjectWrapper(new Allowed()));
        _verifyDenied(mapper, new ObjectWrapper(new Denied()));
    }

    private void _verifyBaseTypeRule(BasicPolymorphicTypeValidator.Builder b) throws Exception {
        ObjectMapper mapper = _roundTrip(b);
        _verifyAllowed(mapper, new BaseWrapper(new Allowed()));
        _verifyAllowed(mapper, new BaseWrapper(new Denied()));
        _verifyDenied(mapper, new ObjectWrapper(new Allowed()));
    }

    // JDK serializes both validator on its own and mapper using it, returns
    // mapper deserialized
    private ObjectMapper _roundTrip(BasicPolymorphicTypeValidator.Builder b) throws Exception {
        PolymorphicTypeValidator ptv = b.build();
        PolymorphicTypeValidator ptv2 = jdkDeserialize(jdkSerialize(ptv));
        assertEquals(BasicPolymorphicTypeValidator.class, ptv2.getClass());

        ObjectMapper mapper = JsonMapper.builder()
                .polymorphicTypeValidator(ptv)
                .build();
        ObjectMapper mapper2 = jdkDeserialize(jdkSerialize(mapper));
        assertNotSame(ptv, mapper2.deserializationConfig().getPolymorphicTypeValidator());
        return mapper2;
    }

    private void _verifyAllowed(ObjectMapper mapper, Object value) throws Exception {
        String json = mapper.writeValueAsString(value);
        Object result = mapper.readValue(json, value.getClass());
        assertEquals(json, mapper.writeValueAsString(result));
    }

    private void _verifyDenied(ObjectMapper mapper, Object value) throws Exception {
        String json = mapper.writeValueAsString(value);
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> mapper.readValue(json, value.getClass()));
        verifyException(e, "as a subtype of");
    }
}
