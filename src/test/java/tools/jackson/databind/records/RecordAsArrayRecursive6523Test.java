package tools.jackson.databind.records;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6523]: self-referential Record with `@JsonFormat(shape = ARRAY)`
public class RecordAsArrayRecursive6523Test extends DatabindTestUtil
{
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    record RecursiveArrayRecord(RecursiveArrayRecord child) { }

    // Indirect self-reference, via Collection
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    record Tree(String name, List<Tree> children) { }

    // Indirect self-reference, via another (Object-shaped) Record
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    record Outer(int id, Inner inner) { }

    record Inner(String name, Outer outer) { }

    // Not a Record: no Creator, uses setters
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    @JsonPropertyOrder({ "value", "next" })
    static class Node {
        public int value;
        public Node next;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void nonRecursiveArray() throws Exception
    {
        RecursiveArrayRecord result = MAPPER.readValue("[ null ]", RecursiveArrayRecord.class);
        assertEquals(new RecursiveArrayRecord(null), result);
    }

    @Test
    public void recursiveArray() throws Exception
    {
        RecursiveArrayRecord result = MAPPER.readValue("[ [ null ] ]", RecursiveArrayRecord.class);
        assertEquals(new RecursiveArrayRecord(new RecursiveArrayRecord(null)), result);
    }

    @Test
    public void roundTrip() throws Exception
    {
        RecursiveArrayRecord input = new RecursiveArrayRecord(
                new RecursiveArrayRecord(new RecursiveArrayRecord(null)));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("[[[null]]]", json);
        assertEquals(input, MAPPER.readValue(json, RecursiveArrayRecord.class));
    }

    @Test
    public void recursiveViaCollection() throws Exception
    {
        Tree input = new Tree("root", List.of(
                new Tree("a", List.of(new Tree("a1", List.of()))),
                new Tree("b", List.of())));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                ["root",[["a",[["a1",[]]]],["b",[]]]]\
                """, json);
        assertEquals(input, MAPPER.readValue(json, Tree.class));
    }

    @Test
    public void recursiveViaOtherRecord() throws Exception
    {
        Outer input = new Outer(1, new Inner("a",
                new Outer(2, new Inner("b", new Outer(3, null)))));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                [1,{"name":"a","outer":[2,{"name":"b","outer":[3,null]}]}]\
                """, json);
        assertEquals(input, MAPPER.readValue(json, Outer.class));
        // and with the other type as root (fresh mapper: different resolution order)
        ObjectMapper mapper = newJsonMapper();
        assertEquals(input.inner(),
                mapper.readValue(mapper.writeValueAsString(input.inner()), Inner.class));
    }

    @Test
    public void recursivePojo() throws Exception
    {
        Node result = MAPPER.readValue("[1,[2,[3,null]]]", Node.class);
        assertEquals(1, result.value);
        assertEquals(2, result.next.value);
        assertEquals(3, result.next.next.value);
        assertNull(result.next.next.next);
    }
}
