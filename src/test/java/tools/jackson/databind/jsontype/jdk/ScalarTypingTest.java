package tools.jackson.databind.jsontype.jdk;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class ScalarTypingTest extends DatabindTestUtil
{
    private static class DynamicWrapper {
        @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY)
        public Object value;

        @SuppressWarnings("unused")
        public DynamicWrapper() { }
        public DynamicWrapper(Object v) { value = v; }
    }

    static enum TestEnum { A, B; }

    private static class AbstractWrapper {
        @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY)
        public Serializable value;

        @SuppressWarnings("unused")
        public AbstractWrapper() { }
        public AbstractWrapper(Serializable v) { value = v; }
    }

    static class ScalarList {
        @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY)
        public List<Object> values = new ArrayList<Object>();

        public ScalarList() { }

        public ScalarList add(Object v) {
            values.add(v);
            return this;
        }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    final ObjectMapper MAPPER = jsonMapperBuilder()
            .polymorphicTypeValidator(new NoCheckSubTypeValidator())
            .build();

    /**
     * Ensure that per-property dynamic types work, both for "native" types
     * and others
     */
    private final static Serializable[] SCALARS = new Serializable[] {
            // "native" types
            Integer.valueOf(3), "abc", Boolean.TRUE,
            // other scalars
            Long.valueOf(7L), TestEnum.B
    };

    @Test
    public void testScalarsWithTyping() throws Exception
    {
        // first, check "native" types, then other scalars
        for (Serializable value : SCALARS) {
            String json = MAPPER.writeValueAsString(new DynamicWrapper(value));
            assertEquals(value, MAPPER.readValue(json, DynamicWrapper.class).value, json);
        }
    }

    @Test
    public void testScalarsViaAbstractType() throws Exception
    {
        for (Serializable value : SCALARS) {
            String json = MAPPER.writeValueAsString(new AbstractWrapper(value));
            assertEquals(value, MAPPER.readValue(json, AbstractWrapper.class).value, json);
        }
    }

    // Test inspired by [databind#1104]
    @Test
    public void testHeterogenousStringScalars() throws Exception
    {
        final UUID NULL_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");
        ScalarList input = new ScalarList()
                .add("Test")
                .add(java.lang.Object.class)
                .add(NULL_UUID)
                ;
        String json = MAPPER.writeValueAsString(input);

        ScalarList result = MAPPER.readValue(json, ScalarList.class);
        assertNotNull(result.values);
        assertEquals(3, result.values.size());
        assertEquals("Test", result.values.get(0));
        assertEquals(Object.class, result.values.get(1));
        assertEquals(NULL_UUID, result.values.get(2));
    }
}
