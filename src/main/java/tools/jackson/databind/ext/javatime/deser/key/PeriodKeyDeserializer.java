package tools.jackson.databind.ext.javatime.deser.key;

import java.time.DateTimeException;
import java.time.Period;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ext.javatime.util.IsoDateTimeParser;

public class PeriodKeyDeserializer extends Jsr310KeyDeserializer {

    public static final PeriodKeyDeserializer INSTANCE = new PeriodKeyDeserializer();

    private PeriodKeyDeserializer() {
        // singletin
    }

    @Override
    protected Period deserialize(String key, DeserializationContext ctxt)
        throws JacksonException
    {
        try {
            // Optimized handling for common valid cases; `null` for anything else
            Period result = IsoDateTimeParser.parsePeriod(key);
            if (result != null) {
                return result;
            }
            return Period.parse(key);
        } catch (DateTimeException e) {
            return _handleDateTimeException(ctxt, Period.class, e, key);
        }
    }
}
