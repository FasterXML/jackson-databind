package tools.jackson.databind.deser.jdk;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link ArrayBlockingQueueDeserializer}.
 */
public class ArrayBlockingQueueDeserTest extends DatabindTestUtil
{
    public static class StringQueueBean {
        public ArrayBlockingQueue<String> items;
    }

    public static class IntQueueBean {
        public ArrayBlockingQueue<Integer> numbers;
    }

    public static class PojoItem {
        public String name;
        public int value;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    private final static TypeReference<ArrayBlockingQueue<String>> STRING_QUEUE
        = new TypeReference<ArrayBlockingQueue<String>>() { };
    private final static TypeReference<ArrayBlockingQueue<Integer>> INT_QUEUE
        = new TypeReference<ArrayBlockingQueue<Integer>>() { };

    @Test
    void rootValueQueues() throws Exception
    {
        assertEquals(List.of(), new ArrayList<>(MAPPER.readValue("[]", STRING_QUEUE)));
        assertEquals(List.of("hello"), new ArrayList<>(MAPPER.readValue("[\"hello\"]", STRING_QUEUE)));
        assertEquals(List.of("a", "b", "c"),
                new ArrayList<>(MAPPER.readValue(a2q("['a','b','c']"), STRING_QUEUE)));
        assertEquals(List.of(1, 2, 3, 4, 5),
                new ArrayList<>(MAPPER.readValue("[1, 2, 3, 4, 5]", INT_QUEUE)));

        // Larger one
        StringBuilder sb = new StringBuilder("[");
        List<Integer> exp = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            if (i > 0) sb.append(',');
            sb.append(i);
            exp.add(i);
        }
        sb.append(']');
        assertEquals(exp, new ArrayList<>(MAPPER.readValue(sb.toString(), INT_QUEUE)));
    }

    @Test
    void queueWithPojo() throws Exception
    {
        ArrayBlockingQueue<PojoItem> result = MAPPER.readValue(
                a2q("[{'name':'first','value':1},{'name':'second','value':2}]"),
                new TypeReference<ArrayBlockingQueue<PojoItem>>() { });
        assertEquals(2, result.size());
        PojoItem item = result.poll();
        assertEquals("first", item.name);
        assertEquals(1, item.value);
    }

    @Test
    void queueAsProperty() throws Exception
    {
        StringQueueBean result = MAPPER.readValue(
                a2q("{'items':['x','y','z']}"), StringQueueBean.class);
        assertEquals(List.of("x", "y", "z"), new ArrayList<>(result.items));

        result = MAPPER.readValue(a2q("{'items':[]}"), StringQueueBean.class);
        assertNotNull(result.items);
        assertEquals(0, result.items.size());

        IntQueueBean intResult = MAPPER.readValue(
                a2q("{'numbers':[10,20,30]}"), IntQueueBean.class);
        assertEquals(List.of(10, 20, 30), new ArrayList<>(intResult.numbers));
    }

    @Test
    void roundTrip() throws Exception
    {
        ArrayBlockingQueue<String> orig = new ArrayBlockingQueue<>(5);
        orig.add("alpha");
        orig.add("beta");
        orig.add("gamma");

        String json = MAPPER.writeValueAsString(orig);
        assertEquals(List.of("alpha", "beta", "gamma"),
                new ArrayList<>(MAPPER.readValue(json, STRING_QUEUE)));
    }

    @Test
    void nullElementsInQueueFails() throws Exception
    {
        // ArrayBlockingQueue does NOT allow null elements; deserialization
        // should fail (ABQ constructor rejects nulls)
        assertThrows(NullPointerException.class,
                () -> MAPPER.readValue(a2q("[null, 'hello', null]"), STRING_QUEUE),
                "Should not pass with null elements in ArrayBlockingQueue");
    }
}
