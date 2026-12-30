package tools.jackson.databind.ser.jdk;

import tools.jackson.core.*;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.jsonFormatVisitors.JsonFormatVisitorWrapper;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.std.StdScalarSerializer;

/**
 * This is the special serializer for regular {@link java.lang.String}s.
 *<p>
 * Since this is one of "native" types, no type information is ever
 * included on serialization (unlike for most scalar types as of 1.5)
 *<p>
 * Exception: type information is included if
 * {@link TypeSerializer#requiresTypeIdForNaturalScalars()} returns {@code true}.
 */
@JacksonStdImpl
public final class StringSerializer
    extends StdScalarSerializer<Object>
{
    public final static StringSerializer instance = new StringSerializer();

    public StringSerializer() { super(String.class, false); }

    @Override
    public boolean isEmpty(SerializationContext prov, Object value) {
        String str = (String) value;
        return str.isEmpty();
    }

    @Override
    public void serialize(Object value, JsonGenerator f, SerializationContext ctxt)
        throws JacksonException
    {
        f.writeString((String) value);
    }

    @Override
    public final void serializeWithType(Object value, JsonGenerator g, SerializationContext ctxt,
            TypeSerializer typeSer)
        throws JacksonException
    {
        if (typeSer.requiresTypeIdForNaturalScalars()) {
            super.serializeWithType(value, g, ctxt, typeSer);
        } else {
            // no type info, just regular serialization
            g.writeString((String) value);
        }
    }

    @Override
    public void acceptJsonFormatVisitor(JsonFormatVisitorWrapper visitor, JavaType typeHint) {
        visitStringFormat(visitor, typeHint);
    }
}
