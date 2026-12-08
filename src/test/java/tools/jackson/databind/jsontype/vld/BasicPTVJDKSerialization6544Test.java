package tools.jackson.databind.jsontype.vld;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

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

    // Validator rules, with value to accept and value to deny
    static Stream<Arguments> rules() {
        final Object allowed = new ObjectWrapper(new Allowed());
        final Object denied = new ObjectWrapper(new Denied());
        final Object safe = new ObjectWrapper(UUID.randomUUID());
        final Object baseAllowed = new BaseWrapper(new Allowed());
        final Object baseDenied = new ObjectWrapper(new Allowed());
        final String allowedName = Allowed.class.getName();
        final String baseName = Base.class.getName();
        return Stream.of(
                arguments(builder().allowIfSubType(Allowed.class), allowed, denied),
                arguments(builder().allowIfSubType(allowedName), allowed, denied),
                arguments(builder().allowIfSubType(Pattern.compile(Pattern.quote(allowedName))),
                        allowed, denied),
                arguments(builder().allowIfSubType((ctxt, cls) -> cls == Allowed.class),
                        allowed, denied),
                arguments(builder().allowIfSubTypeIsKnownSafe(), safe, denied),
                arguments(builder().allowSubTypesWithExplicitDeserializer(), safe, denied),
                arguments(builder().allowIfBaseType(Base.class), baseAllowed, baseDenied),
                arguments(builder().allowIfBaseType(baseName), baseAllowed, baseDenied),
                arguments(builder().allowIfBaseType(Pattern.compile(Pattern.quote(baseName))),
                        baseAllowed, baseDenied),
                arguments(builder()
                        .denyForExactBaseType(Object.class)
                        .allowIfSubTypeIsArray()
                        .allowIfSubType(Allowed.class)
                        .allowIfSubType(Denied[].class),
                        baseAllowed, baseDenied)
        );
    }

    @ParameterizedTest
    @MethodSource("rules")
    void jdkSerializeWithRule(BasicPolymorphicTypeValidator.Builder b,
            Object allowedValue, Object deniedValue) throws Exception
    {
        PolymorphicTypeValidator ptv = b.build();
        PolymorphicTypeValidator ptv2 = jdkDeserialize(jdkSerialize(ptv));
        assertNotSame(ptv, ptv2);
        ObjectMapper mapper = JsonMapper.builder()
                .polymorphicTypeValidator(ptv)
                .build();

        // Verify both validator deserialized on its own, and mapper deserialized
        for (ObjectMapper m : List.of(
                JsonMapper.builder().polymorphicTypeValidator(ptv2).build(),
                (ObjectMapper) jdkDeserialize(jdkSerialize(mapper)))) {
            String json = m.writeValueAsString(allowedValue);
            assertEquals(json, m.writeValueAsString(m.readValue(json, allowedValue.getClass())));

            String deniedJson = m.writeValueAsString(deniedValue);
            DatabindException e = assertThrows(DatabindException.class,
                    () -> m.readValue(deniedJson, deniedValue.getClass()));
            verifyException(e, "denied resolution");
        }
    }

    private static BasicPolymorphicTypeValidator.Builder builder() {
        return BasicPolymorphicTypeValidator.builder();
    }
}
