package com.fasterxml.jackson.databind.jsontype;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import com.fasterxml.jackson.core.JsonGenerator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for [databind#6482]: nested polymorphic values that need buffering
 * (type id after other properties; deduction) must still be read correctly
 * when buffered content is re-buffered.
 */
public class NestedPolymorphicReBufferingTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Group.class, name = "group"),
        @JsonSubTypes.Type(value = Leaf.class, name = "leaf") })
    static abstract class Node { }

    static class Group extends Node {
        public String name;
        public List<Node> children;
    }

    static class Leaf extends Node {
        public int[] data;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY,
            property = "type", visible = true)
    @JsonSubTypes({ @JsonSubTypes.Type(value = VisibleGroup.class, name = "group"),
        @JsonSubTypes.Type(value = VisibleLeaf.class, name = "leaf") })
    static abstract class VisibleNode {
        public String type;
    }

    static class VisibleGroup extends VisibleNode {
        public String name;
        public List<VisibleNode> children;
    }

    static class VisibleLeaf extends VisibleNode {
        public int[] data;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({ @JsonSubTypes.Type(DeducedGroup.class), @JsonSubTypes.Type(DeducedLeaf.class) })
    static abstract class DeducedNode { }

    static class DeducedGroup extends DeducedNode {
        public List<DeducedNode> children;
        public int level;
    }

    static class DeducedLeaf extends DeducedNode {
        public int[] data;
    }

    // For external type ids: wrapper has value, with type id as sibling property
    static class ExtWrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "kind")
        @JsonSubTypes({ @JsonSubTypes.Type(value = ExtGroup.class, name = "group"),
            @JsonSubTypes.Type(value = ExtLeaf.class, name = "leaf") })
        public Object value;
    }

    static class ExtGroup {
        public String name;
        public List<ExtWrapper> children;
    }

    static class ExtLeaf {
        public int[] data;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    private final static int DEPTH = 100;
    private final static int LEAF_LENGTH = 1000;

    @Test
    public void typeIdLast() throws Exception
    {
        String json = _build(DEPTH, LEAF_LENGTH, "", ",'type':'group'", ",'type':'leaf'");
        Node n = MAPPER.readValue(json, Node.class);
        for (int i = 0; i < DEPTH; ++i) {
            assertEquals(Group.class, n.getClass());
            Group g = (Group) n;
            assertEquals("g"+i, g.name);
            assertEquals(2, g.children.size());
            assertEquals(Leaf.class, g.children.get(1).getClass());
            assertArrayEquals(new int[] { i }, ((Leaf) g.children.get(1)).data);
            n = g.children.get(0);
        }
        assertEquals(Leaf.class, n.getClass());
        _verifyLeaf(((Leaf) n).data);
    }

    @Test
    public void visibleTypeIdLast() throws Exception
    {
        String json = _build(DEPTH, LEAF_LENGTH, "", ",'type':'group'", ",'type':'leaf'");
        VisibleNode n = MAPPER.readValue(json, VisibleNode.class);
        for (int i = 0; i < DEPTH; ++i) {
            assertEquals(VisibleGroup.class, n.getClass());
            assertEquals("group", n.type);
            VisibleGroup g = (VisibleGroup) n;
            assertEquals(2, g.children.size());
            assertEquals("leaf", g.children.get(1).type);
            n = g.children.get(0);
        }
        assertEquals(VisibleLeaf.class, n.getClass());
        assertEquals("leaf", n.type);
        _verifyLeaf(((VisibleLeaf) n).data);
    }

    @Test
    public void externalTypeIdLast() throws Exception
    {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DEPTH; ++i) {
            sb.append("{'value':{'name':'g").append(i).append("','children':[");
        }
        sb.append("{'value':{'data':").append(_leafArray(LEAF_LENGTH)).append("},'kind':'leaf'}");
        for (int i = DEPTH; --i >= 0; ) {
            sb.append(",{'value':{'data':[").append(i).append("]},'kind':'leaf'}]},'kind':'group'}");
        }
        ExtWrapper w = MAPPER.readValue(a2q(sb.toString()), ExtWrapper.class);
        for (int i = 0; i < DEPTH; ++i) {
            assertEquals(ExtGroup.class, w.value.getClass());
            ExtGroup g = (ExtGroup) w.value;
            assertEquals("g"+i, g.name);
            assertEquals(2, g.children.size());
            assertArrayEquals(new int[] { i }, ((ExtLeaf) g.children.get(1).value).data);
            w = g.children.get(0);
        }
        assertEquals(ExtLeaf.class, w.value.getClass());
        _verifyLeaf(((ExtLeaf) w.value).data);
    }

    @Test
    public void deduction() throws Exception
    {
        // Note: no "name" property here (not known by DeducedGroup)
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DEPTH; ++i) {
            sb.append("{'children':[");
        }
        sb.append("{'data':").append(_leafArray(LEAF_LENGTH)).append("}");
        for (int i = DEPTH; --i >= 0; ) {
            sb.append(",{'data':[").append(i).append("]}],'level':").append(i).append('}');
        }
        DeducedNode n = MAPPER.readValue(a2q(sb.toString()), DeducedNode.class);
        for (int i = 0; i < DEPTH; ++i) {
            assertEquals(DeducedGroup.class, n.getClass());
            DeducedGroup g = (DeducedGroup) n;
            assertEquals(i, g.level);
            assertEquals(2, g.children.size());
            assertArrayEquals(new int[] { i }, ((DeducedLeaf) g.children.get(1)).data);
            n = g.children.get(0);
        }
        assertEquals(DeducedLeaf.class, n.getClass());
        _verifyLeaf(((DeducedLeaf) n).data);
    }

    static class Point {
        public int x, y;

        protected Point() { }
        public Point(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    // Serializes Points as embedded objects (as some format backends would).
    // NOTE: only used for property values, so that `writeObject()` serializes
    // embedded Points as regular POJOs when copying
    @SuppressWarnings("serial")
    static class EmbeddingPointSerializer extends StdSerializer<Point> {
        public EmbeddingPointSerializer() { super(Point.class); }

        @Override
        public void serialize(Point value, JsonGenerator gen, SerializerProvider provider)
                throws IOException {
            gen.writeEmbeddedObject(value);
        }
    }

    static class PointSource {
        @JsonSerialize(contentUsing = EmbeddingPointSerializer.class)
        public List<Point> points = Arrays.asList(new Point(1, 2));
        public String type = "points";
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = PointsValue.class, name = "points") })
    static abstract class PolyValue { }

    static class PointsValue extends PolyValue {
        public List<Map<String, Object>> points;
    }

    // Embedded POJOs within re-buffered content must still be converted
    // into tokens (as with copying)
    @Test
    public void embeddedObjectsConverted() throws Exception
    {
        PolyValue v = MAPPER.convertValue(new PointSource(), PolyValue.class);
        assertEquals(PointsValue.class, v.getClass());
        List<Map<String, Object>> points = ((PointsValue) v).points;
        assertEquals(1, points.size());
        assertEquals(1, points.get(0).get("x"));
        assertEquals(2, points.get(0).get("y"));
    }

    // Structure: Group with "name" and "children" (nested Group, and a small Leaf)
    private static String _build(int depth, int leafLength,
            String typeFirst, String groupTypeLast, String leafTypeLast)
    {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; ++i) {
            sb.append("{").append(typeFirst).append("'name':'g").append(i).append("','children':[");
        }
        sb.append("{'data':").append(_leafArray(leafLength)).append(leafTypeLast).append("}");
        for (int i = depth; --i >= 0; ) {
            sb.append(",{'data':[").append(i).append("]").append(leafTypeLast).append("}]")
                .append(groupTypeLast).append('}');
        }
        return a2q(sb.toString());
    }

    private static String _leafArray(int length) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < length; ++i) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(i);
        }
        return sb.append(']').toString();
    }

    private static void _verifyLeaf(int[] data) {
        assertEquals(LEAF_LENGTH, data.length);
        for (int i = 0; i < LEAF_LENGTH; ++i) {
            assertEquals(i, data[i]);
        }
    }
}
