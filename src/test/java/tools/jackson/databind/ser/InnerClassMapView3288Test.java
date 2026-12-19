package tools.jackson.databind.ser;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#3288]: (partial) polymorphic type id of nested content lost when runtime
// type of a `Map` value is non-static inner class that gets type parameters from
// its enclosing class (like `asMap()` view of Guava `Multimap`)
public class InnerClassMapView3288Test extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = ConcreteValue.class, name = "concrete"))
    interface AbstractValue { }

    static class ConcreteValue implements AbstractValue {
        public int x = 1;
    }

    static class MultiMap<K, V> {
        // No type parameters of its own: `K` and `V` are from enclosing class
        @SuppressWarnings("serial")
        class AsMap extends LinkedHashMap<K, Collection<V>> { }

        Map<K, Collection<V>> asMap(K key, V value) {
            AsMap map = new AsMap();
            map.put(key, List.of(value));
            return map;
        }
    }

    static class Container {
        public Map<String, Collection<AbstractValue>> values;

        Container(Map<String, Collection<AbstractValue>> values) {
            this.values = values;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void nestedContentTypeIdForInnerClassMap() throws Exception
    {
        Container input = new Container(new MultiMap<String, AbstractValue>()
                .asMap("a", new ConcreteValue()));
        assertEquals("""
                {"values":{"a":[{"@type":"concrete","x":1}]}}""",
                MAPPER.writeValueAsString(input));
    }
}
