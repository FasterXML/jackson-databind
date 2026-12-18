package com.fasterxml.jackson.databind.deser;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadCapability;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link DeserializationContext} constructed without a
 * {@link JsonParser}, in which case no read capabilities are available.
 */
public class ContextWithoutParserTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void readCapabilitiesWithoutParser() throws Exception
    {
        final DeserializationContext ctxt = _contextWithoutParser();
        for (StreamReadCapability cap : StreamReadCapability.values()) {
            assertFalse(ctxt.isEnabled(cap), cap.name());
        }
    }

    // "Untyped" deserializer checks for `StreamReadCapability.DUPLICATE_PROPERTIES`
    @Test
    public void untypedWithoutParser() throws Exception
    {
        final DeserializationContext ctxt = _contextWithoutParser();
        final JsonDeserializer<Object> deser = ctxt.findRootValueDeserializer(
                MAPPER.constructType(Object.class));

        Map<String, Object> exp = new LinkedHashMap<>();
        exp.put("a", 1);
        exp.put("b", 2);
        try (JsonParser p = MAPPER.createParser(a2q("{'a':1,'b':2}"))) {
            p.nextToken();
            assertEquals(exp, deser.deserialize(p, ctxt));
        }
    }

    private DeserializationContext _contextWithoutParser() {
        return ((DefaultDeserializationContext) MAPPER.getDeserializationContext())
                .createInstance(MAPPER.getDeserializationConfig(), null, null);
    }
}
