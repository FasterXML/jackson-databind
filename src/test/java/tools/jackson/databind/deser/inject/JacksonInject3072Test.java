package tools.jackson.databind.deser.inject;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.OptBoolean;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MissingInjectableValueExcepion;
import tools.jackson.databind.exc.MissingInjectableValueException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JacksonInject3072Test extends DatabindTestUtil
{
    static class DtoWithOptional {
        @JacksonInject("id")
        String id;

        @JacksonInject(value = "optionalField", optional = OptBoolean.TRUE)
        String optionalField;
    }

    static class DtoWithRequired {
        @JacksonInject(value = "requiredValue", optional = OptBoolean.FALSE)
        public String requiredField;
    }

    private final ObjectReader READER = newJsonMapper().readerFor(DtoWithOptional.class);

    @Test
    void testOptionalFieldFoundOrNot() throws Exception {
        DtoWithOptional dto = READER
                .with(new InjectableValues.Std()
                        .addValue("id", "idValue")
                        .addValue("optionalField", "optionalFieldValue"))
                .readValue("{}");
        assertEquals("idValue", dto.id);
        assertEquals("optionalFieldValue", dto.optionalField);

        dto = READER
                .with(new InjectableValues.Std()
                        .addValue("id", "idValue"))
                .readValue("{}");
        assertEquals("idValue", dto.id);
        assertNull(dto.optionalField);
    }

    @Test
    void testMandatoryFieldNotFound() {
        // with and without (empty) InjectableValues
        for (ObjectReader reader : new ObjectReader[] {
                READER, READER.with(new InjectableValues.Std()) }) {
            MissingInjectableValueException exception = assertThrows(
                    MissingInjectableValueException.class, () -> reader.readValue("{}"));

            assertThat(exception.getMessage())
                .startsWith("No injectable value with id 'id' found (for property 'id')");
        }
    }

    // Test for case of `optional = OptBoolean.FALSE`
    @Test
    void testRequiredAnnotatedField() throws Exception {
        // Should also fail even if DeserFeature disabled, if annotated
        ObjectReader reader = READER.forType(DtoWithRequired.class)
            .without(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE);

        MissingInjectableValueException exception = assertThrows(
                MissingInjectableValueException.class, () -> reader.readValue("{}"));

        assertThat(exception.getMessage())
            .startsWith("No injectable value with id 'requiredValue' found (for property 'requiredField')");

        // Also check the other code path, with non-null Injectables
        ObjectReader reader2 = reader.with(new InjectableValues.Std()
                .addValue("id", "idValue"));

        exception = assertThrows(
                MissingInjectableValueException.class, () -> reader2.readValue("{}"));

        assertThat(exception.getMessage())
             .startsWith("No injectable value with id 'requiredValue' found (for property 'requiredField')");

        // And finally, work if value injected
        ObjectReader reader3 = reader.with(new InjectableValues.Std()
                .addValue("requiredValue", "FOO"));
        DtoWithRequired req = reader3.readValue("{}");
        assertEquals("FOO", req.requiredField);
    }

    @Test
    void testMandatoryFieldNotFoundWithoutDeserializationFeature() throws Exception {
        DtoWithOptional dto = READER
                .with(new InjectableValues.Std()
                        .addValue("id", "idValue"))
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
                .readValue("{}");
        assertEquals("idValue", dto.id);
        assertNull(dto.optionalField);

        // with empty InjectableValues, as well as without any
        for (ObjectReader reader : new ObjectReader[] {
                READER.with(new InjectableValues.Std()), READER }) {
            dto = reader
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
                    .readValue("{}");
            assertNull(dto.id);
            assertNull(dto.optionalField);
        }
    }

    @SuppressWarnings("deprecation")
    @Test
    void testBackwardCompatWithDeprecatedClassName() throws Exception {
        MissingInjectableValueException ex = assertThrows(
                MissingInjectableValueException.class,
                () -> READER.readValue("{}"));
        assertThat(ex).isInstanceOf(MissingInjectableValueExcepion.class);
    }
}
