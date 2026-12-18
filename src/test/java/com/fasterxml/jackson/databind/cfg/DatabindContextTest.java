package com.fasterxml.jackson.databind.cfg;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.StreamReadCapability;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

public class DatabindContextTest
{
    private final ObjectMapper MAPPER = new JsonMapper();

    @Test
    public void testDeserializationContext() throws Exception
    {
        DeserializationContext ctxt = MAPPER.getDeserializationContext();
        // should be ok to try to resolve `null`
        assertNull(ctxt.constructType((Class<?>) null));
        assertNull(ctxt.constructType((java.lang.reflect.Type) null));
    }

    // [databind#6683]: no parser, no read capabilities: should not fail
    @Test
    public void testReadCapabilitiesWithoutParser() throws Exception
    {
        DeserializationContext ctxt = MAPPER.getDeserializationContext();
        assertFalse(ctxt.isEnabled(StreamReadCapability.DUPLICATE_PROPERTIES));
    }

    @Test
    public void testSerializationContext() throws Exception
    {
        SerializerProvider ctxt = MAPPER.getSerializerProvider();
        assertNull(ctxt.constructType(null));
    }
}
