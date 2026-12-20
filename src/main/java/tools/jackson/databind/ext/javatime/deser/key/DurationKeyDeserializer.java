package tools.jackson.databind.ext.javatime.deser.key;

import java.time.DateTimeException;
import java.time.Duration;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ext.javatime.util.IsoDateTimeParser;

public class DurationKeyDeserializer extends Jsr310KeyDeserializer {

    public static final DurationKeyDeserializer INSTANCE = new DurationKeyDeserializer();

    private DurationKeyDeserializer() {
        // singleton
    }

    @Override
    protected Duration deserialize(String key, DeserializationContext ctxt)
        throws JacksonException
    {
        try {
            Duration result = IsoDateTimeParser.parseDuration(key);
            return (result != null) ? result : Duration.parse(key);
        } catch (DateTimeException e) {
            return _handleDateTimeException(ctxt, Duration.class, e, key);
        }
    }
}
