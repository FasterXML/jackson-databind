package tools.jackson.databind.jsontype.ext;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for nested values with external type ids, with type id
 * before or after the value: values are buffered, and nested values
 * read from buffered content (see [databind#6482]).
 *<p>
 * Complements {@code NestedPolymorphicReBufferingTest} (deep nesting with
 * type id after value) with type id before value, mixed ordering,
 * {@code null} values, property-based creators (including deep nesting)
 * and type id that is also a regular property.
 */
public class NestedExternalTypeIdTest extends DatabindTestUtil
{
    static class Holder {
        public String name;

        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type")
        @JsonSubTypes({ @JsonSubTypes.Type(value = Group.class, name = "group"),
            @JsonSubTypes.Type(value = Leaf.class, name = "leaf") })
        public Object value;
    }

    static class Group {
        public List<Holder> children;
        public String label;
    }

    static class Leaf {
        public int[] data;
    }

    static class CreatorHolder {
        final String type;
        final Object value;

        @JsonCreator
        CreatorHolder(@JsonProperty("type") String type,
                @JsonProperty("value")
                @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                    property = "type")
                @JsonSubTypes({ @JsonSubTypes.Type(value = CreatorGroup.class, name = "group"),
                    @JsonSubTypes.Type(value = Leaf.class, name = "leaf") })
                Object value) {
            this.type = type;
            this.value = value;
        }
    }

    static class CreatorGroup {
        public List<CreatorHolder> children;
        public String label;
    }

    // Type id is also a regular property (needs "visible = true" since 3.2, see [databind#1329])
    static class VisibleHolder {
        public String type;

        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type", visible = true)
        @JsonSubTypes({ @JsonSubTypes.Type(value = VisibleGroup.class, name = "group"),
            @JsonSubTypes.Type(value = Leaf.class, name = "leaf") })
        public Object value;
    }

    static class VisibleGroup {
        public List<VisibleHolder> children;
    }

    private static final int DEPTH = 100;

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void typeIdFirst() throws Exception
    {
        _verify(MAPPER.readValue(a2q(
                "{'name':'root','type':'group','value':{'children':["
                + "{'type':'leaf','value':{'data':[1,2]},'name':'a'},"
                + "{'type':'group','value':{'children':[{'type':'leaf','value':{'data':[3]}}],'label':'in'}},"
                + "{'type':'leaf','value':null}"
                + "],'label':'top'}}"), Holder.class));
    }

    // Type id before value for some values, after it for others (including null value)
    @Test
    public void typeIdMixed() throws Exception
    {
        _verify(MAPPER.readValue(a2q(
                "{'name':'root','value':{'children':["
                + "{'type':'leaf','value':{'data':[1,2]},'name':'a'},"
                + "{'value':{'children':[{'type':'leaf','value':{'data':[3]}}],'label':'in'},'type':'group'},"
                + "{'value':null,'type':'leaf'}"
                + "],'label':'top'},'type':'group'}"), Holder.class));
    }

    private void _verify(Holder root)
    {
        assertEquals("root", root.name);
        Group top = (Group) root.value;
        assertEquals("top", top.label);
        assertEquals(3, top.children.size());

        Holder a = top.children.get(0);
        assertEquals("a", a.name);
        assertArrayEquals(new int[] { 1, 2 }, ((Leaf) a.value).data);

        Group in = (Group) top.children.get(1).value;
        assertEquals("in", in.label);
        assertEquals(1, in.children.size());
        assertArrayEquals(new int[] { 3 }, ((Leaf) in.children.get(0).value).data);

        assertNull(top.children.get(2).value);
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    public void deepNesting(boolean typeIdFirst) throws Exception
    {
        Holder h = MAPPER.readValue(_deepJson(typeIdFirst), Holder.class);
        for (int i = DEPTH - 1; i >= 0; i--) {
            Group g = (Group) h.value;
            assertEquals("g" + i, g.label);
            assertEquals((i == 0) ? 2 : 1, g.children.size());
            h = g.children.get(0);
            if (i == 0) {
                assertNull(g.children.get(1).value);
            }
        }
        assertArrayEquals(new int[] { 42 }, ((Leaf) h.value).data);
    }

    // Same as above, but via property-based creator
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    public void deepNestingWithCreator(boolean typeIdFirst) throws Exception
    {
        CreatorHolder h = MAPPER.readValue(_deepJson(typeIdFirst), CreatorHolder.class);
        for (int i = DEPTH - 1; i >= 0; i--) {
            assertEquals("group", h.type);
            CreatorGroup g = (CreatorGroup) h.value;
            assertEquals("g" + i, g.label);
            assertEquals((i == 0) ? 2 : 1, g.children.size());
            h = g.children.get(0);
            if (i == 0) {
                assertEquals("leaf", g.children.get(1).type);
                assertNull(g.children.get(1).value);
            }
        }
        assertEquals("leaf", h.type);
        assertArrayEquals(new int[] { 42 }, ((Leaf) h.value).data);
    }

    // Nested groups (labels "g0" innermost to "g<DEPTH-1>" outermost); innermost
    // one has a Leaf and a null value
    private static String _deepJson(boolean typeIdFirst)
    {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DEPTH; i++) {
            sb.append(typeIdFirst ? "{'type':'group','value':{'children':[" : "{'value':{'children':[");
        }
        sb.append("{'type':'leaf','value':{'data':[42]}},{'value':null,'type':'leaf'}");
        for (int i = 0; i < DEPTH; i++) {
            sb.append("],'label':'g").append(i).append("'}")
                .append(typeIdFirst ? "}" : ",'type':'group'}");
        }
        return a2q(sb.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{'type':'group','value':{'children':["
                + "{'type':'leaf','value':{'data':[1]}},"
                + "{'type':'group','value':{'children':[],'label':'in'}},"
                + "{'type':'leaf','value':null}],'label':'top'}}",
            "{'value':{'children':["
                + "{'value':{'data':[1]},'type':'leaf'},"
                + "{'value':{'children':[],'label':'in'},'type':'group'},"
                + "{'value':null,'type':'leaf'}],'label':'top'},'type':'group'}"
    })
    public void creatorTypeIdFirstAndLast(String json) throws Exception
    {
        CreatorHolder root = MAPPER.readValue(a2q(json), CreatorHolder.class);
        assertEquals("group", root.type);
        CreatorGroup top = (CreatorGroup) root.value;
        assertEquals("top", top.label);
        assertEquals(3, top.children.size());
        assertEquals("leaf", top.children.get(0).type);
        assertArrayEquals(new int[] { 1 }, ((Leaf) top.children.get(0).value).data);
        assertEquals("group", top.children.get(1).type);
        assertEquals("in", ((CreatorGroup) top.children.get(1).value).label);
        assertEquals("leaf", top.children.get(2).type);
        assertNull(top.children.get(2).value);
    }

    @Test
    public void typeIdAlsoPropertyLast() throws Exception
    {
        VisibleHolder root = MAPPER.readValue(a2q(
                "{'value':{'children':[{'value':{'data':[5]},'type':'leaf'}]},'type':'group'}"),
                VisibleHolder.class);
        assertEquals("group", root.type);
        VisibleHolder child = ((VisibleGroup) root.value).children.get(0);
        assertEquals("leaf", child.type);
        assertArrayEquals(new int[] { 5 }, ((Leaf) child.value).data);
    }
}
