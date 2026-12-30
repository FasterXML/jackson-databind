package tools.jackson.databind.deser.jdk;

import java.util.concurrent.atomic.AtomicInteger;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.AccessPattern;

@JacksonStdImpl
public class AtomicIntegerDeserializer extends StdScalarDeserializer<AtomicInteger>
{
    public AtomicIntegerDeserializer() { super(AtomicInteger.class); }

    @Override
    public AtomicInteger deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        if (p.isExpectedNumberIntToken()) {
            return new AtomicInteger(p.getIntValue());
        }
        // Unwrapping (or empty-Array coercion) must be handled here: base-class
        // `_parseXxx()` would cast result of `deserialize()` to wrapper type
        // NOTE: must not use `isExpectedStartArrayToken()`, which for XML would convert
        // START_OBJECT, preventing "Scalar from Object" handling
        if (p.hasToken(JsonToken.START_ARRAY)) {
            return _deserializeFromArray(p, ctxt);
        }
        // 12-Jun-2020, tatu: May look convoluted, but need to work correctly with
        //   CoercionConfig
        Integer I = _parseInteger(p, ctxt, AtomicInteger.class);
        return (I == null) ? null : new AtomicInteger(I.intValue());
    }

    @Override
    public LogicalType logicalType() { return LogicalType.Integer; }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt) {
        return new AtomicInteger();
    }

    // [databind#6437]: "empty" value is mutable, must not be shared
    // (see StdScalarDeserializer.getEmptyAccessPattern())
    @Override
    public AccessPattern getEmptyAccessPattern() {
        return AccessPattern.DYNAMIC;
    }
}
