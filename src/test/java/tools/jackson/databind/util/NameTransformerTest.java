package tools.jackson.databind.util;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public class NameTransformerTest extends DatabindTestUtil
{
    @Test
    public void testSimpleTransformer() throws Exception
    {
        NameTransformer xfer;

        xfer = NameTransformer.simpleTransformer("a", null);
        assertEquals("aFoo", xfer.transform("Foo"));
        assertEquals("Foo", xfer.reverse("aFoo"));

        xfer = NameTransformer.simpleTransformer(null, "++");
        assertEquals("foo++", xfer.transform("foo"));
        assertEquals("foo", xfer.reverse("foo++"));

        xfer = NameTransformer.simpleTransformer("(", ")");
        assertEquals("(foo)", xfer.transform("foo"));
        assertEquals("foo", xfer.reverse("(foo)"));
    }

    // [databind#6689]: "no-operation" transformers need to be recognizable as such
    @Test
    public void chainedTransformerWithNop() throws Exception
    {
        final NameTransformer nop = NameTransformer.NOP;
        final NameTransformer xfer = NameTransformer.simpleTransformer("a", null);

        assertSame(nop, NameTransformer.chainedTransformer(nop, nop));
        assertSame(xfer, NameTransformer.chainedTransformer(xfer, nop));
        assertSame(xfer, NameTransformer.chainedTransformer(nop, xfer));

        assertEquals("aabFoo", NameTransformer.chainedTransformer(xfer,
                NameTransformer.simpleTransformer("ab", null)).transform("Foo"));
    }
}
