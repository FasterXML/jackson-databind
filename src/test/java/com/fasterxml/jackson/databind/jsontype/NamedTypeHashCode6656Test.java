package com.fasterxml.jackson.databind.jsontype;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6656]: `hashCode()` must follow `setName()`, as `equals()` does
public class NamedTypeHashCode6656Test extends DatabindTestUtil
{
    @Test
    public void testHashCodeAfterSetName()
    {
        NamedType x = new NamedType(String.class, "old");
        x.setName("new");
        NamedType y = new NamedType(String.class, "new");
        assertEquals(y, x);
        assertEquals(y.hashCode(), x.hashCode());
        assertTrue(new HashSet<>(Collections.singletonList(y)).contains(x));

        // and back to no name
        x.setName("");
        NamedType z = new NamedType(String.class);
        assertEquals(z, x);
        assertEquals(z.hashCode(), x.hashCode());
    }
}
