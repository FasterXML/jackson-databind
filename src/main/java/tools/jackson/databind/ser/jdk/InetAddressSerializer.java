package tools.jackson.databind.ser.jdk;

import java.net.InetAddress;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.*;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.std.StdScalarSerializer;

/**
 * Simple serializer for {@link java.net.InetAddress}. Main complexity is
 * with registration, since same serializer is to be used for sub-classes.
 *<p>
 * Always serializes as the numeric "host address" (dotted numbers / IPv6
 * literal), never as the host name: since [databind#6058] deserialization
 * only accepts IP address literals (to avoid DNS lookups), so emitting a
 * host name would produce output that cannot be read back ([databind#6673]).
 * {@link JsonFormat} shape configuration (NUMBER/ARRAY) is still accepted
 * for compatibility but no longer changes the output.
 */
@JacksonStdImpl
public class InetAddressSerializer
    extends StdScalarSerializer<InetAddress>
{
    protected final boolean _asNumeric;

    public InetAddressSerializer() {
        this(false);
    }

    public InetAddressSerializer(boolean asNumeric) {
        super(InetAddress.class);
        _asNumeric = asNumeric;
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext ctxt,
            BeanProperty property)
    {
        JsonFormat.Value format = findFormatOverrides(ctxt, property, handledType());
        boolean asNumeric = false;
        if (format != null) {
            JsonFormat.Shape shape = format.getShape();
            if (shape.isNumeric() || shape == JsonFormat.Shape.ARRAY) {
                asNumeric = true;
            }
        }
        if (asNumeric != _asNumeric) {
            return new InetAddressSerializer(asNumeric);
        }
        return this;
    }

    @Override
    public void serialize(InetAddress value, JsonGenerator g, SerializationContext provider)
        throws JacksonException
    {
        // [databind#6673]: always the numeric address, even if the value
        // carries a host name -- deserialization rejects host names
        // ([databind#6058]), so the name would not round-trip.
        g.writeString(value.getHostAddress());
    }

    @Override
    public void serializeWithType(InetAddress value, JsonGenerator g,
            SerializationContext ctxt, TypeSerializer typeSer) throws JacksonException
    {
        // Better ensure we don't use specific sub-classes...
        WritableTypeId typeIdDef = typeSer.writeTypePrefix(g, ctxt,
                typeSer.typeId(value, InetAddress.class, JsonToken.VALUE_STRING));
        serialize(value, g, ctxt);
        typeSer.writeTypeSuffix(g, ctxt, typeIdDef);
    }
}
