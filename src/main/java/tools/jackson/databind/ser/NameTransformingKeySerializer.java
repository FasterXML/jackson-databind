package tools.jackson.databind.ser;

import java.util.Objects;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.util.NameTransformer;

/**
 * Key serializer that delegates to another key serializer, applying a
 * {@link NameTransformer} to the name that one writes.
 *<p>
 * Key serializers write names directly, so the {@link JsonGenerator} has to be wrapped
 * for that; but only for the key: value of the entry is written using the original
 * generator, since value serializers may need access to format-specific generator type.
 *<p>
 * NOTE: {@code public} only because it is used by {@code MapSerializer}.
 *
 * @since 3.4
 */
public class NameTransformingKeySerializer extends ValueSerializer<Object>
{
    private final ValueSerializer<Object> _delegate;

    private final NameTransformer _transformer;

    /**
     * @param delegate Actual key serializer; must already be contextualized
     * @param transformer Transformer to apply to names written by {@code delegate}
     */
    public NameTransformingKeySerializer(ValueSerializer<Object> delegate,
            NameTransformer transformer)
    {
        _delegate = Objects.requireNonNull(delegate);
        _transformer = Objects.requireNonNull(transformer);
    }

    /**
     * Method for applying transformer to a name that is not written as key: used for
     * the name filters see, and for entries that are filtered out.
     */
    public String transformName(String name) {
        return _transformer.transform(name);
    }

    @Override
    public void serialize(Object key, JsonGenerator gen, SerializationContext ctxt)
        throws JacksonException
    {
        _delegate.serialize(key, new NameTransformingGenerator(gen, _transformer), ctxt);
    }
}
