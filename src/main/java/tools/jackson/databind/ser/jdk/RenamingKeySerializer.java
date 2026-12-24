package tools.jackson.databind.ser.jdk;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.util.NameTransformer;
import tools.jackson.databind.util.TokenBuffer;

/**
 * Key serializer that transforms names written by the actual key serializer: used for
 * entries of {@link com.fasterxml.jackson.annotation.JsonAnyGetter} of beans unwrapped
 * with prefix and/or suffix.
 *<p>
 * NOTE: only {@code public} because it is used by {@code AnyGetterWriter}.
 *
 * @since 3.4
 */
public final class RenamingKeySerializer extends ValueSerializer<Object>
{
    private final ValueSerializer<Object> _delegate;
    private final NameTransformer _transformer;

    public RenamingKeySerializer(ValueSerializer<Object> delegate, NameTransformer transformer) {
        // If already renaming, combine instead of nesting
        if (delegate instanceof RenamingKeySerializer renaming) {
            _delegate = renaming._delegate;
            _transformer = NameTransformer.chainedTransformer(transformer, renaming._transformer);
        } else {
            _delegate = delegate;
            _transformer = transformer;
        }
    }

    @Override
    public void serialize(Object key, JsonGenerator gen, SerializationContext ctxt)
        throws JacksonException
    {
        String name;
        // NOTE: exact type, since sub-classes may write something other than key as-is
        if (_delegate.getClass() == JDKKeySerializers.StringKeySerializer.class) {
            name = (String) key;
        } else {
            // Key serializers can only write the name: buffer to see what it is
            try (TokenBuffer buf = ctxt.bufferForValueConversion()) {
                buf.writeStartObject();
                _delegate.serialize(key, buf, ctxt);
                name = buf.streamWriteContext().currentName();
            }
        }
        gen.writeName(_transformer.transform(name));
    }

    // Used by `MapProperty` to expose names to filters
    String transform(String name) {
        return _transformer.transform(name);
    }
}
