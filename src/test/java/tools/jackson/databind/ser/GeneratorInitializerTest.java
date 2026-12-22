package tools.jackson.databind.ser;

import java.io.*;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.core.JsonEncoding;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SequenceWriter;
import tools.jackson.databind.cfg.GeneratorInitializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link GeneratorInitializer} support (issue #5860).
 * Verifies that the initializer is called exactly once per internally-created
 * generator and never for externally-provided generators.
 */
public class GeneratorInitializerTest extends DatabindTestUtil
{
    // Helper to build a mapper with a counting initializer
    private ObjectMapper _mapperWith(AtomicInteger count) {
        return JsonMapper.builder()
                .generatorInitializer((config, gen) -> count.incrementAndGet())
                .build();
    }

    // Helper to build an ObjectWriter with a counting initializer
    private ObjectWriter _writerWith(AtomicInteger count) {
        return _mapperWith(count).writer();
    }

    /*
    /**********************************************************************
    /* Basic configuration tests
    /**********************************************************************
     */

    @Test
    public void testNoInitializerByDefault() throws Exception
    {
        ObjectMapper mapper = new JsonMapper();
        assertNull(mapper.serializationConfig().getGeneratorInitializer());
        assertEquals("42", mapper.writeValueAsString(42));
    }

    @Test
    public void testInitializerOverrideOnObjectWriter() throws Exception
    {
        final AtomicInteger count1 = new AtomicInteger();
        final AtomicInteger count2 = new AtomicInteger();
        ObjectWriter writer = _mapperWith(count1).writer()
                .with((config, gen) -> count2.incrementAndGet());

        writer.writeValueAsString(42);
        assertEquals(0, count1.get(), "Original initializer should NOT be called");
        assertEquals(1, count2.get(), "Override initializer should be called once");
    }

    @Test
    public void testInitializerClearedWithNull() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectWriter writer = _mapperWith(count).writer()
                .with((GeneratorInitializer) null);

        writer.writeValueAsString(42);
        assertEquals(0, count.get(), "No initializer should be called after clearing");
    }

    /*
    /**********************************************************************
    /* createGenerator(): exactly once
    /**********************************************************************
     */

    @Test
    public void testMapperCreateGenerator(@TempDir Path tempDir) throws Exception
    {
        _verifyCreateGenerator("OutputStream", m -> m.createGenerator(new ByteArrayOutputStream()));
        _verifyCreateGenerator("OutputStream+encoding",
                m -> m.createGenerator(new ByteArrayOutputStream(), JsonEncoding.UTF8));
        _verifyCreateGenerator("Writer", m -> m.createGenerator(new StringWriter()));
        _verifyCreateGenerator("File",
                m -> m.createGenerator(tempDir.resolve("test1.json").toFile(), JsonEncoding.UTF8));
        _verifyCreateGenerator("Path",
                m -> m.createGenerator(tempDir.resolve("test2.json"), JsonEncoding.UTF8));
        _verifyCreateGenerator("DataOutput",
                m -> m.createGenerator((DataOutput) new DataOutputStream(new ByteArrayOutputStream())));
    }

    @Test
    public void testWriterCreateGenerator(@TempDir Path tempDir) throws Exception
    {
        _verifyCreateGenerator("OutputStream", m -> m.writer().createGenerator(new ByteArrayOutputStream()));
        _verifyCreateGenerator("OutputStream+encoding",
                m -> m.writer().createGenerator(new ByteArrayOutputStream(), JsonEncoding.UTF8));
        _verifyCreateGenerator("Writer", m -> m.writer().createGenerator(new StringWriter()));
        _verifyCreateGenerator("File",
                m -> m.writer().createGenerator(tempDir.resolve("test1.json").toFile(), JsonEncoding.UTF8));
        _verifyCreateGenerator("Path",
                m -> m.writer().createGenerator(tempDir.resolve("test2.json"), JsonEncoding.UTF8));
        _verifyCreateGenerator("DataOutput",
                m -> m.writer().createGenerator((DataOutput) new DataOutputStream(new ByteArrayOutputStream())));
    }

    /*
    /**********************************************************************
    /* writeValue*(): exactly once
    /**********************************************************************
     */

    @Test
    public void testMapperWriteValue(@TempDir Path tempDir) throws Exception
    {
        _verifyWriteValue("String", m -> assertEquals("42", m.writeValueAsString(42)));
        _verifyWriteValue("bytes", m -> assertEquals("42", utf8String(m.writeValueAsBytes(42))));
        _verifyWriteValue("OutputStream", m -> m.writeValue(new ByteArrayOutputStream(), "test"));
        _verifyWriteValue("Writer", m -> m.writeValue(new StringWriter(), "test"));
        _verifyWriteValue("File", m -> m.writeValue(tempDir.resolve("test1.json").toFile(), "test"));
        _verifyWriteValue("Path", m -> m.writeValue(tempDir.resolve("test2.json"), "test"));
        _verifyWriteValue("DataOutput",
                m -> m.writeValue((DataOutput) new DataOutputStream(new ByteArrayOutputStream()), "test"));
    }

    @Test
    public void testWriterWriteValue(@TempDir Path tempDir) throws Exception
    {
        _verifyWriteValue("String", m -> assertEquals("42", m.writer().writeValueAsString(42)));
        _verifyWriteValue("bytes", m -> assertEquals("42", utf8String(m.writer().writeValueAsBytes(42))));
        _verifyWriteValue("OutputStream", m -> m.writer().writeValue(new ByteArrayOutputStream(), "test"));
        _verifyWriteValue("Writer", m -> m.writer().writeValue(new StringWriter(), "test"));
        _verifyWriteValue("File", m -> m.writer().writeValue(tempDir.resolve("test1.json").toFile(), "test"));
        _verifyWriteValue("Path", m -> m.writer().writeValue(tempDir.resolve("test2.json"), "test"));
        _verifyWriteValue("DataOutput",
                m -> m.writer().writeValue((DataOutput) new DataOutputStream(new ByteArrayOutputStream()), "test"));
    }

    /*
    /**********************************************************************
    /* ObjectWriter.writeValues()/writeValuesAsArray(): exactly once per sequence writer
    /**********************************************************************
     */

    @Test
    public void testWriterWriteValues(@TempDir Path tempDir) throws Exception
    {
        _verifySequence("OutputStream", w -> w.writeValues(new ByteArrayOutputStream()));
        _verifySequence("Writer", w -> w.writeValues(new StringWriter()));
        _verifySequence("File", w -> w.writeValues(tempDir.resolve("test1.json").toFile()));
        _verifySequence("Path", w -> w.writeValues(tempDir.resolve("test2.json")));
        _verifySequence("DataOutput",
                w -> w.writeValues((DataOutput) new DataOutputStream(new ByteArrayOutputStream())));
    }

    @Test
    public void testWriterWriteValuesAsArray(@TempDir Path tempDir) throws Exception
    {
        _verifySequence("OutputStream", w -> w.writeValuesAsArray(new ByteArrayOutputStream()));
        _verifySequence("Writer", w -> w.writeValuesAsArray(new StringWriter()));
        _verifySequence("File", w -> w.writeValuesAsArray(tempDir.resolve("test1.json").toFile()));
        _verifySequence("Path", w -> w.writeValuesAsArray(tempDir.resolve("test2.json")));
        _verifySequence("DataOutput",
                w -> w.writeValuesAsArray((DataOutput) new DataOutputStream(new ByteArrayOutputStream())));
    }

    /*
    /**********************************************************************
    /* NOT called for user-provided generators
    /**********************************************************************
     */

    @Test
    public void testMapperWriteValueWithProvidedGenerator() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectMapper mapper = _mapperWith(count);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // createGenerator fires once
        try (JsonGenerator g = mapper.createGenerator(out)) {
            assertEquals(1, count.get());
            // writeValue(gen, ...) must NOT fire again
            mapper.writeValue(g, 42);
            assertEquals(1, count.get());
        }
    }

    @Test
    public void testWriterWriteValueWithProvidedGenerator() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectMapper mapper = _mapperWith(count);
        ObjectWriter w = mapper.writer();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (JsonGenerator g = mapper.createGenerator(out)) {
            assertEquals(1, count.get()); // once from createGenerator
            w.writeValue(g, 42);
            assertEquals(1, count.get()); // NOT again for writeValue
        }
    }

    @Test
    public void testWriterWriteValuesWithProvidedGenerator() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectMapper mapper = _mapperWith(count);
        ObjectWriter w = mapper.writer();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (JsonGenerator g = mapper.createGenerator(out)) {
            assertEquals(1, count.get());
            try (SequenceWriter seq = w.writeValues(g)) {
                seq.write(1);
            }
            assertEquals(1, count.get()); // NOT again
        }
    }

    @Test
    public void testWriterWriteValuesAsArrayWithProvidedGenerator() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectMapper mapper = _mapperWith(count);
        ObjectWriter w = mapper.writer();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (JsonGenerator g = mapper.createGenerator(out)) {
            assertEquals(1, count.get());
            try (SequenceWriter seq = w.writeValuesAsArray(g)) {
                seq.write(1);
            }
            assertEquals(1, count.get()); // NOT again
        }
    }

    @Test
    public void testWriterValueToTree() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectWriter w = _writerWith(count);
        JsonNode node = w.valueToTree(Map.of("a", 1));
        assertNotNull(node);
        assertTrue(node.isObject());
        assertEquals(1, count.get());
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    interface GeneratorCall { JsonGenerator create(ObjectMapper m) throws Exception; }
    interface MapperCall { void call(ObjectMapper m) throws Exception; }
    interface SequenceCall { SequenceWriter create(ObjectWriter w) throws Exception; }

    private void _verifyCreateGenerator(String desc, GeneratorCall call) throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        try (JsonGenerator g = call.create(_mapperWith(count))) {
            assertEquals(1, count.get(), desc);
            g.writeNumber(1);
        }
        assertEquals(1, count.get(), desc);
    }

    private void _verifyWriteValue(String desc, MapperCall call) throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        call.call(_mapperWith(count));
        assertEquals(1, count.get(), desc);
    }

    private void _verifySequence(String desc, SequenceCall call) throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        try (SequenceWriter seq = call.create(_writerWith(count))) {
            assertEquals(1, count.get(), desc);
            seq.write(1);
            seq.write(2);
            assertEquals(1, count.get(), desc);
        }
    }

    /*
    /**********************************************************************
    /* Multiple independent writes: count increments once per call
    /**********************************************************************
     */

    @Test
    public void testMultipleWritesIncrementCount() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectMapper mapper = _mapperWith(count);

        mapper.writeValueAsString(1);
        assertEquals(1, count.get());
        mapper.writeValueAsString(2);
        assertEquals(2, count.get());
        mapper.writeValueAsString(3);
        assertEquals(3, count.get());
    }

    @Test
    public void testMultipleWriterWritesIncrementCount() throws Exception
    {
        final AtomicInteger count = new AtomicInteger();
        ObjectWriter w = _writerWith(count);

        w.writeValueAsString(1);
        assertEquals(1, count.get());
        w.writeValueAsString(2);
        assertEquals(2, count.get());
        w.writeValueAsString(3);
        assertEquals(3, count.get());
    }
}
