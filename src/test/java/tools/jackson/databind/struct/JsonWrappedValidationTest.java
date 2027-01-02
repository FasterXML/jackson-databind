package tools.jackson.databind.struct;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link JsonWrapped} validation and error cases.
 */
public class JsonWrappedValidationTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    static class NameConflict {
        public String name;
        @JsonWrapped("name") public String x;
    }

    static class InnerMatchesOwnWrapper {
        @JsonWrapped("addr") public String addr;
    }

    static class CrossGroupConflict {
        @JsonWrapped("a") public String b;
        @JsonWrapped("b") public String a;
    }

    static class CreatorParam {
        public String name;

        @JsonCreator
        public CreatorParam(@JsonWrapped("w") @JsonProperty("x") String x) {
            this.name = x;
        }
    }

    static class PropertyBasedCreatorWithWrapped {
        public String id;
        @JsonWrapped("w") public String value;

        @JsonCreator
        public PropertyBasedCreatorWithWrapped(@JsonProperty("id") String id) {
            this.id = id;
        }
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.IntSequenceGenerator.class, property = "@id")
    static class ObjectIdWithWrapped {
        @JsonWrapped("w") public String value;
    }

    static class Inner {
        public String street;
    }

    static class MixedWrappedAndUnwrapped {
        @JsonUnwrapped public Inner inner;
        @JsonWrapped("w") public String value;
    }

    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    static class ArrayShapeBean {
        public String name;
        @JsonWrapped("addr") public String city;
    }

    @JsonDeserialize(builder = BuilderBean.Builder.class)
    static class BuilderBean {
        public final String city;
        BuilderBean(String city) { this.city = city; }

        static class Builder {
            private String city;
            @JsonWrapped("addr") public Builder withCity(String city) { this.city = city; return this; }
            public BuilderBean build() { return new BuilderBean(city); }
        }
    }

    static class DelegateCreatorBean {
        @JsonWrapped("w") public String value;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public DelegateCreatorBean(Map<String, Object> raw) {
            this.value = String.valueOf(raw);
        }
    }

    static class NoDefaultCtorBean {
        @JsonWrapped("w") public String value;
        public NoDefaultCtorBean(int unused) { }
    }

    static class ExternalTypeIdBean {
        public String type;
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY, property = "type")
        public Object payload;
        @JsonWrapped("w") public String value;
    }

    @Test
    void nameConflictsRejected() {
        assertThatThrownBy(() -> MAPPER.writeValueAsString(new NameConflict()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"name":"x"}""", NameConflict.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");

        assertThatThrownBy(() -> MAPPER.writeValueAsString(new InnerMatchesOwnWrapper()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"addr":{"addr":"x"}}""", InnerMatchesOwnWrapper.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");

        assertThatThrownBy(() -> MAPPER.writeValueAsString(new CrossGroupConflict()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"a":{"b":"1"},"b":{"a":"2"}}""", CrossGroupConflict.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("conflicts with");
    }

    @Test
    void mixedWrappedAndUnwrappedRejected() {
        assertThatThrownBy(() -> MAPPER.writeValueAsString(new MixedWrappedAndUnwrapped()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("@JsonUnwrapped");
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"street":"Main","w":{"value":"x"}}""", MixedWrappedAndUnwrapped.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("@JsonUnwrapped");
    }

    @Test
    void arrayShapeRejected() {
        assertThatThrownBy(() -> MAPPER.writeValueAsString(new ArrayShapeBean()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("@JsonFormat(shape=ARRAY)");
        assertThatThrownBy(() -> MAPPER.readValue("""
                ["Bob","Berlin"]""", ArrayShapeBean.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("@JsonFormat(shape=ARRAY)");
    }

    @Test
    void unsupportedCreatorsAndDeserializersRejected() {
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"w":{"x":"test"}}""", CreatorParam.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("creator parameter");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"id":"creator","w":{"value":"wrapped"}}""", PropertyBasedCreatorWithWrapped.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("property-based creator");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"@id":1,"w":{"value":"wrapped"}}""", ObjectIdWithWrapped.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("Object Id");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"addr":{"city":"Berlin"}}""", BuilderBean.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("Builder-based");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"a":"b"}""", DelegateCreatorBean.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("delegate creator");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"w":{"value":"x"}}""", NoDefaultCtorBean.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("default (no-arg) constructor");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"w":{"value":"x"}}""", ExternalTypeIdBean.class))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("EXTERNAL_PROPERTY");
    }

    @Test
    void nonObjectWrapperRejected() {
        assertThatThrownBy(() -> MAPPER.readValue("""
                {"symbol":"TP53","chr":123}""", JsonWrappedDeserializationTest.Gene.class))
            .isInstanceOf(MismatchedInputException.class)
            .hasMessageContaining("Expected JSON Object");

        assertThatThrownBy(() -> MAPPER.readValue("""
                {"symbol":"TP53","chr":[1,2]}""", JsonWrappedDeserializationTest.Gene.class))
            .isInstanceOf(MismatchedInputException.class)
            .hasMessageContaining("Expected JSON Object");
    }
}
