package tools.jackson.databind.ser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonApplyView;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the {@link BeanPropertyWriter} accessors that expose the applied view,
 * the {@code null} serializer and the suppressable value, for use by modules
 * (like Afterburner and Blackbird) that replace writers.
 */
public class BeanPropertyWriterAccessorsTest extends DatabindTestUtil
{
    static class ViewA { }

    static class NullAsDashSerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator g, SerializationContext ctxt) {
            g.writeString("-");
        }
    }

    @JsonPropertyOrder({ "applied", "cleared", "nullAsDash", "nonEmpty", "plain" })
    static class Bean {
        @JsonApplyView(ViewA.class)
        public Object applied = "a";

        @JsonApplyView(JsonApplyView.NONE.class)
        public Object cleared = "c";

        @JsonSerialize(nullsUsing = NullAsDashSerializer.class)
        public String nullAsDash;

        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        public String nonEmpty = "x";

        public String plain = "p";
    }

    static class CapturingModifier extends ValueSerializerModifier {
        private static final long serialVersionUID = 1L;

        final Map<String, BeanPropertyWriter> writers = new LinkedHashMap<>();
        final Map<String, ValueSerializer<Object>> nullSersBeforeResolve = new LinkedHashMap<>();

        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config,
                BeanDescription.Supplier beanDescRef, List<BeanPropertyWriter> props) {
            if (beanDescRef.getBeanClass() == Bean.class) {
                for (BeanPropertyWriter w : props) {
                    writers.put(w.getName(), w);
                    nullSersBeforeResolve.put(w.getName(), w.getNullSerializer());
                }
            }
            return props;
        }
    }

    @Test
    public void accessorsExposeWriterState() throws Exception
    {
        CapturingModifier mod = new CapturingModifier();
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule("capture").setSerializerModifier(mod))
                .build();
        // Serialize once so the writers are fully resolved
        assertEquals(a2q("{'applied':'a','cleared':'c','nullAsDash':'-','nonEmpty':'x','plain':'p'}"),
                mapper.writeValueAsString(new Bean()));

        Map<String, BeanPropertyWriter> w = mod.writers;
        assertEquals(ViewA.class, w.get("applied").getApplyView());
        assertEquals(JsonApplyView.NONE.class, w.get("cleared").getApplyView());
        assertNull(w.get("plain").getApplyView());

        assertTrue(w.get("nullAsDash").getNullSerializer() instanceof NullAsDashSerializer);
        // NON_EMPTY suppresses nulls, so no null serializer gets assigned
        assertNull(w.get("nonEmpty").getNullSerializer());
        // Explicit null serializer is there from the start; default one only
        // once the bean serializer has been resolved
        assertTrue(mod.nullSersBeforeResolve.get("nullAsDash") instanceof NullAsDashSerializer);
        assertNull(mod.nullSersBeforeResolve.get("plain"));
        assertNotNull(w.get("plain").getNullSerializer());

        assertSame(BeanPropertyWriter.MARKER_FOR_EMPTY, w.get("nonEmpty").getSuppressableValue());
        assertNull(w.get("plain").getSuppressableValue());
    }
}
