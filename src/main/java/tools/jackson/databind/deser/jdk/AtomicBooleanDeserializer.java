package tools.jackson.databind.deser.jdk;

import java.util.concurrent.atomic.AtomicBoolean;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.AccessPattern;

@JacksonStdImpl
public class AtomicBooleanDeserializer extends StdScalarDeserializer<AtomicBoolean>
{
    public AtomicBooleanDeserializer() { super(AtomicBoolean.class); }

    @Override
    public LogicalType logicalType() { return LogicalType.Boolean; }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt) {
        return new AtomicBoolean(false);
    }

    // [databind#6437]: "empty" value is mutable, must not be shared
    // (see StdScalarDeserializer.getEmptyAccessPattern())
    @Override
    public AccessPattern getEmptyAccessPattern() {
        return AccessPattern.DYNAMIC;
    }

    @Override
    public AtomicBoolean deserialize(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        JsonToken t = p.currentToken();
        if (t == JsonToken.VALUE_TRUE) {
            return new AtomicBoolean(true);
        }
        if (t == JsonToken.VALUE_FALSE) {
            return new AtomicBoolean(false);
        }
        // Unwrapping (or empty-Array coercion) must be handled here: base-class
        // `_parseXxx()` would cast result of `deserialize()` to wrapper type
        // NOTE: must not use `isExpectedStartArrayToken()`, which for XML would convert
        // START_OBJECT, preventing "Scalar from Object" handling
        if (t == JsonToken.START_ARRAY) {
            return _deserializeFromArray(p, ctxt);
        }
        // 12-Jun-2020, tatu: May look convoluted, but need to work correctly with
        //   CoercionConfig
        Boolean b = _parseBoolean(p, ctxt, AtomicBoolean.class);
        return (b == null) ? null : new AtomicBoolean(b.booleanValue());
    }
}
