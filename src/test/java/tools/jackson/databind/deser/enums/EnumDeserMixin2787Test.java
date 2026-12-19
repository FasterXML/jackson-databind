package tools.jackson.databind.deser.enums;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class EnumDeserMixin2787Test
{
    static enum Enum2787 {
        ITEM_A,

        @JsonAlias({"B_ORIGIN_ALIAS_1", "B_ORIGIN_ALIAS_2"})
        @JsonProperty("B_ORIGIN_PROP")
        ITEM_B,

        @JsonAlias({"C_ORIGIN_ALIAS"})
        @JsonProperty("C_ORIGIN_PROP")
        ITEM_C,

        ITEM_ORIGIN
    }

    static enum EnumMixin2787 {
        ITEM_A,

        @JsonProperty("B_MIXIN_PROP")
        ITEM_B,

        @JsonAlias({"C_MIXIN_ALIAS_1", "C_MIXIN_ALIAS_2"})
        @JsonProperty("C_MIXIN_PROP")
        ITEM_C,

        ITEM_MIXIN;

        @Override
        public String toString() {
            return "SHOULD NOT USE WITH TO STRING";
        }
    }

    static class EnumWrapper {
        public Enum2787 value;
    }

    static class Bean2787 {
        public String x;
    }

    static class BeanMixin2787 {
        @JsonProperty("x_mixin")
        public String x;
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    private final ObjectMapper MAPPER_ENUM_MIXIN
        = mapperWithMixIn(Enum2787.class, EnumMixin2787.class);

    @Test
    public void testEnumMixinRoundTrip() throws Exception {
        // deser -> ser
        Enum2787 result = MAPPER_ENUM_MIXIN.readValue(q("B_MIXIN_PROP"), Enum2787.class);
        assertEquals(Enum2787.ITEM_B, result);
        String value = MAPPER_ENUM_MIXIN.writeValueAsString(result);
        assertEquals(q("B_MIXIN_PROP"), value);

        // ser -> deser
        String json = MAPPER_ENUM_MIXIN.writeValueAsString(Enum2787.ITEM_B);
        assertEquals(q("B_MIXIN_PROP"), json);
        assertEquals(Enum2787.ITEM_B, MAPPER_ENUM_MIXIN.readValue(json, Enum2787.class));
    }

    @Test
    public void testBeanMixin() throws Exception {
        ObjectMapper mapper = mapperWithMixIn(Bean2787.class, BeanMixin2787.class);
        Bean2787 result = mapper.readValue(a2q("{'x_mixin': 'value'}"), Bean2787.class);
        assertEquals("value", result.x);
    }

    @Test
    public void testEnumDeserSuccessCaseInsensitive() throws Exception {
        ObjectMapper mapper = builderWithMixIn(Enum2787.class, EnumMixin2787.class)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .build();

        Enum2787 result = mapper.readValue(q("B_mIxIn_pRoP"), Enum2787.class);
        assertEquals(Enum2787.ITEM_B, result);
    }

    @Test
    public void testEnumDeserSuccessMissingFromMixIn() throws Exception {
        assertEquals(Enum2787.ITEM_ORIGIN,
                MAPPER_ENUM_MIXIN.readValue(q("ITEM_ORIGIN"), Enum2787.class));
    }

    @Test
    public void testEnumDeserMixinFail() throws Exception {
        // fail for Bean property name; for Bean's JsonProperty because overridden;
        // for mix-in value for target class; and for unknown value
        for (String value : new String[] { "tax10", "B_ORIGIN_PROP", "tax30", "should-not-exist" }) {
            InvalidFormatException e = assertThrows(InvalidFormatException.class,
                    () -> MAPPER_ENUM_MIXIN.readValue(q(value), Enum2787.class));
            verifyException(e, " String \""+value+"\": not one of the values accepted for Enum class:");
        }
    }

    @Test
    public void testMixInItselfNonJsonProperty() throws Exception {
        EnumMixin2787 result = MAPPER_ENUM_MIXIN.readValue(q("ITEM_MIXIN"), EnumMixin2787.class);

        assertEquals(EnumMixin2787.ITEM_MIXIN, result);
    }

    @Test
    public void testMixinForWrapper() throws Exception {
        EnumWrapper result = MAPPER_ENUM_MIXIN.readValue(a2q("{'value': 'C_MIXIN_ALIAS_1'}"), EnumWrapper.class);

        assertEquals(Enum2787.ITEM_C, result.value);
    }

    private static ObjectMapper mapperWithMixIn(Class<?> target, Class<?> mixin) {
        return builderWithMixIn(target, mixin).build();
    }

    private static JsonMapper.Builder builderWithMixIn(Class<?> target, Class<?> mixin) {
        return jsonMapperBuilder().disable(EnumFeature.READ_ENUMS_USING_TO_STRING)
                .addMixIn(target, mixin);
    }
}
