package tools.jackson.databind.ser.jdk;

import tools.jackson.core.*;
import tools.jackson.core.util.JsonGeneratorDelegate;
import tools.jackson.databind.*;
import tools.jackson.databind.util.NameTransformer;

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
        _delegate.serialize(key, new RenamingGenerator(gen, _transformer), ctxt);
    }

    // For serializing `null` keys
    RenamingKeySerializer withDelegate(ValueSerializer<Object> delegate) {
        return new RenamingKeySerializer(delegate, _transformer);
    }

    // For exposing names to filters
    String transform(String name) {
        return _transformer.transform(name);
    }

    /**
     * Generator only passed to the actual key serializer (never used for writing values),
     * so only methods for writing names need to be overridden.
     */
    private static final class RenamingGenerator extends JsonGeneratorDelegate
    {
        private final NameTransformer _transformer;

        RenamingGenerator(JsonGenerator gen, NameTransformer transformer) {
            super(gen);
            _transformer = transformer;
        }

        @Override
        public JsonGenerator writeName(String name) throws JacksonException {
            delegate.writeName(_transformer.transform(name));
            return this;
        }

        @Override
        public JsonGenerator writeName(SerializableString name) throws JacksonException {
            return writeName(name.getValue());
        }

        @Override
        public JsonGenerator writePropertyId(long id) throws JacksonException {
            return writeName(Long.toString(id));
        }
    }
}
