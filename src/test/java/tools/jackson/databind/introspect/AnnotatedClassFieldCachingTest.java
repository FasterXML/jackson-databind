package tools.jackson.databind.introspect;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// Verify that Fields are only collected once per `AnnotatedClass`
public class AnnotatedClassFieldCachingTest extends DatabindTestUtil
{
    static class Bean {
        public int a;
        protected String b;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void fieldsCollectedOnlyOnce()
    {
        DeserializationConfig config = MAPPER.deserializationConfig();
        AnnotatedClass ac = AnnotatedClassResolver.resolve(config,
                MAPPER.constructType(Bean.class), config);
        assertEquals(2, ac.getFieldCount());

        List<AnnotatedField> first = _fields(ac);
        List<AnnotatedField> second = _fields(ac);
        assertEquals(2, first.size());
        assertEquals(2, second.size());
        // Same instances, not just equal ones
        for (int i = 0; i < first.size(); ++i) {
            assertSame(first.get(i), second.get(i));
        }
    }

    private List<AnnotatedField> _fields(AnnotatedClass ac) {
        List<AnnotatedField> fields = new ArrayList<>();
        ac.fields().forEach(fields::add);
        return fields;
    }
}
