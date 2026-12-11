package tools.jackson.databind.jsontype.vld;

import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify working of customizable {@PolymorphicTypeValidator},
 * see [databind#2195], regarding verification of subtype instances.
 *
 * @since 2.10
 */
public class ValidatePolymSubTypeTest extends DatabindTestUtil
{
    // // // Value types

    static abstract class BaseValue {
        public int x = 3;

        @Override
        public boolean equals(Object other) {
            return (other != null)
                    && (getClass() == other.getClass())
                    && ((BaseValue) other).x == this.x
                    ;
        }
    }

    static class BadValue extends BaseValue { }
    static class GoodValue extends BaseValue { }
    static class MehValue extends BaseValue { }

    // // // Wrapper types

    static class AnnotatedWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        public BaseValue value;

        protected AnnotatedWrapper() { }
        public AnnotatedWrapper(BaseValue v) { value = v; }
    }

    static class AnnotatedMinimalWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.MINIMAL_CLASS)
        public BaseValue value;

        protected AnnotatedMinimalWrapper() { }
        public AnnotatedMinimalWrapper(BaseValue v) { value = v; }
    }

    static class DefTypeWrapper {
        public BaseValue value;

        protected DefTypeWrapper() { }
        public DefTypeWrapper(BaseValue v) { value = v; }
    }

    // // // Validator implementations

    static class SimpleNameBasedValidator extends PolymorphicTypeValidator {
        private static final long serialVersionUID = 1L;

        // No categoric determination, depends on subtype
        @Override
        public Validity validateBaseType(DatabindContext ctxt, JavaType baseType) {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubClassName(DatabindContext ctxt, JavaType baseType, String subClassName) {
            if (subClassName.equals(BadValue.class.getName())) {
                return Validity.DENIED;
            }
            if (subClassName.equals(GoodValue.class.getName())) {
                return Validity.ALLOWED;
            }
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubType(DatabindContext ctxt, JavaType baseType, JavaType subType) {
            return Validity.DENIED;
        }
    }

    static class SimpleClassBasedValidator extends PolymorphicTypeValidator {
        private static final long serialVersionUID = 1L;

        @Override
        public Validity validateBaseType(DatabindContext ctxt, JavaType baseType) {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubClassName(DatabindContext ctxt, JavaType baseType, String subClassName) {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubType(DatabindContext ctxt, JavaType baseType, JavaType subType) {
            if (subType.hasRawClass(BadValue.class)) {
                return Validity.DENIED;
            }
            if (subType.hasRawClass(GoodValue.class)) {
                return Validity.ALLOWED;
            }
            // defaults to denied, then:
            return Validity.INDETERMINATE;        }
    }

    // // // Mappers with Default Typing

    private final ObjectMapper MAPPER_DEF_TYPING_NAME_CHECK = jsonMapperBuilder()
            .activateDefaultTyping(new SimpleNameBasedValidator())
            .build();

    private final ObjectMapper MAPPER_DEF_TYPING_CLASS_CHECK = jsonMapperBuilder()
            .activateDefaultTyping(new SimpleClassBasedValidator())
            .build();

    // // // Mappers without Default Typing (explicit annotation needed)

    private final ObjectMapper MAPPER_EXPLICIT_NAME_CHECK = jsonMapperBuilder()
            .polymorphicTypeValidator(new SimpleNameBasedValidator())
            .build();

    private final ObjectMapper MAPPER_EXPLICIT_CLASS_CHECK = jsonMapperBuilder()
            .polymorphicTypeValidator(new SimpleClassBasedValidator())
            .build();

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    // Default typing, with Name and Class check
    @Test
    public void testWithDefaultTyping() throws Exception
    {
        _verifyValidation("DefTyping/Name", MAPPER_DEF_TYPING_NAME_CHECK,
                DefTypeWrapper::new, DefTypeWrapper.class, w -> w.value);
        _verifyValidation("DefTyping/Class", MAPPER_DEF_TYPING_CLASS_CHECK,
                DefTypeWrapper::new, DefTypeWrapper.class, w -> w.value);
    }

    // Annotated typing, full class; with Name and Class check
    @Test
    public void testWithAnnotation() throws Exception
    {
        _verifyValidation("Annotated/Name", MAPPER_EXPLICIT_NAME_CHECK,
                AnnotatedWrapper::new, AnnotatedWrapper.class, w -> w.value);
        _verifyValidation("Annotated/Class", MAPPER_EXPLICIT_CLASS_CHECK,
                AnnotatedWrapper::new, AnnotatedWrapper.class, w -> w.value);
    }

    // Annotated typing, minimal class name; with Name and Class check
    @Test
    public void testWithAnnotationMinClass() throws Exception
    {
        _verifyValidation("AnnotatedMin/Name", MAPPER_EXPLICIT_NAME_CHECK,
                AnnotatedMinimalWrapper::new, AnnotatedMinimalWrapper.class, w -> w.value);
        _verifyValidation("AnnotatedMin/Class", MAPPER_EXPLICIT_CLASS_CHECK,
                AnnotatedMinimalWrapper::new, AnnotatedMinimalWrapper.class, w -> w.value);
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    // Verifies that "good" value round-trips, and both explicitly denied ("bad")
    // and not explicitly allowed ("meh") values are rejected
    private <W> void _verifyValidation(String desc, ObjectMapper mapper,
            Function<BaseValue, W> wrapperFactory, Class<W> wrapperType,
            Function<W, BaseValue> valueAccessor) throws Exception
    {
        // ok case: round-trip
        final BaseValue inputValue = new GoodValue();
        String json = mapper.writeValueAsString(wrapperFactory.apply(inputValue));
        assertEquals(inputValue, valueAccessor.apply(mapper.readValue(json, wrapperType)), desc);

        // failing cases: explicitly denied, denied by default
        for (BaseValue badValue : new BaseValue[] { new BadValue(), new MehValue() }) {
            final String badJson = mapper.writeValueAsString(wrapperFactory.apply(badValue));
            InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                    () -> mapper.readValue(badJson, wrapperType),
                    desc+", "+badValue.getClass().getSimpleName());
            verifyException(e, "Could not resolve type id");
            verifyException(e, "`PolymorphicTypeValidator`");
            verifyException(e, "denied resolution");
        }
    }
}
