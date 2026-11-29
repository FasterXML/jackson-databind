package com.fasterxml.jackson.databind.deser.merge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.annotation.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for merging properties of POJOs created using property-based creator,
 * nested so that inner values are read from buffered content
 * (see [databind#6482]).
 */
public class NestedCreatorMergeTest extends DatabindTestUtil
{
    static class Node {
        final String id;

        @JsonMerge
        public List<Node> children = new ArrayList<>();

        @JsonMerge
        public List<String> tags = new ArrayList<>(Collections.singletonList("default"));

        @JsonMerge
        public Settings settings = new Settings();

        @JsonCreator
        Node(@JsonProperty("id") String id) {
            this.id = id;
        }
    }

    static class Settings {
        public int a = 1;
        public int b = 2;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void creatorPropertyFirst() throws Exception
    {
        _verify(MAPPER.readValue(a2q(
                "{'id':'root','tags':['r'],'children':["
                + "{'id':'a','settings':{'b':5},'children':[{'id':'c','tags':['x','y'],'settings':{'a':7}}]},"
                + "{'id':'b','tags':[],'children':[]}"
                + "],'settings':{'a':3}}"), Node.class));
    }

    @Test
    public void creatorPropertyLast() throws Exception
    {
        _verify(MAPPER.readValue(a2q(
                "{'tags':['r'],'children':["
                + "{'settings':{'b':5},'children':[{'tags':['x','y'],'settings':{'a':7},'id':'c'}],'id':'a'},"
                + "{'tags':[],'children':[],'id':'b'}"
                + "],'settings':{'a':3},'id':'root'}"), Node.class));
    }

    private void _verify(Node root)
    {
        _assertNode(root, "root", 3, 2, 2, "default", "r");
        Node a = root.children.get(0);
        _assertNode(a, "a", 1, 5, 1, "default");
        _assertNode(a.children.get(0), "c", 7, 2, 0, "default", "x", "y");
        _assertNode(root.children.get(1), "b", 1, 2, 0, "default");
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void deepNesting(boolean idLast) throws Exception
    {
        final int depth = 200;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            sb.append('{');
            if (!idLast) {
                sb.append("'id':'n").append(i).append("',");
            }
            sb.append("'tags':['t").append(i).append("'],'settings':{'b':").append(i)
                .append("},'children':[");
        }
        sb.append("{'id':'leaf','tags':['t']}");
        for (int i = depth - 1; i >= 0; i--) {
            sb.append(']');
            if (idLast) {
                sb.append(",'id':'n").append(i).append("'");
            }
            sb.append('}');
        }
        Node n = MAPPER.readValue(a2q(sb.toString()), Node.class);
        for (int i = 0; i < depth; i++) {
            _assertNode(n, "n" + i, 1, i, 1, "default", "t" + i);
            n = n.children.get(0);
        }
        _assertNode(n, "leaf", 1, 2, 0, "default", "t");
    }

    private static void _assertNode(Node n, String id, int a, int b, int childCount,
            String... tags)
    {
        assertEquals(id, n.id);
        assertEquals(Arrays.asList(tags), n.tags);
        assertEquals(a, n.settings.a);
        assertEquals(b, n.settings.b);
        assertEquals(childCount, n.children.size());
    }
}
