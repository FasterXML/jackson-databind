package tools.jackson.databind.util;

import java.io.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.TreeMap;

import tools.jackson.core.*;
import tools.jackson.core.base.ParserMinimalBase;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.core.exc.StreamWriteException;
import tools.jackson.core.exc.UnexpectedEndOfInputException;
import tools.jackson.core.io.CharacterEscapes;
import tools.jackson.core.io.NumberInput;
import tools.jackson.core.io.NumberOutput;
import tools.jackson.core.sym.PropertyNameMatcher;
import tools.jackson.core.util.ByteArrayBuilder;
import tools.jackson.core.util.JacksonFeatureSet;
import tools.jackson.core.util.JsonParserSequence;
import tools.jackson.core.util.SimpleStreamWriteContext;
import tools.jackson.databind.*;

/**
 * Utility class used for efficient storage of {@link JsonToken}
 * sequences, needed for temporary buffering.
 * Space efficient for different sequence lengths (especially so for smaller
 * ones; but not significantly less efficient for larger), highly efficient
 * for linear iteration and appending. Implemented as segmented/chunked
 * linked list of tokens; only modifications are via appends.
 */
public class TokenBuffer
// Won't use JsonGeneratorBase, to minimize overhead for validity checking
    extends JsonGenerator
{
    protected final static int DEFAULT_STREAM_WRITE_FEATURES = StreamWriteFeature.collectDefaults();

    // Should work for now
    protected final static JacksonFeatureSet<StreamWriteCapability> BOGUS_WRITE_CAPABILITIES
        = JacksonFeatureSet.fromDefaults(StreamWriteCapability.values());

    /*
    /**********************************************************************
    /* Configuration
    /**********************************************************************
     */

    /**
     * Parse context from "parent" parser (one from which content to buffer is read,
     * if specified). Used, if available, when reading content, to present full
     * context as if content was read from the original parser: this is useful
     * in error reporting and sometimes processing as well.
     */
    protected TokenStreamContext _parentContext;

    /**
     * Bit flag composed of bits that indicate which
     * {@link StreamWriteFeature}s
     * are enabled.
     *<p>
     * NOTE: most features have no effect on this class
     */
    protected int _streamWriteFeatures;

    protected final StreamReadConstraints _streamReadConstraints;

    protected boolean _closed;

    protected boolean _hasNativeTypeIds;

    protected boolean _hasNativeObjectIds;

    protected boolean _mayHaveNativeIds;

    /**
     * Flag set during construction, if use of {@link BigDecimal} is to be forced
     * on all floating-point values.
     */
    protected boolean _forceBigDecimal;

    /**
     * Flag that indicates whether this buffer may refer to contents of other
     * {@link TokenBuffer}s it copies from (see {@link #allowSourceReferences(boolean)}),
     * instead of copying them.
     *
     * @since 3.1.10
     */
    protected boolean _allowSourceReferences;

    /*
    /**********************************************************************
    /* Token buffering state
    /**********************************************************************
     */

    /**
     * First segment, for contents this buffer has
     */
    protected Segment _first;

    /**
     * Last segment of this buffer, one that is used
     * for appending more tokens
     */
    protected Segment _last;

    /**
     * Offset within last segment,
     */
    protected int _appendAt;

    /**
     * If native type ids supported, this is the id for following
     * value (or first token of one) to be written.
     */
    protected Object _typeId;

    /**
     * If native object ids supported, this is the id for following
     * value (or first token of one) to be written.
     */
    protected Object _objectId;

    /**
     * Do we currently have a native type or object id buffered?
     */
    protected boolean _hasNativeId = false;

    /*
    /**********************************************************************
    /* Output state
    /**********************************************************************
     */

    protected SimpleStreamWriteContext _tokenWriteContext;

    // 05-Oct-2017, tatu: need to consider if this needs to  be properly linked...
    //   especially for "convertValue()" use case
    /**
     * @since 3.0
     */
    protected ObjectWriteContext _objectWriteContext; // = ObjectWriteContext.empty();

    /*
    /**********************************************************************
    /* Life-cycle: constructors
    /**********************************************************************
     */

    /**
     * @param hasNativeIds Whether resulting {@link JsonParser} (if created)
     *   is considered to support native type and object ids
     */
    @Deprecated
    public TokenBuffer(boolean hasNativeIds)
    {
        _streamWriteFeatures = DEFAULT_STREAM_WRITE_FEATURES;
        _tokenWriteContext = SimpleStreamWriteContext.createRootContext(null);
        // at first we have just one segment
        _first = _last = new Segment();
        _appendAt = 0;
        _hasNativeTypeIds = hasNativeIds;
        _hasNativeObjectIds = hasNativeIds;

        // Nothing to base constraints on so:
        _streamReadConstraints = StreamReadConstraints.defaults();

        _mayHaveNativeIds = _hasNativeTypeIds || _hasNativeObjectIds;
    }

    /**
     * @since 3.0
     */
    public TokenBuffer(ObjectWriteContext writeContext, boolean hasNativeIds)
    {
        _objectWriteContext = writeContext;
        _streamWriteFeatures = DEFAULT_STREAM_WRITE_FEATURES;
        _tokenWriteContext = SimpleStreamWriteContext.createRootContext(null);

        // Nothing to base constraints on so:
        _streamReadConstraints = StreamReadConstraints.defaults();

        // at first we have just one segment
        _first = _last = new Segment();
        _appendAt = 0;
        _hasNativeTypeIds = hasNativeIds;
        _hasNativeObjectIds = hasNativeIds;

        _mayHaveNativeIds = _hasNativeTypeIds || _hasNativeObjectIds;
    }

    protected TokenBuffer(JsonParser p, ObjectReadContext ctxt)
    {
        _parentContext = p.streamReadContext();
        // Work-around mostly for unit tests; either should be able to provide
        // proper values but context preferable.
        _streamReadConstraints = (ctxt == null) ? p.streamReadConstraints() : ctxt.streamReadConstraints();
        _streamWriteFeatures = DEFAULT_STREAM_WRITE_FEATURES;
        _tokenWriteContext = SimpleStreamWriteContext.createRootContext(null);
        // at first we have just one segment
        _first = _last = new Segment();
        _appendAt = 0;
        _hasNativeTypeIds = p.canReadTypeId();
        _hasNativeObjectIds = p.canReadObjectId();
        _mayHaveNativeIds = _hasNativeTypeIds || _hasNativeObjectIds;
        if (ctxt instanceof DeserializationContext deserializationContext) {
            _forceBigDecimal = deserializationContext.isEnabled(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        } else {
            _forceBigDecimal = false;
        }
    }

    /*
    /**********************************************************************
    /* Life-cycle: helper factory methods
    /**********************************************************************
     */

    /**
     * Specialized factory method used when we are generating token stream for further processing
     * without tokens coming from specific input token stream.
     *
     * @since 3.0
     */
    public static TokenBuffer forGeneration()
    {
        return new TokenBuffer(false);
    }

    /**
     * Specialized factory method used when we are specifically buffering contents of
     * a token stream for further processing.
     *
     * @since 3.0
     */
    public static TokenBuffer forBuffering(JsonParser p, ObjectReadContext ctxt) {
        return new TokenBuffer(p, ctxt);
    }

    /*
    /**********************************************************************
    /* Life-cycle: initialization
    /**********************************************************************
     */

    /**
     * Method that allows explicitly specifying parent parse context to associate
     * with contents of this buffer. Usually context is assigned at construction,
     * based on given parser; but it is not always available, and may not contain
     * intended context.
     */
    public TokenBuffer overrideParentContext(TokenStreamContext ctxt) {
        _parentContext = ctxt;
        return this;
    }

    public TokenBuffer forceUseOfBigDecimal(boolean b) {
        _forceBigDecimal = b;
        return this;
    }

    /**
     * Method for specifying whether this buffer may refer to contents of other
     * {@link TokenBuffer}s it copies structured values (Objects, Arrays) from (via
     * {@link #copyCurrentStructure}), instead of copying them token by token.
     * This avoids repeated copying of content that is re-buffered (as with nested
     * polymorphic values), but means that this buffer keeps source buffers
     * reachable as long as it is itself reachable.
     *<p>
     * Should therefore only be enabled for buffers that are not retained for longer
     * than the processing that created them.
     *<p>
     * NOTE: referenced content is exposed as stored in the source buffer, without
     * the normalization that copying may do: for example, a {@link Short} value
     * stays a {@code Short} (copying converts it to {@link Integer}), and
     * a {@link SerializableString} stays as-is (copying converts it to {@link String}).
     * Disabled by default for buffers constructed directly; enabled for buffers
     * created by {@link DeserializationContext#bufferForInputBuffering(JsonParser)}.
     *<p>
     * NOTE: only has effect on instances of {@link TokenBuffer} itself, not
     * on sub-classes (which may override write methods and so need to see all
     * tokens written).
     *
     * @param state Whether to allow references to source buffers ({@code true})
     *    or not ({@code false})
     *
     * @return This buffer, to allow call chaining
     *
     * @since 3.1.10
     */
    public TokenBuffer allowSourceReferences(boolean state) {
        _allowSourceReferences = state;
        return this;
    }

    /*
    /**********************************************************************
    /* Parser construction
    /**********************************************************************
     */

    /**
     * Method used to create a {@link JsonParser} that can read contents
     * stored in this buffer. Will create an "empty" read context
     * (see {@link ObjectReadContext#empty()} which often is not what you want.
     *<p>
     * Note: instances are not synchronized, that is, they are not thread-safe
     * if there are concurrent appends to the underlying buffer.
     *
     * @return Parser that can be used for reading contents stored in this buffer
     */
    public JsonParser asParser() {
        return new Parser(ObjectReadContext.empty(), this,
                _first, _hasNativeTypeIds, _hasNativeObjectIds,
                _parentContext, _streamReadConstraints);
    }

    /**
     * Method used to create a {@link JsonParser} that can read contents
     * stored in this buffer.
     *<p>
     * Note: instances are not synchronized, that is, they are not thread-safe
     * if there are concurrent appends to the underlying buffer.
     *
     * @param readCtxt Active read context to use.
     *
     * @return Parser that can be used for reading contents stored in this buffer
     */
    public JsonParser asParser(ObjectReadContext readCtxt)
    {
        return new Parser(readCtxt, this,
                _first, _hasNativeTypeIds, _hasNativeObjectIds,
                _parentContext, _streamReadConstraints);
    }

    /**
     * @param p0 Parser to use for accessing source information
     *    like location, streamReadConstraints
     */
    public JsonParser asParser(ObjectReadContext readCtxt, JsonParser p0)
    {
        StreamReadConstraints src = (p0 == null)
                ? _streamReadConstraints : p0.streamReadConstraints();
        Parser p = new Parser(readCtxt, this,
                _first, _hasNativeTypeIds, _hasNativeObjectIds,
                _parentContext, src);
        if (p0 != null) {
            p.setLocation(p0.currentTokenLocation());
        }
        return p;
    }

    /**
     * Same as:
     *<pre>
     *  JsonParser p = asParser(readCtxt);
     *  p.nextToken();
     *  return p;
     *</pre>
     */
    public JsonParser asParserOnFirstToken(ObjectReadContext readCtxt)
        throws JacksonException
    {
        JsonParser p = asParser(readCtxt);
        p.nextToken();
        return p;
    }

    public JsonParser asParserOnFirstToken(ObjectReadContext readCtxt,
            JsonParser src) throws JacksonException
    {
        JsonParser p = asParser(readCtxt, src);
        p.nextToken();
        return p;
    }

    /*
    /**********************************************************************
    /* Versioned (mostly since buffer is `JsonGenerator`
    /**********************************************************************
     */

    @Override
    public Version version() {
        return tools.jackson.databind.cfg.PackageVersion.VERSION;
    }

    /*
    /**********************************************************************
    /* `JsonGenerator` config access
    /**********************************************************************
     */
    
    @Override
    public CharacterEscapes getCharacterEscapes() { return null; }

    @Override
    public int getHighestNonEscapedChar() { return 0; }

    @Override
    public PrettyPrinter getPrettyPrinter() { return null; }

    @Override
    public FormatSchema getSchema() { return null; }

    /*
    /**********************************************************************
    /* Additional accessors
    /**********************************************************************
     */

    public JsonToken firstToken() {
        // no need to null check; never create without `_first`
        if (_first._hasRanges && (_first.rawType(0) == Segment.RAW_TYPE_RANGE)) {
            BufferedRange range = (BufferedRange) _first.get(0);
            return range.startSegment.type(range.startIndex);
        }
        return _first.type(0);
    }

    /**
     * Accessor for checking whether this buffer has one or more tokens
     * or not.
     *
     * @return True if this buffer instance has no tokens
     *
     * @since 2.13
     */
    public boolean isEmpty() {
        return (_appendAt == 0) && (_first == _last);
    }
    /*
    /**********************************************************************
    /* Other custom methods not needed for implementing interfaces
    /**********************************************************************
     */

    /**
     * Helper method that will append contents of given buffer into this
     * buffer.
     * Not particularly optimized; can be made faster if there is need.
     *
     * @return This buffer
     */
    @SuppressWarnings("resource")
    public TokenBuffer append(TokenBuffer other)
    {
        // Important? If source has native ids, need to store
        if (!_hasNativeTypeIds) {
            _hasNativeTypeIds = other.canWriteTypeId();
        }
        if (!_hasNativeObjectIds) {
            _hasNativeObjectIds = other.canWriteObjectId();
        }
        _mayHaveNativeIds = _hasNativeTypeIds || _hasNativeObjectIds;

        JsonParser p = other.asParser();
        while (p.nextToken() != null) {
            copyCurrentStructure(p);
        }
        return this;
    }

    /**
     * Helper method that will write all contents of this buffer
     * using given {@link JsonGenerator}.
     *<p>
     * Note: this method would be enough to implement
     * <code>ValueSerializer</code>  for <code>TokenBuffer</code> type;
     * but we cannot have upwards
     * references (from core to mapper package); and as such we also
     * cannot take second argument.
     */
    public void serialize(JsonGenerator gen) throws JacksonException
    {
        Segment segment = _first;
        int ptr = -1;

        final boolean checkIds = _mayHaveNativeIds;
        boolean hasIds = checkIds && (segment.hasIds());
        // @since 3.1.10: for following references to buffered ranges
        RangeFrame frame = null;

        while (true) {
            // End of referenced range(s)? Continue after reference
            while ((frame != null) && frame.range.endsAt(segment, ptr)) {
                segment = frame.returnSegment;
                ptr = frame.returnIndex;
                frame = frame.parent;
                hasIds = checkIds && (segment.hasIds());
            }
            if (++ptr >= Segment.TOKENS_PER_SEGMENT) {
                ptr = 0;
                segment = segment.next();
                if (segment == null) break;
                hasIds = checkIds && (segment.hasIds());
            }
            if (segment._hasRanges && (segment.rawType(ptr) == Segment.RAW_TYPE_RANGE)) {
                BufferedRange range = (BufferedRange) segment.get(ptr);
                frame = new RangeFrame(segment, ptr, range, frame);
                segment = range.startSegment;
                ptr = range.startIndex;
                hasIds = checkIds && (segment.hasIds());
            }
            JsonToken t = segment.type(ptr);
            if (t == null) break;

            if (hasIds) {
                Object id = segment.findObjectId(ptr);
                if (id != null) {
                    gen.writeObjectId(id);
                }
                id = segment.findTypeId(ptr);
                if (id != null) {
                    gen.writeTypeId(id);
                }
            }

            // Note: copied from 'copyCurrentEvent'...
            switch (t) {
            case START_OBJECT:
                gen.writeStartObject();
                break;
            case END_OBJECT:
                gen.writeEndObject();
                break;
            case START_ARRAY:
                gen.writeStartArray();
                break;
            case END_ARRAY:
                gen.writeEndArray();
                break;
            case PROPERTY_NAME:
            {
                // 13-Dec-2010, tatu: Maybe we should start using different type tokens to reduce casting?
                Object ob = segment.get(ptr);
                if (ob instanceof SerializableString str) {
                    gen.writeName(str);
                } else {
                    gen.writeName((String) ob);
                }
            }
                break;
            case VALUE_STRING:
                {
                    Object ob = segment.get(ptr);
                    if (ob instanceof SerializableString str) {
                        gen.writeString(str);
                    } else {
                        gen.writeString((String) ob);
                    }
                }
                break;
            case VALUE_NUMBER_INT:
                {
                    Object n = segment.get(ptr);
                    if (n instanceof Integer i) {
                        gen.writeNumber(i);
                    } else if (n instanceof BigInteger bi) {
                        gen.writeNumber(bi);
                    } else if (n instanceof Long l) {
                        gen.writeNumber(l);
                    } else if (n instanceof Short s) {
                        gen.writeNumber(s);
                    } else if (n instanceof String str) {
                        // [databind#5706]
                        gen.writeNumber(str); 
                    } else {
                        gen.writeNumber(((Number) n).intValue());
                    }
                }
                break;
            case VALUE_NUMBER_FLOAT:
                {
                    Object n = segment.get(ptr);
                    if (n instanceof Double d) {
                        gen.writeNumber(d);
                    } else if (n instanceof BigDecimal bd) {
                        gen.writeNumber(bd);
                    } else if (n instanceof Float f) {
                        gen.writeNumber(f);
                    } else if (n == null) {
                        gen.writeNull();
                    } else if (n instanceof String str) {
                        gen.writeNumber(str);
                    } else {
                        throw new StreamWriteException(gen, String.format(
                                "Unrecognized value type for VALUE_NUMBER_FLOAT: %s, cannot serialize",
                                n.getClass().getName()));
                    }
                }
                break;
            case VALUE_TRUE:
                gen.writeBoolean(true);
                break;
            case VALUE_FALSE:
                gen.writeBoolean(false);
                break;
            case VALUE_NULL:
                gen.writeNull();
                break;
            case VALUE_EMBEDDED_OBJECT:
                {
                    Object value = segment.get(ptr);
                    // 01-Sep-2016, tatu: as per [databind#1361], should use `writeEmbeddedObject()`;
                    //    however, may need to consider alternatives for some well-known types
                    //    first
                    if (value instanceof RawValue rawValue) {
                        rawValue.serialize(gen);
                    } else if (value instanceof JacksonSerializable) {
                        gen.writePOJO(value);
                    } else {
                        gen.writeEmbeddedObject(value);
                    }
                }
                break;
            default:
                throw new RuntimeException("Internal error: should never end up through this code path");
            }
        }
    }

    /**
     * Helper method used by standard deserializer.
     */
    public TokenBuffer deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        if (!p.hasToken(JsonToken.PROPERTY_NAME)) {
            copyCurrentStructure(p);
            return this;
        }
        // 28-Oct-2014, tatu: As per [databind#592], need to support a special case of starting from
        //    PROPERTY_NAME, which is taken to mean that we are missing START_OBJECT, but need
        //    to assume one did exist.
        JsonToken t;
        writeStartObject();
        do {
            copyCurrentStructure(p);
        } while ((t = p.nextToken()) == JsonToken.PROPERTY_NAME);
        if (t != JsonToken.END_OBJECT) {
            ctxt.reportWrongTokenException(TokenBuffer.class, JsonToken.END_OBJECT,
                    "Expected END_OBJECT after copying contents of a JsonParser into TokenBuffer, got "+t);
            // never gets here
        }
        writeEndObject();
        return this;
    }

    @Override
    @SuppressWarnings("resource")
    public String toString()
    {
        // Let's print up to 100 first tokens...
        final int MAX_COUNT = 100;

        StringBuilder sb = new StringBuilder();
        sb.append("[TokenBuffer: ");

        /*
sb.append("NativeTypeIds=").append(_hasNativeTypeIds).append(",");
sb.append("NativeObjectIds=").append(_hasNativeObjectIds).append(",");
*/

        JsonParser p = asParser();
        int count = 0;
        final boolean hasNativeIds = _hasNativeTypeIds || _hasNativeObjectIds;

        while (true) {
            JsonToken t = p.nextToken();
            if (t == null) break;

            if (count < MAX_COUNT) {
                if (count > 0) {
                    sb.append(", ");
                }
                if (hasNativeIds) {
                    _appendNativeIds(sb);
                }
                sb.append(t.toString());
                if (t == JsonToken.PROPERTY_NAME) {
                    sb.append('(');
                    sb.append(p.currentName());
                    sb.append(')');
                }
            }
            ++count;
        }
        if (count >= MAX_COUNT) {
            sb.append(" ... (truncated ").append(count-MAX_COUNT).append(" entries)");
        }
        sb.append(']');
        return sb.toString();
    }

    private final void _appendNativeIds(StringBuilder sb)
    {
        Object objectId = _last.findObjectId(_appendAt-1);
        if (objectId != null) {
            sb.append("[objectId=").append(String.valueOf(objectId)).append(']');
        }
        Object typeId = _last.findTypeId(_appendAt-1);
        if (typeId != null) {
            sb.append("[typeId=").append(String.valueOf(typeId)).append(']');
        }
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: context
    /**********************************************************************
     */

    @Override
    public TokenStreamContext streamWriteContext() { return _tokenWriteContext; }

    @Override
    public Object currentValue() {
        return _tokenWriteContext.currentValue();
    }

    @Override
    public void assignCurrentValue(Object v) {
        _tokenWriteContext.assignCurrentValue(v);
    }

    @Override
    public ObjectWriteContext objectWriteContext() { return _objectWriteContext; }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: configuration
    /**********************************************************************
     */

    @Override
    public JsonGenerator configure(StreamWriteFeature f, boolean state) {
        if (state) {
            _streamWriteFeatures |= f.getMask();
        } else {
            _streamWriteFeatures &= ~f.getMask();
        }
        return this;
    }

    //public JsonGenerator configure(SerializationFeature f, boolean state) { }

    @Override
    public boolean isEnabled(StreamWriteFeature f) {
        return (_streamWriteFeatures & f.getMask()) != 0;
    }

    @Override
    public int streamWriteFeatures() {
        return _streamWriteFeatures;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: capability introspection
    /**********************************************************************
     */

    // 20-May-2020, tatu: This may or may not be enough -- ideally access is
    //    via `DeserializationContext`, not parser, but if latter is needed
    //    then we'll need to pass this from parser contents of which were
    //    buffered.
    @Override
    public JacksonFeatureSet<StreamWriteCapability> streamWriteCapabilities() {
        return BOGUS_WRITE_CAPABILITIES;
    }

    @Override
    public boolean has(StreamWriteCapability capability) {
        return BOGUS_WRITE_CAPABILITIES.isEnabled(capability);
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: low-level output handling
    /**********************************************************************
     */

    @Override
    public void flush() { /* NOP */ }

    @Override
    public void close() {
        _closed = true;
    }

    @Override
    public boolean isClosed() { return _closed; }

    @Override
    public Object streamWriteOutputTarget() { return null; }

    @Override
    public int streamWriteOutputBuffered() { return -1; }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: write methods, structural
    /**********************************************************************
     */

    @Override
    public final JsonGenerator writeStartArray()
    {
        _appendStartMarker(JsonToken.START_ARRAY);
        _tokenWriteContext = _tokenWriteContext.createChildArrayContext(null);
        return this;
    }

    @Override
    public final JsonGenerator writeStartArray(Object forValue)
    {
        _appendStartMarker(JsonToken.START_ARRAY);
        _tokenWriteContext = _tokenWriteContext.createChildArrayContext(forValue);
        return this;
    }

    @Override
    public final JsonGenerator writeStartArray(Object forValue, int len)
    {
        _appendStartMarker(JsonToken.START_ARRAY);
        _tokenWriteContext = _tokenWriteContext.createChildArrayContext(forValue);
        return this;
    }

    @Override
    public final JsonGenerator writeEndArray()
    {
        _appendEndMarker(JsonToken.END_ARRAY);
        return this;
    }

    @Override
    public final JsonGenerator writeStartObject()
    {
        _appendStartMarker(JsonToken.START_OBJECT);
        _tokenWriteContext = _tokenWriteContext.createChildObjectContext(null);
        return this;
    }

    @Override
    public JsonGenerator writeStartObject(Object forValue)
    {
        _appendStartMarker(JsonToken.START_OBJECT);
        _tokenWriteContext = _tokenWriteContext.createChildObjectContext(forValue);
        return this;
    }

    @Override
    public JsonGenerator writeStartObject(Object forValue, int size)
    {
        _appendStartMarker(JsonToken.START_OBJECT);
        _tokenWriteContext = _tokenWriteContext.createChildObjectContext(forValue);
        return this;
    }

    @Override
    public final JsonGenerator writeEndObject() {
        _appendEndMarker(JsonToken.END_OBJECT);
        return this;
    }

    @Override
    public final JsonGenerator writeName(String name) {
        _tokenWriteContext.writeName(name);
        _appendName(name);
        return this;
    }

    @Override
    public JsonGenerator writeName(SerializableString name) {
        _tokenWriteContext.writeName(name.getValue());
        _appendName(name);
        return this;
    }

    @Override
    public JsonGenerator writePropertyId(long id) {
        // 15-Aug-2019, tatu: could and probably should be improved to support
        //    buffering but...
        final String name = Long.toString(id);
        _tokenWriteContext.writeName(name);
        _appendName(name);
        return this;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: write methods, textual
    /**********************************************************************
     */

    @Override
    public JsonGenerator writeString(String text) {
        if (text == null) {
            writeNull();
        } else {
            _appendValue(JsonToken.VALUE_STRING, text);
        }
        return this;
    }

    @Override
    public JsonGenerator writeString(char[] text, int offset, int len) {
        return writeString(new String(text, offset, len));
    }

    @Override
    public JsonGenerator writeString(SerializableString text) {
        if (text == null) {
            writeNull();
        } else {
            _appendValue(JsonToken.VALUE_STRING, text);
        }
        return this;
    }

    @Override
    public JsonGenerator writeString(Reader reader, final int len)
    {
        if (reader == null) {
            _reportError("null reader");
        }
        int toRead = (len >= 0) ? len : Integer.MAX_VALUE;

        // 11-Mar-2023, tatu: Really crude implementation, but it is not
        //    expected this method gets often used. Feel free to send a PR
        //    for more optimal handling if you got an itch. :)
        final char[] buf = new char[1000];
        StringBuilder sb = new StringBuilder(1000);
        while (toRead > 0) {
            int toReadNow = Math.min(toRead, buf.length);
            int numRead;

            try {
                numRead = reader.read(buf, 0, toReadNow);
            } catch (IOException e) {
                throw _wrapIOFailure(e);
            }
            if (numRead <= 0) {
                break;
            }
            sb.append(buf, 0, numRead);
            toRead -= numRead;
        }
        if (toRead > 0 && len >= 0) {
            _reportError("Was not able to read enough from reader");
        }
        _appendValue(JsonToken.VALUE_STRING, sb.toString());
        return this;
    }

    @Override
    public JsonGenerator writeRawUTF8String(byte[] text, int offset, int length) {
        // could add support for buffering if we really want it...
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeUTF8String(byte[] text, int offset, int length) {
        // could add support for buffering if we really want it...
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRaw(String text) {
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRaw(String text, int offset, int len) {
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRaw(SerializableString text) {
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRaw(char[] text, int offset, int len) {
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRaw(char c) {
        return _reportUnsupportedOperation();
    }

    @Override
    public JsonGenerator writeRawValue(String text) {
        _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, new RawValue(text));
        return this;
    }

    @Override
    public JsonGenerator writeRawValue(String text, int offset, int len) {
        if (offset > 0 || len != text.length()) {
            text = text.substring(offset, offset+len);
        }
        _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, new RawValue(text));
        return this;
    }

    @Override
    public JsonGenerator writeRawValue(char[] text, int offset, int len) {
        _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, new String(text, offset, len));
        return this;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: write methods, primitive types
    /**********************************************************************
     */

    @Override
    public JsonGenerator writeNumber(short i) {
        _appendValue(JsonToken.VALUE_NUMBER_INT, Short.valueOf(i));
        return this;
    }

    @Override
    public JsonGenerator writeNumber(int i) {
        _appendValue(JsonToken.VALUE_NUMBER_INT, Integer.valueOf(i));
        return this;
    }

    @Override
    public JsonGenerator writeNumber(long l) {
        _appendValue(JsonToken.VALUE_NUMBER_INT, Long.valueOf(l));
        return this;
    }

    @Override
    public JsonGenerator writeNumber(double d) {
        _appendValue(JsonToken.VALUE_NUMBER_FLOAT, Double.valueOf(d));
        return this;
    }

    @Override
    public JsonGenerator writeNumber(float f) {
        _appendValue(JsonToken.VALUE_NUMBER_FLOAT, Float.valueOf(f));
        return this;
    }

    @Override
    public JsonGenerator writeNumber(BigDecimal dec) {
        if (dec == null) {
            writeNull();
        } else {
            _appendValue(JsonToken.VALUE_NUMBER_FLOAT, dec);
        }
        return this;
    }

    @Override
    public JsonGenerator writeNumber(BigInteger v) {
        if (v == null) {
            writeNull();
        } else {
            _appendValue(JsonToken.VALUE_NUMBER_INT, v);
        }
        return this;
    }

    @Override
    public JsonGenerator writeNumber(String encodedValue) {
        /* 03-Dec-2010, tatu: related to [JACKSON-423], should try to keep as numeric
         *   identity as long as possible
         */
        _appendValue(JsonToken.VALUE_NUMBER_FLOAT, encodedValue);
        return this;
    }

    /**
     * Write method that can be used for custom numeric types that can
     * not be (easily?) converted to "standard" Java number types.
     * Because numbers are not surrounded by double quotes, regular
     * {@link #writeString} method cannot be used; nor
     * {@link #writeRaw} because that does not properly handle
     * value separators needed in Array or Object contexts.
     *
     * @param encodedValue Textual (possibly formatted) number representation to write
     * @param isInteger Whether value should be considered an integer
     *
     * @throws IOException if there is either an underlying I/O problem or encoding
     *    issue at format layer
     * @since 2.18
     */
    public void writeNumber(String encodedValue, boolean isInteger) throws IOException {
        _appendValue(
            isInteger ? JsonToken.VALUE_NUMBER_INT : JsonToken.VALUE_NUMBER_FLOAT,
            encodedValue);
    }

    private void writeLazyInteger(Object encodedValue) {
        _appendValue(JsonToken.VALUE_NUMBER_INT, encodedValue);
    }

    private void writeLazyDecimal(Object encodedValue) {
        _appendValue(JsonToken.VALUE_NUMBER_FLOAT, encodedValue);
    }

    @Override
    public JsonGenerator writeBoolean(boolean state) {
        _appendValue(state ? JsonToken.VALUE_TRUE : JsonToken.VALUE_FALSE);
        return this;
    }

    @Override
    public JsonGenerator writeNull() {
        _appendValue(JsonToken.VALUE_NULL);
        return this;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: write methods for POJOs/trees
    /**********************************************************************
     */

    @Override
    public JsonGenerator writePOJO(Object value)
    {
        if (value == null) {
            return writeNull();
        }
        final Class<?> raw = value.getClass();
        if (raw == byte[].class || (value instanceof RawValue)
                || (_objectWriteContext == null)) {
            _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, value);
            return this;
        }
        _objectWriteContext.writeValue(this, value);
        return this;
    }

    @Override
    public JsonGenerator writeTree(TreeNode node)
    {
        if (node == null) {
            return writeNull();
        }
        if (_objectWriteContext == null) {
            _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, node);
            return this;
        }
        _objectWriteContext.writeTree(this, node);
        return this;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation; binary
    /**********************************************************************
     */

    @Override
    public JsonGenerator writeBinary(Base64Variant b64variant, byte[] data, int offset, int len)
    {
        // 12-Jan-2021, tatu: Should we try to preserve the variant? Depends a
        //   lot on whether this during read (no need to retain probably) or
        //   write (probably important)
        // [databind#6655]: check bounds like other generators (`copyOfRange()` would
        //   silently pad with zeroes)
        if (data == null) {
            _reportArgumentError("Invalid `byte[]` argument: `null`");
        }
        final int dataLen = data.length;
        if ((offset < 0) || (len < 0) || (offset > dataLen - len)) {
            _reportArgumentError(String.format(
                    "Invalid 'offset' (%d) and/or 'len' (%d) arguments for `byte[]` of length %d",
                    offset, len, dataLen));
        }
        byte[] copy = Arrays.copyOfRange(data, offset, offset + len);
        return writePOJO(copy);
    }

    /**
     * Although we could support this method, it does not necessarily make
     * sense: we cannot make good use of streaming because buffer must
     * hold all the data. Because of this, currently this will simply
     * throw {@link UnsupportedOperationException}
     */
    @Override
    public int writeBinary(Base64Variant b64variant, InputStream data, int dataLength) {
        throw new UnsupportedOperationException();
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation: native ids
    /**********************************************************************
     */

    @Override
    public boolean canWriteTypeId() {
        return _hasNativeTypeIds;
    }

    @Override
    public boolean canWriteObjectId() {
        return _hasNativeObjectIds;
    }

    @Override
    public JsonGenerator writeTypeId(Object id) {
        _typeId = id;
        _hasNativeId = true;
        return this;
    }

    @Override
    public JsonGenerator writeObjectId(Object id) {
        _objectId = id;
        _hasNativeId = true;
        return this;
    }

    @Override
    public JsonGenerator writeEmbeddedObject(Object object) {
        _appendValue(JsonToken.VALUE_EMBEDDED_OBJECT, object);
        return this;
    }

    /*
    /**********************************************************************
    /* JsonGenerator implementation; pass-through copy
    /**********************************************************************
     */

    @Override
    public void copyCurrentEvent(JsonParser p)
    {
        if (_mayHaveNativeIds) {
            _checkNativeIds(p);
        }
        switch (p.currentToken()) {
        case START_OBJECT:
            writeStartObject();
            break;
        case END_OBJECT:
            writeEndObject();
            break;
        case START_ARRAY:
            writeStartArray();
            break;
        case END_ARRAY:
            writeEndArray();
            break;
        case PROPERTY_NAME:
            writeName(p.currentName());
            break;
        case VALUE_STRING:
            if (p.hasStringCharacters()) {
                writeString(p.getStringCharacters(), p.getStringOffset(), p.getStringLength());
            } else {
                writeString(p.getString());
            }
            break;
        case VALUE_NUMBER_INT:
            switch (p.getNumberType()) {
            case INT:
                writeNumber(p.getIntValue());
                break;
            case BIG_INTEGER:
                writeLazyInteger(p.getNumberValueDeferred());
                break;
            default:
                writeNumber(p.getLongValue());
            }
            break;
        case VALUE_NUMBER_FLOAT:
            writeLazyDecimal(p.getNumberValueDeferred());
            break;
        case VALUE_TRUE:
            writeBoolean(true);
            break;
        case VALUE_FALSE:
            writeBoolean(false);
            break;
        case VALUE_NULL:
            writeNull();
            break;
        case VALUE_EMBEDDED_OBJECT:
            writePOJO(p.getEmbeddedObject());
            break;
        default:
            throw new RuntimeException("Internal error: unexpected token: "+p.currentToken());
        }
    }

    @Override
    public void copyCurrentStructure(JsonParser p)
    {
        JsonToken t = p.currentToken();

        // Let's handle property name separately first
        if (t == JsonToken.PROPERTY_NAME) {
            if (_mayHaveNativeIds) {
                _checkNativeIds(p);
            }
            writeName(p.currentName());
            t = p.nextToken();
            // fall-through to copy the associated value
        }
        // 13-Dec-2023, tatu: For some unexpected EOF cases we may end up here, so:
        // (including input ending right after property name)
        if (t == null) {
            throw new UnexpectedEndOfInputException(p, null, "Unexpected end-of-input");
        }

        // We'll do minor handling here to separate structured, scalar values,
        // then delegate appropriately.
        // Plus also deal with oddity of "dangling" END_OBJECT/END_ARRAY
        switch (t) {
        case START_ARRAY:
            if (_copyStructureAsReference(p)) {
                break;
            }
            if (_mayHaveNativeIds) {
                _checkNativeIds(p);
            }
            writeStartArray();
            _copyBufferContents(p);
            break;
        case START_OBJECT:
            if (_copyStructureAsReference(p)) {
                break;
            }
            if (_mayHaveNativeIds) {
                _checkNativeIds(p);
            }
            writeStartObject();
            _copyBufferContents(p);
            break;
        case END_ARRAY:
            writeEndArray();
            break;
        case END_OBJECT:
            writeEndObject();
            break;
        default: // others are simple:
            _copyBufferValue(p, t);
        }
    }

    /**
     * Helper method called when copying a structured value (Object or Array)
     * from given parser: if the parser reads contents of another
     * {@link TokenBuffer}, will not copy tokens but instead append a reference
     * to the range of the source buffer that contains the value, and advance
     * the source parser past the value (as if contents had been copied).
     *<p>
     * This avoids repeated copying of content when buffered content is re-buffered
     * (for example with nested polymorphic values), which would otherwise result
     * in {@code O(size * depth)} memory usage. Note that the value is still scanned
     * (to find its end), so CPU cost remains {@code O(size * depth)}, but with
     * a much lower constant than copying.
     *
     * @return {@code true} if a reference was appended (and parser advanced);
     *    {@code false} if not (in which case nothing was changed)
     *
     * @since 3.1.10
     */
    private boolean _copyStructureAsReference(JsonParser p)
    {
        // Sub-classes may override write methods (to filter, transform content),
        // and must see all tokens: so only plain TokenBuffers can use references
        if (!_allowSourceReferences || (getClass() != TokenBuffer.class)
                || !Segment.RANGES_SUPPORTED) {
            return false;
        }
        final Parser src = _bufferParserFor(p);
        if (src == null) {
            return false;
        }
        // Native ids are read directly from the source buffer, so handling must match
        if ((src._hasNativeTypeIds != _hasNativeTypeIds)
                || (src._hasNativeObjectIds != _hasNativeObjectIds)
                // and pending (explicitly written) ids could not be attached to the value
                || (_hasNativeId && !_mayHaveNativeIds)) {
            return false;
        }
        // Embedded POJOs would be converted by `writePOJO()` when copying (if we
        // have a write context), so cannot reference those
        final BufferedRange range = src._skipStructureAsRange(_objectWriteContext != null);
        if (range == null) {
            return false;
        }
        // Same net effect on write context as writeStartXxx() + writeEndXxx()
        _tokenWriteContext.writeValue();
        _appendRange(range);
        if (_mayHaveNativeIds) {
            // ids of the value itself are retained in the source buffer; ensure that
            // pending ids are not attached to anything appended after the value
            _typeId = null;
            _objectId = null;
            _hasNativeId = false;
        }
        return true;
    }

    /**
     * Helper method for finding the {@link Parser} that reads contents of
     * a {@link TokenBuffer}, either directly or as the currently active
     * parser of a {@link JsonParserSequence}, if any.
     */
    private static Parser _bufferParserFor(JsonParser p)
    {
        while (true) {
            if (p instanceof Parser) {
                Parser bp = (Parser) p;
                return (bp._closed || (bp._segment == null)) ? null : bp;
            }
            // Only plain sequences: they do not modify contents of delegates
            // (unlike, say, filtering delegates)
            if ((p == null) || (p.getClass() != JsonParserSequence.class)) {
                return null;
            }
            p = ((JsonParserSequence) p).delegate();
        }
    }

    protected void _copyBufferContents(JsonParser p)
    {
        int depth = 1;
        JsonToken t;

        while ((t = p.nextToken()) != null) {
            switch (t) {
            case PROPERTY_NAME:
                if (_mayHaveNativeIds) {
                    _checkNativeIds(p);
                }
                writeName(p.currentName());
                break;

            case START_ARRAY:
                if (_mayHaveNativeIds) {
                    _checkNativeIds(p);
                }
                writeStartArray();
                ++depth;
                break;

            case START_OBJECT:
                if (_mayHaveNativeIds) {
                    _checkNativeIds(p);
                }
                writeStartObject();
                ++depth;
                break;

            case END_ARRAY:
                writeEndArray();
                if (--depth == 0) {
                    return;
                }
                break;
            case END_OBJECT:
                writeEndObject();
                if (--depth == 0) {
                    return;
                }
                break;

            default:
                _copyBufferValue(p, t);
            }
        }
    }

    // NOTE: Copied from earlier `copyCurrentEvent()`
    private void _copyBufferValue(JsonParser p, JsonToken t)
    {
        if (_mayHaveNativeIds) {
            _checkNativeIds(p);
        }
        switch (t) {
        case VALUE_STRING:
            if (p.hasStringCharacters()) {
                writeString(p.getStringCharacters(), p.getStringOffset(), p.getStringLength());
            } else {
                writeString(p.getString());
            }
            break;
        case VALUE_NUMBER_INT:
            switch (p.getNumberType()) {
            case INT:
                writeNumber(p.getIntValue());
                break;
            case BIG_INTEGER:
                writeLazyInteger(p.getNumberValueDeferred());
                break;
            default:
                writeNumber(p.getLongValue());
            }
            break;
        case VALUE_NUMBER_FLOAT:
            writeLazyDecimal(p.getNumberValueDeferred());
            break;
        case VALUE_TRUE:
            writeBoolean(true);
            break;
        case VALUE_FALSE:
            writeBoolean(false);
            break;
        case VALUE_NULL:
            writeNull();
            break;
        case VALUE_EMBEDDED_OBJECT:
            writePOJO(p.getEmbeddedObject());
            break;
        default:
            throw new RuntimeException("Internal error: unexpected token: "+t);
        }
    }

    private final void _checkNativeIds(JsonParser p)
    {
        if ((_typeId = p.getTypeId()) != null) {
            _hasNativeId = true;
        }
        if ((_objectId = p.getObjectId()) != null) {
            _hasNativeId = true;
        }
    }

    /*
    /**********************************************************************
    /* Internal methods
    /**********************************************************************
     */

    /**
     * Method used for appending token known to represent a "simple" scalar
     * value where token is the only information
     */
    protected final void _appendValue(JsonToken type)
    {
         _tokenWriteContext.writeValue();
        Segment next;
        if (_hasNativeId) {
            next = _last.append(_appendAt, type, _objectId, _typeId);
        } else {
            next = _last.append(_appendAt, type);
        }
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1; // since we added first at 0
        }
    }

    /**
     * Method used for appending token known to represent a scalar value
     * where there is additional content (text, number) beyond type token
     */
    protected final void _appendValue(JsonToken type, Object value)
    {
         _tokenWriteContext.writeValue();
        Segment next;
        if (_hasNativeId) {
            next = _last.append(_appendAt, type, value, _objectId, _typeId);
        } else {
            next = _last.append(_appendAt, type, value);
        }
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1;
        }
    }

    /*
     * Specialized method used for appending an Object property name, appending either
     * {@link String} or {@link SerializableString}.
     */
    protected final void _appendName(Object value)
    {
        // NOTE: do NOT clear _objectId / _typeId
        Segment next;
        if (_hasNativeId) {
            next =  _last.append(_appendAt, JsonToken.PROPERTY_NAME, value, _objectId, _typeId);
        } else {
            next = _last.append(_appendAt, JsonToken.PROPERTY_NAME, value);
        }
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1;
        }
    }

    /**
     * Specialized method used for appending a structural start Object/Array marker
     */
    protected final void _appendStartMarker(JsonToken type)
    {
        _tokenWriteContext.writeValue();

        Segment next;
        if (_hasNativeId) {
            next =_last.append(_appendAt, type, _objectId, _typeId);
        } else {
            next =  _last.append(_appendAt, type);
        }
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1; // since we added first at 0
        }
    }

    /**
     * Method used for appending a reference to a structured value stored in
     * another (or this) buffer.
     *
     * @since 3.1.10
     */
    private final void _appendRange(BufferedRange range)
    {
        Segment next = _last.appendRange(_appendAt, range);
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1;
        }
    }

    /**
     * Specialized method used for appending a structural end Object/Array marker
     */
    protected final void _appendEndMarker(JsonToken type)
    {
        // NOTE: type/object id not relevant
        Segment next = _last.append(_appendAt, type);
        if (next == null) {
            ++_appendAt;
        } else {
            _last = next;
            _appendAt = 1;
        }

        // but then we need to update context. One twist: do allow unbalanced content;
        // for that need to check that we will retain "root context"
        SimpleStreamWriteContext c = _tokenWriteContext.getParent();
        if (c != null) {
            _tokenWriteContext = c;
        }
    }

    @Override
    protected <T> T _reportUnsupportedOperation() {
        throw new UnsupportedOperationException("Called operation not supported for TokenBuffer");
    }

    /*
    /**********************************************************************
    /* Supporting classes
    /**********************************************************************
     */

    protected final static class Parser
        extends ParserMinimalBase
    {
        /*
        /******************************************************************
        /* Configuration
        /******************************************************************
         */

        protected final TokenBuffer _source;

        protected final boolean _hasNativeTypeIds;

        protected final boolean _hasNativeObjectIds;

        protected final boolean _hasNativeIds;

        // @since 3.1.1
        protected final boolean _forceBigDecimal;

        /*
        /******************************************************************
        /* Parsing state
        /******************************************************************
         */

        /**
         * Currently active segment
         */
        protected Segment _segment;

        /**
         * Pointer to current token within current segment
         */
        protected int _segmentPtr;

        /**
         * Information about parser context, context in which
         * the next token is to be parsed (root, array, object).
         */
        protected TokenBufferReadContext _parsingContext;

        protected boolean _closed;

        protected transient ByteArrayBuilder _byteBuilder;

        protected TokenStreamLocation _location = null;

        /**
         * If currently reading contents of a referenced range (see
         * {@link BufferedRange}), information on where the range ends and
         * where to continue after it; {@code null} otherwise.
         *
         * @since 3.1.10
         */
        private RangeFrame _rangeFrame;

        /*
        /******************************************************************
        /* Construction, init
        /******************************************************************
         */

        public Parser(ObjectReadContext readCtxt, TokenBuffer source,
                Segment firstSeg, boolean hasNativeTypeIds, boolean hasNativeObjectIds,
                TokenStreamContext parentContext,
                StreamReadConstraints streamReadConstraints)
        {
            // 25-Jun-2022, tatu: This should pass stream read features as
            //    per [databind#3528]) but for now at very least should get
            //    sane defaults
            super(readCtxt, streamReadConstraints);
            _source = source;
            _segment = firstSeg;
            _segmentPtr = -1; // not yet read
            _parsingContext = TokenBufferReadContext.createRootContext(parentContext);
            _hasNativeTypeIds = hasNativeTypeIds;
            _hasNativeObjectIds = hasNativeObjectIds;
            _hasNativeIds = (hasNativeTypeIds || hasNativeObjectIds);
            _forceBigDecimal = _source._forceBigDecimal;
        }

        public void setLocation(TokenStreamLocation l) {
            _location = l;
        }

        /*
        /**********************************************************
        /* Public API, config access, capability introspection
        /**********************************************************
         */

        @Override
        public Version version() {
            return tools.jackson.databind.cfg.PackageVersion.VERSION;
        }

        // 20-May-2020, tatu: This may or may not be enough -- ideally access is
        //    via `DeserializationContext`, not parser, but if latter is needed
        //    then we'll need to pass this from parser contents if which were
        //    buffered.
        @Override
        public JacksonFeatureSet<StreamReadCapability> streamReadCapabilities() {
            return DEFAULT_READ_CAPABILITIES;
        }

        @Override
        public TokenBuffer streamReadInputSource() {
            return _source;
        }

        /*
        /******************************************************************
        /* Extended API beyond JsonParser
        /******************************************************************
         */

        public JsonToken peekNextToken()
        {
            // closed? nothing more to peek, either
            if (_closed || (_segment == null)) return null;
            // Simplest to advance (following references), then restore state
            final Segment seg = _segment;
            final int ptr = _segmentPtr;
            final RangeFrame frame = _rangeFrame;
            JsonToken t = _advance() ? _segment.type(_segmentPtr) : null;
            _segment = seg;
            _segmentPtr = ptr;
            _rangeFrame = frame;
            return t;
        }

        /**
         * Helper method for advancing to the next token position, following
         * references to buffered ranges as necessary: when entering a range,
         * continues from its first token (which is never a reference itself).
         *
         * @return {@code true} if advanced to the next position;
         *    {@code false} if no more segments
         *
         * @since 3.1.10
         */
        private boolean _advance()
        {
            // At the end of referenced range(s)? Continue after reference
            while (_atEndOfRange()) {
                _segment = _rangeFrame.returnSegment;
                _segmentPtr = _rangeFrame.returnIndex;
                _rangeFrame = _rangeFrame.parent;
            }
            if (++_segmentPtr >= Segment.TOKENS_PER_SEGMENT) {
                _segmentPtr = 0;
                _segment = _segment.next();
                if (_segment == null) {
                    return false;
                }
            }
            if (_segment._hasRanges && (_segment.rawType(_segmentPtr) == Segment.RAW_TYPE_RANGE)) {
                BufferedRange range = (BufferedRange) _segment.get(_segmentPtr);
                _rangeFrame = new RangeFrame(_segment, _segmentPtr, range, _rangeFrame);
                _segment = range.startSegment;
                _segmentPtr = range.startIndex;
            }
            return true;
        }

        /**
         * Method called (by {@link TokenBuffer#copyCurrentStructure}) when parser
         * points to a {@code START_OBJECT} or {@code START_ARRAY}: if the whole
         * structured value is contained in the currently active buffer
         * (or referenced range), will construct a {@link BufferedRange} for it and
         * advance parser to point to the matching end marker (same as
         * {@link #skipChildren()} would).
         * Otherwise will return {@code null} without changing state of parser.
         *<p>
         * NOTE: references to ranges within value are not followed, as they
         * are always complete values (and record whether they contain
         * embedded POJOs).
         *
         * @param hasWriteContext Whether the destination buffer has an {@link ObjectWriteContext}:
         *    if so, embedded POJOs would be serialized (by {@link TokenBuffer#writePOJO})
         *    when copying, so value containing them cannot be referenced
         *
         * @since 3.1.10
         */
        BufferedRange _skipStructureAsRange(boolean hasWriteContext)
        {
            final JsonToken startToken = _currToken;
            if ((startToken != JsonToken.START_OBJECT) && (startToken != JsonToken.START_ARRAY)) {
                return null;
            }
            final Segment startSeg = _segment;
            final int startPtr = _segmentPtr;
            // sanity check: must be pointing to the token itself
            if ((startPtr < 0) || (startSeg.type(startPtr) != startToken)) {
                return null;
            }
            final RangeFrame frame = _rangeFrame;
            Segment seg = startSeg;
            int ptr = startPtr;
            int depth = 1;
            boolean hasPojos = false;

            while (true) {
                // Must not go past end of the referenced range we are in
                if ((frame != null) && frame.range.endsAt(seg, ptr)) {
                    return null;
                }
                if (++ptr >= Segment.TOKENS_PER_SEGMENT) {
                    ptr = 0;
                    seg = seg.next();
                    // Fast-forward over full segments that need no closer look
                    // (but never past end of the referenced range we are in)
                    while ((seg != null) && ((frame == null) || (seg != frame.range.endSegment))) {
                        final int newDepth = seg.depthAfterSkip(depth);
                        if (newDepth == 0) {
                            break;
                        }
                        depth = newDepth;
                        seg = seg.next();
                    }
                    if (seg == null) {
                        return null;
                    }
                }
                final int raw = seg.rawType(ptr);
                if ((raw == Segment.RAW_TYPE_START_OBJECT) || (raw == Segment.RAW_TYPE_START_ARRAY)) {
                    ++depth;
                } else if ((raw == Segment.RAW_TYPE_END_OBJECT) || (raw == Segment.RAW_TYPE_END_ARRAY)) {
                    if (--depth == 0) {
                        break;
                    }
                } else if (raw == 0) { // end of content (unbalanced)
                    return null;
                } else if (raw == Segment.RAW_TYPE_EMBEDDED_OBJECT) {
                    // Copying via `writePOJO()` would change these: null into
                    // VALUE_NULL, POJOs (other than byte[], RawValue) into tokens
                    // if destination has write context; must copy instead
                    final Object ob = seg.get(ptr);
                    if (ob == null) {
                        return null;
                    }
                    if (!(ob instanceof byte[]) && !(ob instanceof RawValue)) {
                        if (hasWriteContext) {
                            return null;
                        }
                        hasPojos = true;
                    }
                } else if (raw == Segment.RAW_TYPE_RANGE) {
                    // Nested range: complete value, but may contain POJOs (if
                    // created by buffer without write context)
                    if (((BufferedRange) seg.get(ptr)).hasPojos) {
                        if (hasWriteContext) {
                            return null;
                        }
                        hasPojos = true;
                    }
                }
                // all others are scalar values
            }
            // Found it: update state as if we had iterated to the end marker
            _segment = seg;
            _segmentPtr = ptr;
            _updateToken(seg.type(ptr));
            _parsingContext = _parsingContext.parentOrCopy();
            return new BufferedRange(startSeg, startPtr, seg, ptr, hasPojos);
        }

        /*
        /******************************************************************
        /* Closing, related
        /******************************************************************
         */

        @Override
        public void close() {
            _closed = true;
        }

        @Override
        protected void _closeInput() throws IOException { }

        @Override
        protected void _releaseBuffers() { }

        /*
        /******************************************************************
        /* Public API, traversal
        /******************************************************************
         */

        @Override
        public JsonToken nextToken()
        {
            // If we are closed, nothing more to do
            if (_closed || (_segment == null)) {
                _updateTokenToNull();
                return null;
            }

            // Ok, then: any more tokens?
            // Fast path: next token within the same segment, no references to ranges
            // involved; otherwise let `_advance()` handle it.
            // NOTE: kept minimal on purpose so that this method stays small
            // enough to be inlined by JIT.
            if ((_rangeFrame == null) && !_segment._hasRanges
                    && (_segmentPtr < Segment.TOKENS_PER_SEGMENT - 1)) {
                ++_segmentPtr;
            } else if (!_advance()) {
                _updateTokenToNull();
                return null;
            }
            _updateToken(_segment.type(_segmentPtr));
            // Property name? Need to update context
            if (_currToken == JsonToken.PROPERTY_NAME) {
                Object ob = _currentObject();
                String name = (ob instanceof String string) ? string : ob.toString();
                _parsingContext.setCurrentName(name);
            } else if (_currToken == JsonToken.START_OBJECT) {
                _parsingContext = _parsingContext.createChildObjectContext();
            } else if (_currToken == JsonToken.START_ARRAY) {
                _parsingContext = _parsingContext.createChildArrayContext();
            } else if (_currToken == JsonToken.END_OBJECT
                    || _currToken == JsonToken.END_ARRAY) {
                // Closing JSON Object/Array? Close matching context
                _parsingContext = _parsingContext.parentOrCopy();
            } else {
                _parsingContext.updateForValue();
            }
            return _currToken;
        }

        @Override
        public String nextName()
        {
            // inlined common case from nextToken()
            if (_closed || (_segment == null)) {
                return null;
            }

            int ptr = _segmentPtr+1;
            if ((ptr < Segment.TOKENS_PER_SEGMENT) && (_segment.type(ptr) == JsonToken.PROPERTY_NAME)
                    // must not read past end of a referenced range
                    && !_atEndOfRange()) {
                _segmentPtr = ptr;
                _updateToken(JsonToken.PROPERTY_NAME);
                Object ob = _segment.get(ptr); // inlined _currentObject();
                String name = (ob instanceof String string) ? string : ob.toString();
                _parsingContext.setCurrentName(name);
                return name;
            }
            return (nextToken() == JsonToken.PROPERTY_NAME) ? currentName() : null;
        }

        // NOTE: since we know there's no native matching just use simpler way:
        @Override // since 3.0
        public int nextNameMatch(PropertyNameMatcher matcher) {
            String str = nextName();
            if (str != null) {
                // 15-Nov-2017, tatu: Cannot assume name given is intern()ed
                return matcher.matchName(str);
            }
            if (hasToken(JsonToken.END_OBJECT)) {
                return PropertyNameMatcher.MATCH_END_OBJECT;
            }
            return PropertyNameMatcher.MATCH_ODD_TOKEN;
        }

        @Override
        public boolean isClosed() { return _closed; }

        /*
        /******************************************************************
        /* Public API, token accessors
        /******************************************************************
         */

        @Override public TokenStreamContext streamReadContext() { return _parsingContext; }
        @Override public void assignCurrentValue(Object v) { _parsingContext.assignCurrentValue(v); }
        @Override public Object currentValue() { return _parsingContext.currentValue(); }

        @Override
        public TokenStreamLocation currentTokenLocation() { return currentLocation(); }

        @Override
        public TokenStreamLocation currentLocation() {
            return (_location == null) ? TokenStreamLocation.NA : _location;
        }

        @Override
        public String currentName() {
            // 25-Jun-2015, tatu: as per [databind#838], needs to be same as ParserBase
            if (_currToken == JsonToken.START_OBJECT || _currToken == JsonToken.START_ARRAY) {
                TokenStreamContext parent = _parsingContext.getParent();
                return parent.currentName();
            }
            return _parsingContext.currentName();
        }

        /*
        /******************************************************************
        /* Public API, access to token information, text
        /******************************************************************
         */

        @Override
        public String getString()
        {
            // common cases first:
            if (_currToken == JsonToken.VALUE_STRING
                    || _currToken == JsonToken.PROPERTY_NAME) {
                Object ob = _currentObject();
                if (ob instanceof String string) {
                    return string;
                }
                return ClassUtil.nullOrToString(ob);
            }
            if (_currToken == null) {
                return null;
            }
            switch (_currToken) {
            case VALUE_NUMBER_INT:
            case VALUE_NUMBER_FLOAT:
                return ClassUtil.nullOrToString(_currentObject());
            default:
            	return _currToken.asString();
            }
        }

        @Override
        public char[] getStringCharacters() {
            String str = getString();
            return (str == null) ? null : str.toCharArray();
        }

        @Override
        public int getStringLength() {
            String str = getString();
            return (str == null) ? 0 : str.length();
        }

        @Override
        public int getStringOffset() { return 0; }

        @Override
        public boolean hasStringCharacters() {
            // We never have raw buffer available, so:
            return false;
        }

        /*
        /******************************************************************
        /* Public API, access to token information, numeric
        /******************************************************************
         */

        @Override
        public boolean isNaN() {
            // can only occur for floating-point numbers
            if (_currToken == JsonToken.VALUE_NUMBER_FLOAT) {
                Object value = _currentObject();
                if (value instanceof Double d) {
                    return NumberOutput.notFinite(d);
                }
                if (value instanceof Float f) {
                    return NumberOutput.notFinite(f);
                }
            }
            return false;
        }

        @Override
        public BigInteger getBigIntegerValue()
        {
            Number n = _numberValue(NR_BIGINT, true);
            if (n instanceof BigInteger bi) {
                return bi;
            } else if (n instanceof BigDecimal bd) {
                streamReadConstraints().validateBigIntegerScale(bd.scale());
                return bd.toBigInteger();
            } else if ((n instanceof Double) || (n instanceof Float)) {
                double d = n.doubleValue();
                if (!Double.isFinite(d)) {
                    throw _constructInputCoercion(
                            "Non-finite value cannot be converted to `BigInteger`",
                            currentToken(), BigInteger.class);
                }
                BigDecimal bd = BigDecimal.valueOf(d);
                streamReadConstraints().validateBigIntegerScale(bd.scale());
                return bd.toBigInteger();
            }
            // int/long/short/byte
            return BigInteger.valueOf(n.longValue());
        }

        @Override
        public BigDecimal getDecimalValue()
        {
            Number n = _numberValue(NR_BIGDECIMAL, true);
            if (n instanceof BigDecimal bd) {
                _validateScaleIfDeferred(bd);
                return bd;
            } else if (n instanceof Integer) {
                return BigDecimal.valueOf(n.intValue());
            } else if (n instanceof Long) {
                return BigDecimal.valueOf(n.longValue());
            } else if (n instanceof BigInteger bi) {
                return new BigDecimal(bi);
            } else if (_smallerThanInt(n)) {
                return BigDecimal.valueOf(n.longValue());
            }
            // float or double
            double d = n.doubleValue();
            if (!Double.isFinite(d)) {
                throw _constructInputCoercion(
                        "Non-finite value cannot be converted to `BigDecimal`",
                        currentToken(), BigDecimal.class);
            }
            return BigDecimal.valueOf(d);
        }

        @Override
        public double getDoubleValue() {
            return _numberValue(NR_DOUBLE, false).doubleValue();
        }

        @Override
        public float getFloatValue() {
            return _numberValue(NR_FLOAT, false).floatValue();
        }

        @Override
        public int getIntValue()
        {
            final Number n = _numberValue(NR_INT, false);
            if ((n instanceof Integer) || _smallerThanInt(n)) {
                return n.intValue();
            }
            return _convertNumberToInt(n);
        }

        @Override
        public long getLongValue() {
            final Number n = _numberValue(NR_LONG, false);
            if ((n instanceof Long) || _smallerThanLong(n)) {
                return n.longValue();
            }
            // 15-Dec-2026, tatu: [core#1925] Deferred value that fits may be rounded up to
            //   2^63 as `double`: need to check exact value
            if ((n instanceof Double d) && (d == TWO_POW_63_D)
                    && (_currentObject() instanceof String)) {
                Number exact = n;
                try {
                    exact = _numberValue(NR_BIGDECIMAL, true);
                } catch (NumberFormatException e) {
                    // No exact value available from text: use `double`, out of range
                }
                return _convertNumberToLong(exact);
            }
            return _convertNumberToLong(n);
        }

        @Override
        public NumberType getNumberType()
        {
            // 2021-01-12, tatu: Avoid throwing exception by not calling accessor
            if (_currToken == null) {
                return null;
            }
            final Object value = _currentObject();
            if (value instanceof Number n) {
                if (n instanceof Integer) return NumberType.INT;
                if (n instanceof Long) return NumberType.LONG;
                if (n instanceof Double) return NumberType.DOUBLE;
                if (n instanceof BigDecimal) return NumberType.BIG_DECIMAL;
                if (n instanceof BigInteger) return NumberType.BIG_INTEGER;
                if (n instanceof Float) return NumberType.FLOAT;
                if (n instanceof Short) return NumberType.INT;       // should be SHORT
            } else if (value instanceof String) {
                // Deferred number stored as String: report default type that
                // _numberValue() would produce (without preferBigNumbers).
                // For integers, only big values are deferred (see _copyBufferValue)
                // so BIG_INTEGER is appropriate; for floats, default parsing
                // produces Double (not BigDecimal) -- see [databind#3524]
                // But: [databind#5786] must respect _forceBigDecimal setting
                if (_currToken == JsonToken.VALUE_NUMBER_FLOAT) {
                    return _forceBigDecimal
                            ? NumberType.BIG_DECIMAL : NumberType.DOUBLE;
                }
                return NumberType.BIG_INTEGER;
            }
            return null;
        }

        @Override
        public NumberTypeFP getNumberTypeFP()
        {
            if (_currToken == JsonToken.VALUE_NUMBER_FLOAT) {
                Object n = _currentObject();
                if (n instanceof Double) return NumberTypeFP.DOUBLE64;
                if (n instanceof BigDecimal) return NumberTypeFP.BIG_DECIMAL;
                if (n instanceof Float) return NumberTypeFP.FLOAT32;
                // 11-Feb-2026, tatu: If deferred, type specifically not known,
                //    caller to decide (unlike with `getNumberType()` that has
                //    no "unknown" option).
                // But: [databind#5786] must respect _forceBigDecimal setting
                if (n instanceof String) {
                    return _forceBigDecimal
                            ? NumberTypeFP.BIG_DECIMAL : NumberTypeFP.DOUBLE64;
                }
            }
            return NumberTypeFP.UNKNOWN;
        }

        @Override
        public final Number getNumberValue() {
            // [databind#5786]: respect _forceBigDecimal for deferred float values
            final Number n = _numberValue(-1, _forceBigDecimal);
            if (n instanceof BigDecimal bd) {
                _validateScaleIfDeferred(bd);
            }
            return n;
        }

        @Override
        public Object getNumberValueDeferred() {
            // Former "_checkIsNumber()"
            if (_currToken == null || !_currToken.isNumeric()) {
                throw _constructNotNumericType(_currToken, 0);
            }
            return _currentObject();
        }

        /**
         * Checks scale of {@link BigDecimal} to expose, if buffered as undecoded {@code String}
         * (original parser could not check it). Not done by {@link #_numberValue} since that
         * is also used for internal conversions, which should not fail due to scale.
         *
         * @since 3.4
         */
        private void _validateScaleIfDeferred(BigDecimal value) {
            // [databind#6488]
            if (_currentObject() instanceof String) {
                _validateBigDecimalScale(value);
            }
        }

        private Number _numberValue(final int targetNumType, final boolean preferBigNumbers) {
            // Former "_checkIsNumber()"
            if (_currToken == null || !_currToken.isNumeric()) {
                throw _constructNotNumericType(_currToken, targetNumType);
            }
            Object value = _currentObject();
            if (value instanceof Number nr) {
                return nr;
            }
            // Difficult to really support numbers-as-Strings; but let's try.
            // NOTE: no access to DeserializationConfig, unfortunately, so cannot
            // try to determine Double/BigDecimal preference...

            // 12-Jan-2021, tatu: Is this really needed, and for what? CSV, XML?
            if (value instanceof String str) {
                if (_currToken == JsonToken.VALUE_NUMBER_INT) {
                    final int len = str.length();
                    // 08-Dec-2023, tatu: Note -- deferred numbers' validity (wrt input token)
                    //    has been verified by underlying `JsonParser`: no need to check again
                    if (preferBigNumbers
                            // 01-Feb-2023, tatu: Not really accurate but we'll err on side
                            //   of not losing accuracy (should really check 19-char case,
                            //   or, with minus sign, 20-char)
                            || (len >= 19)) {
                        return NumberInput.parseBigInteger(str, isEnabled(StreamReadFeature.USE_FAST_BIG_NUMBER_PARSER));
                    }
                    // Otherwise things get trickier; here, too, we should use more accurate
                    // boundary checks
                    if (len >= 10) {
                        return NumberInput.parseLong(str);
                    }
                    return NumberInput.parseInt(str);
                }
                if (preferBigNumbers) {
                    BigDecimal dec = NumberInput.parseBigDecimal(str,
                            isEnabled(StreamReadFeature.USE_FAST_BIG_NUMBER_PARSER));
                    // 01-Feb-2023, tatu: This is... weird. Seen during tests, only
                    if (dec == null) {
                        throw new IllegalStateException("Internal error: failed to parse number '"+str+"'");
                    }
                    return dec;
                }
                return NumberInput.parseDouble(str, isEnabled(StreamReadFeature.USE_FAST_DOUBLE_PARSER));
            }
            throw new IllegalStateException("Internal error: entry should be a Number, but is of type "
                    +ClassUtil.classNameOf(value));
        }

        private final boolean _smallerThanInt(Number n) {
            return (n instanceof Short) || (n instanceof Byte);
        }

        private final boolean _smallerThanLong(Number n) {
            return (n instanceof Integer) || (n instanceof Short) || (n instanceof Byte);
        }

        // 02-Jan-2017, tatu: Modified from method(s) in `ParserBase`

        protected int _convertNumberToInt(Number n) throws InputCoercionException
        {
            if (n instanceof Long) {
                long l = n.longValue();
                int result = (int) l;
                if (((long) result) != l) {
                    _reportOverflowInt();
                }
                return result;
            }
            if (n instanceof BigInteger big) {
                if (BI_MIN_INT.compareTo(big) > 0
                        || BI_MAX_INT.compareTo(big) < 0) {
                    _reportOverflowInt();
                }
            } else if ((n instanceof Double) || (n instanceof Float)) {
                double d = n.doubleValue();
                // Need to check boundaries (also rejects NaN)
                if (!(d >= MIN_INT_D && d <= MAX_INT_D)) {
                    _reportOverflowInt();
                }
                return (int) d;
            } else if (n instanceof BigDecimal big) {
                if (BD_MIN_INT.compareTo(big) > 0
                    || BD_MAX_INT.compareTo(big) < 0) {
                    _reportOverflowInt();
                }
            } else {
                _throwInternal();
            }
            return n.intValue();
        }

        protected long _convertNumberToLong(Number n) throws InputCoercionException
        {
            if (n instanceof BigInteger big) {
                if (BI_MIN_LONG.compareTo(big) > 0
                        || BI_MAX_LONG.compareTo(big) < 0) {
                    _reportOverflowLong();
                }
            } else if ((n instanceof Double) || (n instanceof Float)) {
                double d = n.doubleValue();
                // Need to check boundaries (also rejects NaN)
                if (!(d >= MIN_LONG_D && d <= MAX_LONG_D)) {
                    _reportOverflowLong();
                }
                return (long) d;
            } else if (n instanceof BigDecimal big) {
                if (BD_MIN_LONG.compareTo(big) > 0
                    || BD_MAX_LONG.compareTo(big) < 0) {
                    _reportOverflowLong();
                }
            } else {
                _throwInternal();
            }
            return n.longValue();
        }

        /*
        /******************************************************************
        /* Public API, access to token information, other
        /******************************************************************
         */

        @Override
        public Object getEmbeddedObject()
        {
            if (_currToken == JsonToken.VALUE_EMBEDDED_OBJECT) {
                return _currentObject();
            }
            return null;
        }

        @Override
        @SuppressWarnings("resource")
        public byte[] getBinaryValue(Base64Variant b64variant) throws JacksonException
        {
            // First: maybe we some special types?
            if (_currToken == JsonToken.VALUE_EMBEDDED_OBJECT) {
                // Embedded byte array would work nicely...
                Object ob = _currentObject();
                if (ob instanceof byte[] byteArray) {
                    return byteArray;
                }
                // fall through to error case
            }
            if (_currToken != JsonToken.VALUE_STRING) {
                throw _constructReadException("Current token ("+_currToken+") not VALUE_STRING (or VALUE_EMBEDDED_OBJECT with byte[]), cannot access as binary");
            }
            final String str = getString();
            if (str == null) {
                return null;
            }
            ByteArrayBuilder builder = _byteBuilder;
            if (builder == null) {
                _byteBuilder = builder = new ByteArrayBuilder(100);
            } else {
                _byteBuilder.reset();
            }
            _decodeBase64(str, builder, b64variant);
            return builder.toByteArray();
        }

        @Override
        public int readBinaryValue(Base64Variant b64variant, OutputStream out)
            throws JacksonException
        {
            byte[] data = getBinaryValue(b64variant);
            if (data != null) {
                try {
                    out.write(data, 0, data.length);
                } catch (IOException e) {
                    throw _wrapIOFailure(e);
                }
                return data.length;
            }
            return 0;
        }

        /*
        /******************************************************************
        /* Public API, native ids
        /******************************************************************
         */

        @Override
        public boolean canReadObjectId() {
            return _hasNativeObjectIds;
        }

        @Override
        public boolean canReadTypeId() {
            return _hasNativeTypeIds;
        }

        @Override
        public Object getTypeId() {
            return _segment.findTypeId(_segmentPtr);
        }

        @Override
        public Object getObjectId() {
            return _segment.findObjectId(_segmentPtr);
        }

        /*
        /******************************************************************
        /* Internal methods
        /******************************************************************
         */

        protected final Object _currentObject() {
            return _segment.get(_segmentPtr);
        }

        private boolean _atEndOfRange() {
            return (_rangeFrame != null) && _rangeFrame.range.endsAt(_segment, _segmentPtr);
        }

        @Override
        protected void _handleEOF() {
            _throwInternal();
        }
    }

    /**
     * Individual segment of TokenBuffer that can store up to 16 tokens
     * (limited by 4 bits per token type marker requirement).
     * Current implementation uses fixed length array; could alternatively
     * use 16 distinct elements and switch statement (slightly more efficient
     * storage, slightly slower access)
     */
    protected final static class Segment
    {
        public final static int TOKENS_PER_SEGMENT = 16;

        // Raw type markers for structural tokens (same as ordinals of JsonToken)
        final static int RAW_TYPE_START_OBJECT = JsonToken.START_OBJECT.ordinal();
        final static int RAW_TYPE_END_OBJECT = JsonToken.END_OBJECT.ordinal();
        final static int RAW_TYPE_START_ARRAY = JsonToken.START_ARRAY.ordinal();
        final static int RAW_TYPE_END_ARRAY = JsonToken.END_ARRAY.ordinal();
        final static int RAW_TYPE_EMBEDDED_OBJECT = JsonToken.VALUE_EMBEDDED_OBJECT.ordinal();

        /**
         * Raw type marker for an entry that refers to a {@link BufferedRange}:
         * highest value that fits in 4 bits, above ordinals of all {@link JsonToken}s
         * (0 - 12 as of Jackson 3.1; see {@link #RANGES_SUPPORTED}).
         *
         * @since 3.1.10
         */
        final static int RAW_TYPE_RANGE = 15;

        /**
         * Whether {@link #RAW_TYPE_RANGE} is free to use, that is, above ordinals
         * of all {@link JsonToken}s: if not (were more tokens to be added), references
         * to ranges are not used at all, and content is always copied.
         *
         * @since 3.1.10
         */
        final static boolean RANGES_SUPPORTED = JsonToken.values().length <= RAW_TYPE_RANGE;

        /**
         * Static array used for fast conversion between token markers and
         * matching {@link JsonToken} instances
         */
        private final static JsonToken[] TOKEN_TYPES_BY_INDEX;
        static {
            // ... here we know that there are <= 15 values in JsonToken enum
            TOKEN_TYPES_BY_INDEX = new JsonToken[16];
            JsonToken[] t = JsonToken.values();
            // and reserve entry 0 for "not available"
            System.arraycopy(t, 1, TOKEN_TYPES_BY_INDEX, 1, Math.min(15, t.length - 1));
        }

        /**
         * Lookup table used by {@link #depthAfterSkip}, indexed by a byte of
         * {@link #_tokenTypes} (that is, raw types of 2 consecutive tokens).
         * Entries are negative for tokens that need closer look (end of content,
         * embedded values, references to ranges); otherwise lowest 2 bits contain
         * maximum decrease of nesting depth within those tokens (0 - 2), and
         * higher bits change of depth after them, plus 2 (0 - 4).
         *
         * @since 3.1.10
         */
        private final static int[] SKIP_INFO = new int[256];
        static {
            for (int b = 0; b < SKIP_INFO.length; ++b) {
                final int d0 = _depthChange(b & 0xF);
                final int d1 = _depthChange(b >> 4);
                if ((d0 == Integer.MIN_VALUE) || (d1 == Integer.MIN_VALUE)) {
                    SKIP_INFO[b] = -1;
                } else {
                    final int maxDecrease = -Math.min(0, Math.min(d0, d0 + d1));
                    SKIP_INFO[b] = ((d0 + d1 + 2) << 2) | maxDecrease;
                }
            }
        }

        // Change of nesting depth by token with given raw type; `Integer.MIN_VALUE`
        // for ones that need closer look
        private static int _depthChange(int rawType) {
            if ((rawType == RAW_TYPE_START_OBJECT) || (rawType == RAW_TYPE_START_ARRAY)) {
                return 1;
            }
            if ((rawType == RAW_TYPE_END_OBJECT) || (rawType == RAW_TYPE_END_ARRAY)) {
                return -1;
            }
            if ((rawType == 0) || (rawType == RAW_TYPE_EMBEDDED_OBJECT)
                    || (rawType >= JsonToken.values().length)) { // includes RAW_TYPE_RANGE
                return Integer.MIN_VALUE;
            }
            return 0; // scalar values, field names
        }

        // // // Linking

        protected Segment _next;

        // // // State

        /**
         * Bit field used to store types of buffered tokens; 4 bits per token.
         * Value 0 is reserved for "not in use"
         */
        protected long _tokenTypes;


        // Actual tokens

        protected final Object[] _tokens = new Object[TOKENS_PER_SEGMENT];

        /**
         * Lazily constructed Map for storing native type and object ids, if any
         */
        protected TreeMap<Integer,Object> _nativeIds;

        /**
         * Whether this segment contains any references to buffered ranges
         * (see {@link BufferedRange}): if not, readers can use simpler and
         * faster iteration (no need to check for references).
         *
         * @since 3.1.10
         */
        boolean _hasRanges;

        public Segment() { }

        // // // Accessors

        public JsonToken type(int index)
        {
            long l = _tokenTypes;
            if (index > 0) {
                l >>= (index << 2);
            }
            int ix = ((int) l) & 0xF;
            return TOKEN_TYPES_BY_INDEX[ix];
        }

        public int rawType(int index)
        {
            long l = _tokenTypes;
            if (index > 0) {
                l >>= (index << 2);
            }
            return ((int) l) & 0xF;
        }

        public Object get(int index) {
            return _tokens[index];
        }

        public Segment next() { return _next; }

        /**
         * Helper method used when scanning for the end of a structured value:
         * if no token in this (full) segment could end the value (given nesting
         * depth at start of segment), and none needs closer look (see
         * {@link #SKIP_INFO}), returns nesting depth after this segment;
         * otherwise returns {@code 0}.
         *
         * @since 3.1.10
         */
        int depthAfterSkip(int depth)
        {
            long types = _tokenTypes;
            for (int i = 0; i < TOKENS_PER_SEGMENT / 2; ++i) {
                final int info = SKIP_INFO[((int) types) & 0xFF];
                if ((info < 0) || (depth <= (info & 0x3))) {
                    return 0;
                }
                depth += (info >> 2) - 2;
                types >>>= 8;
            }
            return depth;
        }

        /**
         * Accessor for checking whether this segment may have native
         * type or object ids.
         */
        public boolean hasIds() {
            return _nativeIds != null;
        }

        // // // Mutators

        public Segment append(int index, JsonToken tokenType)
        {
            if (index < TOKENS_PER_SEGMENT) {
                set(index, tokenType);
                return null;
            }
            _next = new Segment();
            _next.set(0, tokenType);
            return _next;
        }

        public Segment append(int index, JsonToken tokenType,
                Object objectId, Object typeId)
        {
            if (index < TOKENS_PER_SEGMENT) {
                set(index, tokenType, objectId, typeId);
                return null;
            }
            _next = new Segment();
            _next.set(0, tokenType, objectId, typeId);
            return _next;
        }

        public Segment append(int index, JsonToken tokenType, Object value)
        {
            if (index < TOKENS_PER_SEGMENT) {
                set(index, tokenType, value);
                return null;
            }
            _next = new Segment();
            _next.set(0, tokenType, value);
            return _next;
        }

        public Segment append(int index, JsonToken tokenType, Object value,
                Object objectId, Object typeId)
        {
            if (index < TOKENS_PER_SEGMENT) {
                set(index, tokenType, value, objectId, typeId);
                return null;
            }
            _next = new Segment();
            _next.set(0, tokenType, value, objectId, typeId);
            return _next;
        }

        /**
         * @since 3.1.10
         */
        Segment appendRange(int index, BufferedRange range)
        {
            if (index < TOKENS_PER_SEGMENT) {
                _setRange(index, range);
                return null;
            }
            _next = new Segment();
            _next._setRange(0, range);
            return _next;
        }

        private void _setRange(int index, BufferedRange range)
        {
            _tokens[index] = range;
            _hasRanges = true;
            long typeCode = RAW_TYPE_RANGE;
            if (index > 0) {
                typeCode <<= (index << 2);
            }
            _tokenTypes |= typeCode;
        }

        private void set(int index, JsonToken tokenType)
        {
            /* Assumption here is that there are no overwrites, just appends;
             * and so no masking is needed (nor explicit setting of null)
             */
            long typeCode = tokenType.ordinal();
            if (index > 0) {
                typeCode <<= (index << 2);
            }
            _tokenTypes |= typeCode;
        }

        private void set(int index, JsonToken tokenType,
                Object objectId, Object typeId)
        {
            long typeCode = tokenType.ordinal();
            if (index > 0) {
                typeCode <<= (index << 2);
            }
            _tokenTypes |= typeCode;
            assignNativeIds(index, objectId, typeId);
        }

        private void set(int index, JsonToken tokenType, Object value)
        {
            _tokens[index] = value;
            long typeCode = tokenType.ordinal();
            if (index > 0) {
                typeCode <<= (index << 2);
            }
            _tokenTypes |= typeCode;
        }

        private void set(int index, JsonToken tokenType, Object value,
                Object objectId, Object typeId)
        {
            _tokens[index] = value;
            long typeCode = tokenType.ordinal();
            if (index > 0) {
                typeCode <<= (index << 2);
            }
            _tokenTypes |= typeCode;
            assignNativeIds(index, objectId, typeId);
        }

        private final void assignNativeIds(int index, Object objectId, Object typeId)
        {
            if (_nativeIds == null) {
                _nativeIds = new TreeMap<Integer,Object>();
            }
            if (objectId != null) {
                _nativeIds.put(_objectIdIndex(index), objectId);
            }
            if (typeId != null) {
                _nativeIds.put(_typeIdIndex(index), typeId);
            }
        }

        public Object findObjectId(int index) {
            return (_nativeIds == null) ? null : _nativeIds.get(_objectIdIndex(index));
        }

        public Object findTypeId(int index) {
            return (_nativeIds == null) ? null : _nativeIds.get(_typeIdIndex(index));
        }

        private final int _typeIdIndex(int i) { return i+i; }
        private final int _objectIdIndex(int i) { return i+i+1; }
    }

    /**
     * Reference to a complete structured value (from {@code START_OBJECT}/{@code START_ARRAY}
     * to matching {@code END_OBJECT}/{@code END_ARRAY}, inclusive) stored in
     * segments of a buffer: used to avoid copying of tokens when re-buffering
     * contents read from a buffer.
     *<p>
     * Start and end entries are always actual tokens; but entries in between
     * may be references to other ranges.
     *
     * @since 3.1.10
     */
    private final static class BufferedRange
    {
        /**
         * Segment that contains the first token of the value
         * ({@code START_OBJECT} or {@code START_ARRAY})
         */
        final Segment startSegment;

        /**
         * Index of the first token of the value within {@link #startSegment}
         */
        final int startIndex;

        /**
         * Segment that contains the last token of the value
         * ({@code END_OBJECT} or {@code END_ARRAY}); may be same as
         * {@link #startSegment}
         */
        final Segment endSegment;

        /**
         * Index of the last token of the value within {@link #endSegment}
         */
        final int endIndex;

        /**
         * Whether the value contains (directly or via nested ranges) embedded
         * POJOs (other than {@code byte[]} or {@link RawValue}): only possible if
         * range was created by a buffer without write context. Buffers with
         * write context must not refer to such ranges, as copying would serialize POJOs.
         */
        final boolean hasPojos;

        BufferedRange(Segment startSeg, int startIndex, Segment endSeg, int endIndex,
                boolean hasPojos) {
            startSegment = startSeg;
            this.startIndex = startIndex;
            endSegment = endSeg;
            this.endIndex = endIndex;
            this.hasPojos = hasPojos;
        }

        /**
         * @return Whether given position is that of the last token of the range
         */
        boolean endsAt(Segment seg, int index) {
            return (seg == endSegment) && (index == endIndex);
        }
    }

    /**
     * State for iterating over a {@link BufferedRange}: where it ends,
     * and where to continue after it.
     *
     * @since 3.1.10
     */
    private final static class RangeFrame
    {
        /**
         * Segment that contains the reference entry being followed:
         * iteration continues from there after the end of the range
         */
        final Segment returnSegment;

        /**
         * Index of the reference entry within {@link #returnSegment}
         */
        final int returnIndex;

        /**
         * Range being followed
         */
        final BufferedRange range;

        /**
         * Frame of the enclosing range, if the reference being followed is
         * itself within a referenced range; {@code null} if not
         */
        final RangeFrame parent;

        RangeFrame(Segment returnSeg, int returnIndex, BufferedRange range, RangeFrame parent) {
            returnSegment = returnSeg;
            this.returnIndex = returnIndex;
            this.range = range;
            this.parent = parent;
        }
    }
}
