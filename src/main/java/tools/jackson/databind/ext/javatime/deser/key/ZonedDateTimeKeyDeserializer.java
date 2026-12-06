package tools.jackson.databind.ext.javatime.deser.key;

import java.time.DateTimeException;
import java.time.ZonedDateTime;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ext.javatime.util.IsoDateTimeParser;

public class ZonedDateTimeKeyDeserializer extends Jsr310KeyDeserializer {

    public static final ZonedDateTimeKeyDeserializer INSTANCE = new ZonedDateTimeKeyDeserializer();

    protected ZonedDateTimeKeyDeserializer() {
        // singleton
    }

    @Override
    protected ZonedDateTime deserialize(String key, DeserializationContext ctxt)
        throws JacksonException
    {
        try {
            // Not supplying a formatter allows the use of all supported formats
            // Optimized handling for common valid cases; `null` for anything else
            ZonedDateTime result = IsoDateTimeParser.parseZonedDateTime(key);
            if (result != null) {
                return result;
            }
            return ZonedDateTime.parse(key);
        } catch (DateTimeException e) {
            return _handleDateTimeException(ctxt, ZonedDateTime.class, e, key);
        }
    }
}
