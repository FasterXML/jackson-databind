package com.fasterxml.jackson.databind.jsontype;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.DeserializationProblemHandler;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for nested polymorphic values (with {@code As.PROPERTY} inclusion)
 * where type id is not the first property, so that the outer value
 * gets buffered and inner values are read from buffered content
 * (see [databind#6482]).
 *<p>
 * Complements {@link NestedPolymorphicReBufferingTest} (deep nesting, type id
 * always last) with nested values that follow the type id of a buffered value,
 * and nested values without type id (default implementation, or resolved
 * to "no value" by a problem handler).
 */
public class NestedTypeIdLastTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY,
            property = "type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Group.class, name = "group"),
        @JsonSubTypes.Type(value = Leaf.class, name = "leaf") })
    static abstract class Node { }

    static class Group extends Node {
        public String name;
        public List<Node> children;
    }

    static class Leaf extends Node {
        public int value;
    }

    // Visible type id, with default impl
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY,
            property = "kind", visible = true, defaultImpl = VGroup.class)
    @JsonSubTypes({ @JsonSubTypes.Type(value = VGroup.class, name = "group"),
        @JsonSubTypes.Type(value = VLeaf.class, name = "leaf") })
    static abstract class VNode {
        public String kind;
    }

    static class VGroup extends VNode {
        public List<VNode> children;
    }

    static class VLeaf extends VNode {
        public int value;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // Type id first, in the middle and last, for values at different levels. For "g2"
    // nested values follow type id, so they are read via parser sequence (of
    // properties buffered so far, and the rest of buffered content of the parent)
    @Test
    public void typeIdAtVaryingPositions() throws Exception
    {
        Group root = (Group) MAPPER.readValue(a2q(
                "{'name':'root','children':["
                + "{'name':'g1','children':[{'value':1,'type':'leaf'},{'type':'leaf','value':2}],"
                + "'type':'group'},"
                + "{'value':3,'type':'leaf'},"
                + "{'name':'g2','type':'group','children':["
                + "{'children':[{'value':4,'type':'leaf'}],'name':'g3','type':'group'}]}"
                + "],'type':'group'}"), Node.class);
        assertEquals("root", root.name);
        assertEquals(3, root.children.size());
        Group g1 = (Group) root.children.get(0);
        assertEquals("g1", g1.name);
        assertEquals(2, g1.children.size());
        assertEquals(1, ((Leaf) g1.children.get(0)).value);
        assertEquals(2, ((Leaf) g1.children.get(1)).value);
        assertEquals(3, ((Leaf) root.children.get(1)).value);
        Group g2 = (Group) root.children.get(2);
        assertEquals("g2", g2.name);
        assertEquals(1, g2.children.size());
        Group g3 = (Group) g2.children.get(0);
        assertEquals("g3", g3.name);
        assertEquals(1, g3.children.size());
        assertEquals(4, ((Leaf) g3.children.get(0)).value);
    }

    // Missing type id for nested value: default impl used
    @Test
    public void missingTypeIdUsesDefaultImpl() throws Exception
    {
        VGroup root = (VGroup) MAPPER.readValue(a2q(
                "{'children':[{'children':[{'value':1,'kind':'leaf'}]}],'kind':'group'}"),
                VNode.class);
        assertEquals("group", root.kind);
        VGroup inner = (VGroup) root.children.get(0);
        assertNull(inner.kind);
        VLeaf leaf = (VLeaf) inner.children.get(0);
        assertEquals("leaf", leaf.kind);
        assertEquals(1, leaf.value);
    }

    // Missing type id for nested value, resolved to "no value" by problem handler:
    // must skip contents of the Object (so handler is not called for its nested value)
    @Test
    public void missingTypeIdResolvedToNull() throws Exception
    {
        final AtomicInteger calls = new AtomicInteger();
        ObjectMapper mapper = jsonMapperBuilder()
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public JavaType handleMissingTypeId(DeserializationContext ctxt,
                            JavaType baseType, TypeIdResolver idResolver,
                            String failureMsg) {
                        calls.incrementAndGet();
                        return ctxt.constructType(Void.class);
                    }
                })
                .build();
        Group root = (Group) mapper.readValue(a2q(
                "{'children':[{'value':1,'children':[{'x':[1,2]}]},{'value':2,'type':'leaf'}],"
                + "'type':'group'}"), Node.class);
        assertEquals(1, calls.get());
        assertEquals(2, root.children.size());
        assertNull(root.children.get(0));
        assertEquals(2, ((Leaf) root.children.get(1)).value);
    }
}
