package com.fasterxml.jackson.databind.objectid;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.UnresolvedForwardReference;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for tracking of Object Ids during deserialization: lookup across generator scopes,
 * reporting of conflicting and unresolved ids, and use of custom resolvers.
 */
public class ObjectIdTrackingTest extends DatabindTestUtil
{
    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id",
            scope = LongNode.class)
    static class LongNode
    {
        public Long id;
        public LongNode next;
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id",
            scope = OtherNode.class)
    static class OtherNode
    {
        public Long id;
    }

    static class TwoScopes
    {
        public List<LongNode> nodes;
        public List<OtherNode> others;
    }

    public static class CustomResolver extends SimpleObjectIdResolver
    {
        final static AtomicLong BIND_CALLS = new AtomicLong();

        @Override
        public void bindItem(ObjectIdGenerator.IdKey id, Object ob) {
            BIND_CALLS.incrementAndGet();
            super.bindItem(id, ob);
        }

        @Override
        public ObjectIdResolver newForDeserialization(Object context) {
            return new CustomResolver();
        }
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id",
            resolver = CustomResolver.class)
    static class CustomResolverNode
    {
        public Long id;
        public CustomResolverNode next;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void chainedForwardReferences() throws Exception
    {
        final int count = 100;
        StringJoiner json = new StringJoiner(",", "[", "]");
        for (int i = 1; i <= count; ++i) {
            json.add("{\"id\":" + i
                + ((i == count) ? "}" : ",\"next\":" + (i + 1) + "}"));
        }
        List<LongNode> result = MAPPER.readValue(json.toString(),
                new TypeReference<List<LongNode>>() { });
        assertEquals(count, result.size());
        for (int i = 1; i < count; ++i) {
            assertEquals(Long.valueOf(i), result.get(i - 1).id);
            assertSame(result.get(i), result.get(i - 1).next);
        }
        assertNull(result.get(count - 1).next);
    }

    @Test
    void unresolvedReportedInOrder() throws Exception
    {
        UnresolvedForwardReference e = assertThrows(UnresolvedForwardReference.class,
                () -> MAPPER.readValue("[3,1,2]", new TypeReference<List<LongNode>>() { }));
        assertEquals(3, e.getUnresolvedIds().size());
        assertEquals(3L, e.getUnresolvedIds().get(0).getId());
        assertEquals(1L, e.getUnresolvedIds().get(1).getId());
        assertEquals(2L, e.getUnresolvedIds().get(2).getId());
    }

    @Test
    void sameIdInDifferentScopes() throws Exception
    {
        TwoScopes result = MAPPER.readValue(
                "{\"nodes\":[{\"id\":1},1],\"others\":[{\"id\":1},1]}", TwoScopes.class);
        assertEquals(2, result.nodes.size());
        assertEquals(2, result.others.size());
        assertSame(result.nodes.get(0), result.nodes.get(1));
        assertSame(result.others.get(0), result.others.get(1));
    }

    @Test
    void conflictingIdsReported() throws Exception
    {
        JsonMappingException e = assertThrows(JsonMappingException.class,
                () -> MAPPER.readValue("[{\"id\":1},{\"id\":1}]",
                        new TypeReference<List<LongNode>>() { }));
        verifyException(e, "Object Id conflict: Id [ObjectId: key=1,");
        verifyException(e, "already bound to an Object");
    }

    // Sub-classes of the default resolver must be used, not replaced
    @Test
    void customResolverRetained() throws Exception
    {
        CustomResolver.BIND_CALLS.set(0L);
        List<CustomResolverNode> result = MAPPER.readValue("[{\"id\":1,\"next\":2},{\"id\":2}]",
                new TypeReference<List<CustomResolverNode>>() { });
        assertSame(result.get(1), result.get(0).next);
        assertEquals(2L, CustomResolver.BIND_CALLS.get());
    }
}
