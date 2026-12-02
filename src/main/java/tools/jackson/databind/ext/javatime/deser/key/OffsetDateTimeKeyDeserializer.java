package tools.jackson.databind.ext.javatime.deser.key;

import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ext.javatime.util.IsoDateTimeParser;

public class OffsetDateTimeKeyDeserializer extends Jsr310KeyDeserializer {

    public static final OffsetDateTimeKeyDeserializer INSTANCE = new OffsetDateTimeKeyDeserializer();

    private OffsetDateTimeKeyDeserializer() {
        // singleton
    }

    @Override
    protected OffsetDateTime deserialize(String key, DeserializationContext ctxt)
        throws JacksonException
    {
        try {
            // Optimized handling for common valid cases; `null` for anything else
            OffsetDateTime result = IsoDateTimeParser.parseOffsetDateTime(key);
            if (result != null) {
                return result;
            }
            return OffsetDateTime.parse(key, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeException e) {
            return _handleDateTimeException(ctxt, OffsetDateTime.class, e, key);
        }
    }
}
