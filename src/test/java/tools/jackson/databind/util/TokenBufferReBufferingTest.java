package tools.jackson.databind.util;

import java.io.StringWriter;

import org.junit.jupiter.api.Test;

import tools.jackson.core.*;
import tools.jackson.core.util.JsonParserSequence;
import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for [databind#6482]: re-buffering content read from a {@link TokenBuffer}
 * into another {@link TokenBuffer} should not copy structured values.
 */
@SuppressWarnings("resource")
public class TokenBufferReBufferingTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    // For buffers that serialize embedded POJOs
    private final ObjectWriteContext WRITE_CTXT = MAPPER._serializationContext();

    @Test
    public void copyValueFromBufferIsNotCopied() throws Exception
    {
        TokenBuffer src = _bufferOf(_largeArray(1000));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());

        TokenBuffer copy = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        copy.copyCurrentStructure(p);
        // Parser must point to the end of value, as with actual copying
        assertToken(JsonToken.END_ARRAY, p.currentToken());
        // with same context state as when skipping
        JsonParser p2 = src.asParser();
        p2.nextToken();
        p2.skipChildren();
        assertEquals(p2.streamReadContext().getEntryCount(), p.streamReadContext().getEntryCount());
        assertEquals(p2.streamReadContext().typeDesc(), p.streamReadContext().typeDesc());
        assertNull(p.nextToken());

        // Only one entry (reference) in the copy
        assertSame(copy._first, copy._last);
        assertEquals(1, copy._appendAt);

        assertEquals(_largeArray(1000), _toJson(copy));
        assertEquals(_largeArray(1000), _readAsJson(copy.asParser()));
        assertEquals(JsonToken.START_ARRAY, copy.firstToken());
    }

    // Chain of re-buffering, as with nested polymorphic values
    @Test
    public void nestedReBuffering() throws Exception
    {
        final int DEPTH = 50;
        final String leaf = _largeArray(500);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DEPTH; ++i) {
            sb.append("{\"c\":[");
        }
        sb.append(leaf);
        for (int i = 0; i < DEPTH; ++i) {
            sb.append("],\"t\":").append(i).append('}');
        }
        final String json = sb.toString();

        TokenBuffer buffer = _bufferOf(json);
        JsonParser p = buffer.asParser();
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        for (int level = 0; level < DEPTH; ++level) {
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertEquals("c", p.currentName());
            // Buffer the property (name + value) like type deserializers do
            TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
            tb.copyCurrentStructure(p);
            assertToken(JsonToken.END_ARRAY, p.currentToken());
            assertEquals("t", p.nextName());
            assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
            assertEquals(DEPTH - 1 - level, p.getIntValue());
            assertToken(JsonToken.END_OBJECT, p.nextToken());

            // Name + reference: no copying of tokens
            assertSame(tb._first, tb._last);
            assertEquals(2, tb._appendAt);

            // and then continue with buffered content
            p = tb.asParser();
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            if (level < DEPTH - 1) {
                assertToken(JsonToken.START_OBJECT, p.nextToken());
            }
        }
        // and at the end, the leaf array
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        TokenBuffer last = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        last.copyCurrentStructure(p);
        assertEquals(leaf, _toJson(last));
    }

    // Reference to a range that itself contains references
    @Test
    public void referenceContainingReferences() throws Exception
    {
        TokenBuffer src = _bufferOf(a2q("{'a':{'x':[1,2,{'y':true}]},'b':'end'}"));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
        assertToken(JsonToken.START_OBJECT, p.nextToken());

        // Second buffer: explicitly written tokens and a reference to value of "a"
        TokenBuffer tb2 = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        tb2.writeStartArray();
        tb2.writeString("first");
        tb2.copyCurrentStructure(p);
        tb2.writeNumber(42);
        tb2.writeEndArray();
        assertEquals(a2q("['first',{'x':[1,2,{'y':true}]},42]"), _toJson(tb2));

        // Then third buffer referring to range of second one
        JsonParser p2 = tb2.asParser();
        assertToken(JsonToken.START_ARRAY, p2.nextToken());
        TokenBuffer tb3 = TokenBuffer.forBuffering(p2, null).allowSourceReferences(true);
        tb3.copyCurrentStructure(p2);
        assertNull(p2.nextToken());
        assertSame(tb3._first, tb3._last);
        assertEquals(1, tb3._appendAt);
        assertEquals(a2q("['first',{'x':[1,2,{'y':true}]},42]"), _toJson(tb3));
        assertEquals(a2q("['first',{'x':[1,2,{'y':true}]},42]"), _readAsJson(tb3.asParser()));

        // As well as "append()" which uses copying
        TokenBuffer tb4 = new TokenBuffer(WRITE_CTXT, false).allowSourceReferences(true);
        tb4.append(tb3);
        tb4.append(tb2);
        JsonParser p4 = tb4.asParser();
        assertEquals(a2q("['first',{'x':[1,2,{'y':true}]},42]"), _readAsJson(p4));
        assertEquals(a2q("['first',{'x':[1,2,{'y':true}]},42]"), _readAsJson(p4));
        assertNull(p4.nextToken());
    }

    // Accessors that look ahead must not look past end of referenced range
    @Test
    public void lookAheadAtEndOfRange() throws Exception
    {
        // Source has PROPERTY_NAME right after the value to reference
        TokenBuffer src = _bufferOf(a2q("{'a':{'b':1},'zzz':2}"));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
        assertToken(JsonToken.START_OBJECT, p.nextToken());

        TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        tb.writeStartObject();
        tb.writeName("ref");
        tb.copyCurrentStructure(p);
        tb.writeName("next");
        tb.writeNumber(3);
        tb.writeEndObject();

        JsonParser p2 = tb.asParser();
        assertToken(JsonToken.START_OBJECT, p2.nextToken());
        assertEquals("ref", p2.nextName());
        assertToken(JsonToken.START_OBJECT, ((TokenBuffer.Parser) p2).peekNextToken());
        assertToken(JsonToken.START_OBJECT, p2.nextToken());
        assertEquals("b", p2.nextName());
        assertToken(JsonToken.VALUE_NUMBER_INT, p2.nextToken());
        assertToken(JsonToken.END_OBJECT, ((TokenBuffer.Parser) p2).peekNextToken());
        assertToken(JsonToken.END_OBJECT, p2.nextToken());
        // at end of range: next is from the referring buffer, not from source
        assertToken(JsonToken.PROPERTY_NAME, ((TokenBuffer.Parser) p2).peekNextToken());
        assertEquals("next", p2.nextName());
        assertEquals("next", p2.currentName());
        assertToken(JsonToken.VALUE_NUMBER_INT, p2.nextToken());
        assertEquals(3, p2.getIntValue());
        assertToken(JsonToken.END_OBJECT, p2.nextToken());
        assertNull(((TokenBuffer.Parser) p2).peekNextToken());
        assertNull(p2.nextToken());

        // and skipping over reference too
        p2 = tb.asParser();
        assertToken(JsonToken.START_OBJECT, p2.nextToken());
        assertEquals("ref", p2.nextName());
        assertToken(JsonToken.START_OBJECT, p2.nextToken());
        p2.skipChildren();
        assertToken(JsonToken.END_OBJECT, p2.currentToken());
        assertEquals("next", p2.nextName());
    }

    // References at all positions within segments of the referring buffer (including
    // first entry of a later segment), and ranges at all positions of source buffer
    @Test
    public void referencesAtAllSegmentPositions() throws Exception
    {
        final String VALUE = a2q("{'a':[1,2],'b':'x'}");
        for (int srcPrefix = 0; srcPrefix < 20; ++srcPrefix) {
            for (int dstPrefix = 0; dstPrefix < 36; ++dstPrefix) {
                final String msg = "srcPrefix="+srcPrefix+", dstPrefix="+dstPrefix;
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < srcPrefix; ++i) {
                    sb.append(i).append(',');
                }
                sb.append(VALUE).append(",\"after\"]");
                TokenBuffer src = _bufferOf(sb.toString());
                JsonParser p = src.asParser();
                assertToken(JsonToken.START_ARRAY, p.nextToken());
                for (int i = 0; i < srcPrefix; ++i) {
                    assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
                }
                assertToken(JsonToken.START_OBJECT, p.nextToken());

                TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
                StringBuilder exp = new StringBuilder("[");
                tb.writeStartArray();
                for (int i = 0; i < dstPrefix; ++i) {
                    tb.writeNumber(i);
                    exp.append(i).append(',');
                }
                tb.copyCurrentStructure(p);
                tb.writeString("end");
                tb.writeEndArray();
                exp.append(VALUE).append(",\"end\"]");
                final String expJson = exp.toString();

                // Value referenced, not copied: START_ARRAY, prefix, reference, 2 more
                assertEquals(((dstPrefix + 3) % TokenBuffer.Segment.TOKENS_PER_SEGMENT) + 1, tb._appendAt, msg);

                assertEquals(expJson, _toJson(tb), msg);
                assertEquals(expJson, _readAsJson(tb.asParser()), msg);
                assertEquals(_tokens(MAPPER.createParser(expJson), false),
                        _tokens(tb.asParser(), false), msg);
                assertEquals(_tokens(MAPPER.createParser(expJson), false),
                        _tokens(tb.asParser(), true), msg);
            }
        }
    }

    // Reading via `JsonParserSequence` (as done by type deserializers)
    @Test
    public void copyFromSequence() throws Exception
    {
        TokenBuffer first = _bufferOf(a2q("{'a':[1,2,3]}"));
        JsonParser p = JsonParserSequence.createFlattened(false,
                first.asParser(), MAPPER.createParser(a2q("{'b':[4]}")));
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        tb.copyCurrentStructure(p);
        // reference to buffered content
        assertSame(tb._first, tb._last);
        assertEquals(1, tb._appendAt);
        // and then actual copy from the JSON parser
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        tb.copyCurrentStructure(p);
        assertNull(p.nextToken());

        JsonParser p2 = tb.asParser();
        assertEquals(a2q("{'a':[1,2,3]}"), _readAsJson(p2));
        assertEquals(a2q("{'b':[4]}"), _readAsJson(p2));
        assertNull(p2.nextToken());
    }

    // If buffered content is not complete value, must copy as before
    @Test
    public void unbalancedContentIsCopied() throws Exception
    {
        TokenBuffer first = new TokenBuffer(WRITE_CTXT, false).allowSourceReferences(true);
        first.writeStartObject();
        first.writeName("a");
        first.writeNumber(1);
        TokenBuffer second = new TokenBuffer(WRITE_CTXT, false).allowSourceReferences(true);
        second.writeName("b");
        second.writeNumber(2);
        second.writeEndObject();

        JsonParser p = JsonParserSequence.createFlattened(false,
                first.asParser(), second.asParser());
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        tb.copyCurrentStructure(p);
        assertToken(JsonToken.END_OBJECT, p.currentToken());
        assertNull(p.nextToken());
        assertEquals(a2q("{'a':1,'b':2}"), _toJson(tb));
    }

    // Native ids are retained, and not attached to following tokens
    @Test
    public void nativeIdsRetained() throws Exception
    {
        TokenBuffer src = new TokenBuffer(WRITE_CTXT, true).allowSourceReferences(true);
        src.writeStartArray();
        src.writeObjectId("obj1");
        src.writeTypeId("type1");
        src.writeStartObject();
        src.writeName("a");
        src.writeNumber(1);
        src.writeEndObject();
        src.writeEndArray();

        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertEquals("obj1", p.getObjectId());

        TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
        assertTrue(tb.canWriteObjectId());
        tb.writeStartArray();
        tb.copyCurrentStructure(p);
        // pending ids cleared after appending reference
        assertFalse(tb._hasNativeId);
        tb.writeString("after");
        tb.writeEndArray();

        JsonParser p2 = tb.asParser();
        assertToken(JsonToken.START_ARRAY, p2.nextToken());
        assertToken(JsonToken.START_OBJECT, p2.nextToken());
        assertEquals("obj1", p2.getObjectId());
        assertEquals("type1", p2.getTypeId());
        // Ids of contents must be same as in source
        JsonParser srcP = src.asParser();
        assertToken(JsonToken.START_ARRAY, srcP.nextToken());
        assertToken(JsonToken.START_OBJECT, srcP.nextToken());
        for (int i = 0; i < 3; ++i) {
            assertToken(srcP.nextToken(), p2.nextToken());
            assertEquals(srcP.getObjectId(), p2.getObjectId());
            assertEquals(srcP.getTypeId(), p2.getTypeId());
        }
        assertToken(JsonToken.END_OBJECT, p2.currentToken());
        // but not attached to tokens written after copying
        assertToken(JsonToken.VALUE_STRING, p2.nextToken());
        assertNull(p2.getObjectId());
        assertNull(p2.getTypeId());
        assertToken(JsonToken.END_ARRAY, p2.nextToken());
    }

    // Marker used for references must not collide with any `JsonToken` (if this
    // fails due to new tokens, references are silently disabled: need a new marker)
    @Test
    public void rangeMarkerDoesNotCollide() throws Exception
    {
        for (JsonToken t : JsonToken.values()) {
            assertTrue(t.ordinal() < TokenBuffer.Segment.RAW_TYPE_RANGE,
                    "JsonToken."+t+" ordinal collides with RAW_TYPE_RANGE");
        }
        assertTrue(TokenBuffer.Segment.RANGES_SUPPORTED);
    }

    // Buffers constructed directly do not refer to source buffers by default
    @Test
    public void noReferencesUnlessAllowed() throws Exception
    {
        TokenBuffer src = _bufferOf(_largeArray(1000));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());

        TokenBuffer copy = TokenBuffer.forBuffering(p, null);
        copy.copyCurrentStructure(p);
        assertToken(JsonToken.END_ARRAY, p.currentToken());
        // Actual copy: as many segments as needed for 1002 tokens
        assertNotSame(copy._first, copy._last);
        assertEquals(_largeArray(1000), _toJson(copy));

        // and same if explicitly disabled
        p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        copy = TokenBuffer.forBuffering(p, null).allowSourceReferences(true).allowSourceReferences(false);
        copy.copyCurrentStructure(p);
        assertNotSame(copy._first, copy._last);
        assertEquals(_largeArray(1000), _toJson(copy));
    }

    // But those from `DeserializationContext.bufferForInputBuffering()` do
    @Test
    public void referencesFromContextBuffers() throws Exception
    {
        TokenBuffer src = _bufferOf(_largeArray(1000));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());

        TokenBuffer copy = MAPPER._deserializationContext().bufferForInputBuffering(p);
        copy.copyCurrentStructure(p);
        assertSame(copy._first, copy._last);
        assertEquals(1, copy._appendAt);
        assertEquals(_largeArray(1000), _toJson(copy));
    }

    // ... except for `bufferAsCopyOfValue()`, which always copies
    @Test
    public void noReferencesFromBufferAsCopyOfValue() throws Exception
    {
        TokenBuffer src = _bufferOf(_largeArray(1000));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());

        TokenBuffer copy = MAPPER._deserializationContext().bufferAsCopyOfValue(p);
        assertToken(JsonToken.END_ARRAY, p.currentToken());
        assertNotSame(copy._first, copy._last);
        assertEquals(_largeArray(1000), _toJson(copy));
    }

    // Sub-class that modifies content written: must see all tokens
    static class DoublingIntsBuffer extends TokenBuffer {
        public DoublingIntsBuffer(JsonParser p) { super(p, null); }

        @Override
        public JsonGenerator writeNumber(int i) {
            return super.writeNumber(i * 2);
        }
    }

    // Sub-classes never refer to source buffers, even if allowed
    @Test
    public void noReferencesForSubClasses() throws Exception
    {
        TokenBuffer src = _bufferOf(a2q("{'a':{'b':[1,{'c':2}]}}"));
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_OBJECT, p.nextToken());

        TokenBuffer copy = new DoublingIntsBuffer(p).allowSourceReferences(true);
        copy.copyCurrentStructure(p);
        assertToken(JsonToken.END_OBJECT, p.currentToken());
        assertEquals(a2q("{'a':{'b':[2,{'c':4}]}}"), _toJson(copy));
    }

    static class Point {
        public int x = 1, y = 2;
    }

    // Embedded values that `writeObject()` would convert when copying
    // must not be referenced
    @Test
    public void embeddedValuesConvertedNotReferenced() throws Exception
    {
        // Embedded POJO: serialized if destination has write context
        TokenBuffer src = new TokenBuffer(WRITE_CTXT, false);
        src.writeStartArray();
        src.writeEmbeddedObject(new Point());
        src.writeEndArray();

        TokenBuffer copy = _copyFirstValue(src, WRITE_CTXT);
        assertEquals("START_ARRAY:[ START_OBJECT:{ PROPERTY_NAME:x VALUE_NUMBER_INT:1"
                +" PROPERTY_NAME:y VALUE_NUMBER_INT:2 END_OBJECT:} END_ARRAY:] ",
                _tokens(copy.asParser(), false));

        // but retained as embedded if no write context (same as with copying)
        copy = _copyFirstValue(src, null);
        assertSame(copy._first, copy._last);
        assertEquals(1, copy._appendAt);
        JsonParser p = copy.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.VALUE_EMBEDDED_OBJECT, p.nextToken());
        assertEquals(Point.class, p.getEmbeddedObject().getClass());

        // Embedded null: always converted into VALUE_NULL
        src = new TokenBuffer(WRITE_CTXT, false);
        src.writeStartObject();
        src.writeName("a");
        src.writeEmbeddedObject(null);
        src.writeEndObject();
        for (ObjectWriteContext writeCtxt : new ObjectWriteContext[] { WRITE_CTXT, null }) {
            copy = _copyFirstValue(src, writeCtxt);
            assertEquals("START_OBJECT:{ PROPERTY_NAME:a VALUE_NULL:null END_OBJECT:} ",
                    _tokens(copy.asParser(), false));
        }

        // POJOs within nested ranges (created by buffer without write context) must
        // also be converted by buffer with write context
        src = new TokenBuffer(null, false);
        src.writeStartArray();
        src.writeEmbeddedObject(new Point());
        src.writeEndArray();
        TokenBuffer mid = new TokenBuffer(null, false).allowSourceReferences(true);
        mid.writeStartObject();
        mid.writeName("points");
        p = src.asParser();
        p.nextToken();
        mid.copyCurrentStructure(p);
        mid.writeEndObject();
        // reference to range with POJO
        assertSame(mid._first, mid._last);
        assertEquals(4, mid._appendAt);

        copy = _copyFirstValue(mid, WRITE_CTXT);
        assertEquals("START_OBJECT:{ PROPERTY_NAME:points START_ARRAY:[ START_OBJECT:{"
                +" PROPERTY_NAME:x VALUE_NUMBER_INT:1 PROPERTY_NAME:y VALUE_NUMBER_INT:2"
                +" END_OBJECT:} END_ARRAY:] END_OBJECT:} ",
                _tokens(copy.asParser(), false));
        // but without write context, can refer to it
        copy = _copyFirstValue(mid, null);
        assertSame(copy._first, copy._last);
        assertEquals(1, copy._appendAt);

        // but byte[] is never converted, so can be referenced
        src = new TokenBuffer(WRITE_CTXT, false);
        src.writeStartArray();
        src.writeBinary(new byte[] { 1, 2, 3 });
        src.writeEndArray();
        copy = _copyFirstValue(src, WRITE_CTXT);
        assertSame(copy._first, copy._last);
        assertEquals(1, copy._appendAt);
        p = copy.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.VALUE_EMBEDDED_OBJECT, p.nextToken());
        assertArrayEquals(new byte[] { 1, 2, 3 }, p.getBinaryValue());
    }

    static class TokenBufferHolder {
        public TokenBuffer raw;
        public int[] other;
    }

    // `TokenBuffer` valued properties are retained, so must not keep
    // source buffers reachable
    @Test
    public void tokenBufferPropertyDoesNotReferenceSource() throws Exception
    {
        // Must be read from a buffer: content after `raw` must not be reachable
        TokenBuffer src = _bufferOf(a2q("{'raw':{'a':[1,2,3]},'other':"+_largeArray(1000)+"}"));
        TokenBufferHolder h = MAPPER.readValue(src.asParser(), TokenBufferHolder.class);
        assertEquals(1000, h.other.length);
        assertEquals(a2q("{'a':[1,2,3]}"), _toJson(h.raw));
        // Actual copy of all 8 tokens (not a single reference to the source)
        assertSame(h.raw._first, h.raw._last);
        assertEquals(8, h.raw._appendAt);
    }

    // Scanning for end of value skips whole segments when possible: verify that
    // results match copying, regardless of where values start and end relative
    // to segment boundaries, both for direct references and references within
    // references.
    @Test
    public void rangeScanAcrossSegmentBoundaries() throws Exception
    {
        final int[] counts = { 0, 1, 7, 8, 14, 15, 16, 17, 31, 32, 33, 47, 64 };
        for (int pad = 0; pad < 18; ++pad) {
            for (int shape = 0; shape < 6; ++shape) {
                for (int count : counts) {
                    for (int nesting = 0; nesting < 4; ++nesting) {
                        TokenBuffer src = new TokenBuffer(WRITE_CTXT, false);
                        src.writeStartArray();
                        for (int i = 0; i < pad; ++i) {
                            src.writeBoolean(true);
                        }
                        _writeScanContent(src, shape, count, nesting);
                        // Structured sibling right after (so that nesting depth drops to 0
                        // and rises again), and enough content to fill the last segment
                        src.writeStartArray();
                        src.writeEndArray();
                        for (int i = 0; i < TokenBuffer.Segment.TOKENS_PER_SEGMENT; ++i) {
                            src.writeString("after");
                        }
                        src.writeEndArray();

                        for (int pad2 = 0; pad2 < 16; pad2 += 5) {
                            final String desc = "pad="+pad+", shape="+shape+", count="+count
                                    +", nesting="+nesting+", pad2="+pad2;
                            TokenBuffer copy1 = _rebuffer(src, false, pad2);
                            TokenBuffer ref1 = _rebuffer(src, true, pad2);
                            TokenBuffer copy2 = _rebuffer(copy1, false, pad);
                            TokenBuffer ref2 = _rebuffer(ref1, true, pad);
                            // Both value and sibling referenced, except that values with
                            // embedded nulls must be copied...
                            final boolean hasNull = (shape == 4) && (count > 0);
                            assertEquals(hasNull ? 1 : 2, _rangeCount(ref1), desc);
                            // (and copying converts embedded nulls into VALUE_NULLs)
                            assertEquals(2, _rangeCount(ref2), desc);
                            assertEquals(_tokens(copy1.asParser(), false), _tokens(ref1.asParser(), false), desc);
                            assertEquals(_tokens(copy2.asParser(), false), _tokens(ref2.asParser(), false), desc);
                        }
                    }
                }
            }
        }
    }

    // Similarly, nested references to ranges with POJOs must be found when
    // skipping whole segments
    @Test
    public void nestedRangeWithPojosAcrossSegments() throws Exception
    {
        TokenBuffer src = new TokenBuffer(null, false);
        src.writeStartArray();
        src.writeEmbeddedObject(new Point());
        src.writeEndArray();

        for (int pad = 0; pad < 3 * TokenBuffer.Segment.TOKENS_PER_SEGMENT; ++pad) {
            final String desc = "pad="+pad;
            TokenBuffer mid = new TokenBuffer(null, false).allowSourceReferences(true);
            mid.writeStartArray();
            for (int i = 0; i < pad; ++i) {
                mid.writeNumber(i);
            }
            JsonParser p = src.asParser();
            p.nextToken();
            mid.copyCurrentStructure(p);
            for (int i = 0; i < 2 * TokenBuffer.Segment.TOKENS_PER_SEGMENT; ++i) {
                mid.writeNumber(i);
            }
            mid.writeEndArray();
            assertEquals(1, _rangeCount(mid), desc);

            // With write context, POJO must be serialized, so cannot refer to `mid`
            TokenBuffer copy = _copyFirstValue(mid, WRITE_CTXT);
            assertEquals(0, _rangeCount(copy), desc);
            assertTrue(_tokens(copy.asParser(), false).contains(
                    " START_OBJECT:{ PROPERTY_NAME:x VALUE_NUMBER_INT:1 PROPERTY_NAME:y VALUE_NUMBER_INT:2 END_OBJECT:} "),
                    desc);
            // but without, can
            copy = _copyFirstValue(mid, null);
            assertEquals(1, _rangeCount(copy), desc);
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    // Writes an Array with `count` entries of given shape, within `nesting` Arrays
    private static void _writeScanContent(TokenBuffer tb, int shape, int count, int nesting)
        throws Exception
    {
        tb.writeStartArray();
        for (int i = 0; i < nesting; ++i) {
            tb.writeStartArray();
        }
        for (int i = 0; i < count; ++i) {
            switch (shape) {
            case 0: // scalars
                tb.writeNumber(i);
                break;
            case 1: // empty Arrays
                tb.writeStartArray();
                tb.writeEndArray();
                break;
            case 2: // small Objects
                tb.writeStartObject();
                tb.writeName("a");
                tb.writeNumber(i);
                tb.writeEndObject();
                break;
            case 3: // one embedded byte[] (can be referenced)
                if (i == count / 2) {
                    tb.writeEmbeddedObject(new byte[] { 1, 2 });
                } else {
                    tb.writeString("s"+i);
                }
                break;
            case 4: // one embedded null (cannot be referenced)
                if (i == count / 2) {
                    tb.writeEmbeddedObject(null);
                } else {
                    tb.writeNumber(i);
                }
                break;
            default: // Arrays nested to varying depths
                for (int j = 0; j <= (i % 5); ++j) {
                    tb.writeStartArray();
                }
                for (int j = 0; j <= (i % 5); ++j) {
                    tb.writeEndArray();
                }
            }
        }
        for (int i = 0; i < nesting; ++i) {
            tb.writeEndArray();
        }
        tb.writeEndArray();
    }

    // Copies contents of the root-level Array of `src` into a new buffer, after
    // `pad` additional entries
    private TokenBuffer _rebuffer(TokenBuffer src, boolean allowRefs, int pad) throws Exception
    {
        TokenBuffer dst = new TokenBuffer(WRITE_CTXT, false).allowSourceReferences(allowRefs);
        dst.writeStartArray();
        for (int i = 0; i < pad; ++i) {
            dst.writeNumber(-i);
        }
        JsonParser p = src.asParser();
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        while (p.nextToken() != JsonToken.END_ARRAY) {
            dst.copyCurrentStructure(p);
        }
        dst.writeEndArray();
        return dst;
    }

    // Number of references to ranges directly in given buffer
    private static int _rangeCount(TokenBuffer tb) {
        int count = 0;
        for (TokenBuffer.Segment seg = tb._first; seg != null; seg = seg.next()) {
            for (int i = 0; i < TokenBuffer.Segment.TOKENS_PER_SEGMENT; ++i) {
                if (seg.rawType(i) == TokenBuffer.Segment.RAW_TYPE_RANGE) {
                    ++count;
                }
            }
        }
        return count;
    }

    // Copies the first value of given buffer into a new buffer that allows references
    private static TokenBuffer _copyFirstValue(TokenBuffer src, ObjectWriteContext writeCtxt) throws Exception {
        JsonParser p = src.asParser();
        p.nextToken();
        TokenBuffer copy = new TokenBuffer(writeCtxt, false).allowSourceReferences(true);
        copy.copyCurrentStructure(p);
        return copy;
    }

    private TokenBuffer _bufferOf(String json) throws Exception {
        try (JsonParser p = MAPPER.createParser(json)) {
            p.nextToken();
            TokenBuffer tb = TokenBuffer.forBuffering(p, null).allowSourceReferences(true);
            tb.copyCurrentStructure(p);
            return tb;
        }
    }

    private String _toJson(TokenBuffer tb) throws Exception {
        StringWriter sw = new StringWriter();
        try (JsonGenerator g = MAPPER.createGenerator(sw)) {
            tb.serialize(g);
        }
        return sw.toString();
    }

    // Reads next value from parser and returns it as JSON
    private String _readAsJson(JsonParser p) throws Exception {
        StringWriter sw = new StringWriter();
        p.nextToken();
        try (JsonGenerator g = MAPPER.createGenerator(sw)) {
            g.copyCurrentStructure(p);
        }
        return sw.toString();
    }

    // Returns description of all tokens; for TokenBuffer parser, also verifies
    // that `peekNextToken()` matches. If `useNextFieldName`, uses `nextName()`
    // where field name or end of Object is expected.
    private static String _tokens(JsonParser p, boolean useNextFieldName) throws Exception {
        StringBuilder sb = new StringBuilder();
        // Track nesting from tokens read (root context of TokenBuffer parser may
        // be that of the source parser, so it cannot be used)
        java.util.ArrayDeque<Boolean> inObject = new java.util.ArrayDeque<>();
        while (true) {
            JsonToken peeked = (p instanceof TokenBuffer.Parser)
                    ? ((TokenBuffer.Parser) p).peekNextToken() : null;
            JsonToken t;
            if (useNextFieldName && Boolean.TRUE.equals(inObject.peek())
                    && (p.currentToken() != JsonToken.PROPERTY_NAME)) {
                String name = p.nextName();
                t = p.currentToken();
                if (t == JsonToken.PROPERTY_NAME) {
                    assertEquals(p.currentName(), name);
                } else {
                    assertNull(name);
                }
            } else {
                t = p.nextToken();
            }
            if (p instanceof TokenBuffer.Parser) {
                assertEquals(t, peeked);
            }
            if (t == null) {
                return sb.toString();
            }
            if (t.isStructStart()) {
                inObject.push(t == JsonToken.START_OBJECT);
            } else if (t.isStructEnd()) {
                inObject.pop();
            }
            sb.append(t).append(':').append(p.getString()).append(' ');
        }
    }

    private static String _largeArray(int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < count; ++i) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(i);
        }
        return sb.append(']').toString();
    }
}
