package tools.jackson.databind.format;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#1480]
public class BooleanFormatTest extends DatabindTestUtil
{
    @JsonPropertyOrder({ "b1", "b2", "b3" })
    static class BeanWithBoolean
    {
        @JsonFormat(shape=JsonFormat.Shape.NUMBER)
        public boolean b1;

        @JsonFormat(shape=JsonFormat.Shape.NUMBER)
        public Boolean b2;

        public boolean b3;

        public BeanWithBoolean() { }
        public BeanWithBoolean(boolean b1, Boolean b2, boolean b3) {
            this.b1 = b1;
            this.b2 = b2;
            this.b3 = b3;
        }
    }

    /**
     * Simple wrapper around boolean types, usually to test value
     * conversions or wrapping
     */
    protected static class BooleanWrapper {
        public Boolean b;

        public BooleanWrapper() { }
        public BooleanWrapper(Boolean value) { b = value; }
    }

    // [databind#3080]
    protected static class PrimitiveBooleanWrapper {
        public boolean b;

        public PrimitiveBooleanWrapper() { }
        public PrimitiveBooleanWrapper(boolean value) { b = value; }
    }

    static class AltBoolean extends BooleanWrapper
    {
        public AltBoolean() { }
        public AltBoolean(Boolean b) { super(b); }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    private final static ObjectMapper MAPPER = newJsonMapper();

    // also [databind#3080] for primitive `boolean`
    @Test
    public void testShapeViaDefaults() throws Exception
    {
        assertEquals(a2q("{'b':true}"),
                MAPPER.writeValueAsString(new BooleanWrapper(true)));
        assertEquals(a2q("{'b':true}"),
                MAPPER.writeValueAsString(new PrimitiveBooleanWrapper(true)));

        for (Class<?> type : new Class<?>[] { Boolean.class, Boolean.TYPE }) {
            Object value = (type == Boolean.class) ? new BooleanWrapper(true)
                    : new PrimitiveBooleanWrapper(true);
            assertEquals(a2q("{'b':1}"), _mapperWithShape(type, JsonFormat.Shape.NUMBER)
                    .writeValueAsString(value), type.getName());
            assertEquals(a2q("{'b':'true'}"), _mapperWithShape(type, JsonFormat.Shape.STRING)
                    .writeValueAsString(value), type.getName());
        }
    }

    private ObjectMapper _mapperWithShape(Class<?> type, JsonFormat.Shape shape) {
        return jsonMapperBuilder()
                .withConfigOverride(type, cfg -> cfg.setFormat(JsonFormat.Value.forShape(shape)))
                .build();
    }

    @Test
    public void testShapeOnProperty() throws Exception
    {
        assertEquals(a2q("{'b1':1,'b2':0,'b3':true}"),
                MAPPER.writeValueAsString(new BeanWithBoolean(true, false, true)));
    }
}
