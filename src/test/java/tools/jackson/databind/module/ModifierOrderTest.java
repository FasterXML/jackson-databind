package tools.jackson.databind.module;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.deser.ValueDeserializerModifier;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ser.ValueSerializerModifier;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Tests for `SetupContext.append[Des|S]erializerModifier()`
public class ModifierOrderTest extends DatabindTestUtil
{
    static class Bean {
        public int x = 1;
    }

    static class RecordingModule extends SimpleModule
    {
        private static final long serialVersionUID = 1L;

        private final String _id;
        private final boolean _append;
        private final List<String> _calls;

        RecordingModule(String id, boolean append, List<String> calls) {
            super(id);
            _id = id;
            _append = append;
            _calls = calls;
        }

        @Override
        public void setupModule(SetupContext context) {
            ValueSerializerModifier ser = new ValueSerializerModifier() {
                private static final long serialVersionUID = 1L;

                @Override
                public ValueSerializer<?> modifySerializer(SerializationConfig config,
                        BeanDescription.Supplier beanDescRef, ValueSerializer<?> serializer) {
                    if (beanDescRef.getBeanClass() == Bean.class) {
                        _calls.add(_id);
                    }
                    return serializer;
                }
            };
            ValueDeserializerModifier deser = new ValueDeserializerModifier() {
                private static final long serialVersionUID = 1L;

                @Override
                public ValueDeserializer<?> modifyDeserializer(DeserializationConfig config,
                        BeanDescription.Supplier beanDescRef, ValueDeserializer<?> deserializer) {
                    if (beanDescRef.getBeanClass() == Bean.class) {
                        _calls.add(_id);
                    }
                    return deserializer;
                }
            };
            if (_append) {
                context.appendSerializerModifier(ser);
                context.appendDeserializerModifier(deser);
            } else {
                context.addSerializerModifier(ser);
                context.addDeserializerModifier(deser);
            }
        }
    }

    // Added modifiers are called in reverse registration order, then
    // appended ones in registration order
    @Test
    public void appendedModifiersCalledLast() throws Exception
    {
        final List<String> calls = new ArrayList<>();
        final JsonMapper mapper = jsonMapperBuilder()
                .addModule(new RecordingModule("add1", false, calls))
                .addModule(new RecordingModule("append1", true, calls))
                .addModule(new RecordingModule("add2", false, calls))
                .addModule(new RecordingModule("append2", true, calls))
                .build();
        final List<String> exp = List.of("add2", "add1", "append1", "append2");

        for (ObjectMapper m : List.of(mapper, mapper.rebuild().build())) {
            calls.clear();
            String json = m.writeValueAsString(new Bean());
            assertEquals(exp, calls);

            calls.clear();
            m.readValue(json, Bean.class);
            assertEquals(exp, calls);
        }
    }
}
