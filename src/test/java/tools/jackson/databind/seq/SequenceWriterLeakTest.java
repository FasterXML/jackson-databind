package tools.jackson.databind.seq;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingConsumer;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.util.MinimalPrettyPrinter;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SequenceWriter;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.cfg.GeneratorInitializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that a generator we constructed ourselves -- and which owns the
 * output target -- gets closed if initialization fails before any content is written.
 */
public class SequenceWriterLeakTest extends DatabindTestUtil
{
    static class FailingInitializer implements GeneratorInitializer {
        @Override
        public void initialize(SerializationConfig config, JsonGenerator g) {
            throw new IllegalStateException("Initialization failed");
        }
    }

    static class CloseTrackingOutputStream extends ByteArrayOutputStream {
        public boolean closed = false;

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    static class CloseTrackingWriter extends StringWriter {
        public boolean closed = false;

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    private final ObjectMapper FAILING_MAPPER = JsonMapper.builder()
            .generatorInitializer(new FailingInitializer())
            .build();

    private final Object VALUE = Map.of("a", 1);

    @Test
    public void outputClosedOnInitFailure() throws Exception
    {
        _verifyStreamClosed("ObjectMapper.writeValue()", out -> FAILING_MAPPER.writeValue(out, VALUE));
        _verifyWriterClosed("ObjectWriter.writeValue()", w -> FAILING_MAPPER.writer().writeValue(w, VALUE));
        _verifyStreamClosed("writeValues()", out -> FAILING_MAPPER.writer().writeValues(out));
        _verifyStreamClosed("writeValuesAsArray()", out -> FAILING_MAPPER.writer().writeValuesAsArray(out));
        _verifyWriterClosed("writeValuesAsArray()", w -> FAILING_MAPPER.writer().writeValuesAsArray(w));
        _verifyStreamClosed("ObjectMapper.createGenerator()", out -> FAILING_MAPPER.createGenerator(out));
        _verifyStreamClosed("ObjectWriter.createGenerator()", out -> FAILING_MAPPER.writer().createGenerator(out));
    }

    // But a caller-supplied generator is neither initialized nor closed by us
    @Test
    public void callerSuppliedGeneratorNotTouched() throws Exception
    {
        CloseTrackingOutputStream out = new CloseTrackingOutputStream();
        ObjectMapper plain = newJsonMapper();
        try (JsonGenerator g = plain.createGenerator(out)) {
            FAILING_MAPPER.writer().writeValuesAsArray(g);
            assertFalse(out.closed);
        }
    }

    private void _verifyStreamClosed(String desc, ThrowingConsumer<OutputStream> call) {
        CloseTrackingOutputStream out = new CloseTrackingOutputStream();
        assertThrows(IllegalStateException.class, () -> call.accept(out), desc);
        assertTrue(out.closed, "OutputStream should have been closed by failed "+desc);
    }

    private void _verifyWriterClosed(String desc, ThrowingConsumer<Writer> call) {
        CloseTrackingWriter w = new CloseTrackingWriter();
        assertThrows(IllegalStateException.class, () -> call.accept(w), desc);
        assertTrue(w.closed, "Writer should have been closed by failed "+desc);
    }

    // Not `Instantiatable`, so used as-is (no per-generator copy)
    private final ObjectWriter FAILING_END_ARRAY_WRITER = newJsonMapper().writer()
            .with(new MinimalPrettyPrinter() {
                @Override
                public void writeEndArray(JsonGenerator g, int nrOfValues) {
                    throw new IllegalStateException("writeEndArray failed");
                }
            });

    private IllegalStateException writeAndFailClose(SequenceWriter seq) {
        seq.write(VALUE);
        IllegalStateException ex = assertThrows(IllegalStateException.class, seq::close);
        assertEquals("writeEndArray failed", ex.getMessage());
        return ex;
    }

    @Test
    public void writeValuesAsArrayClosesOwnedGeneratorWhenWriteEndArrayFails() throws Exception
    {
        CloseTrackingOutputStream out = new CloseTrackingOutputStream();
        IllegalStateException ex = writeAndFailClose(FAILING_END_ARRAY_WRITER.writeValuesAsArray(out));
        assertTrue(out.closed, "Owned OutputStream should be closed even when writeEndArray fails");
        // and generator's close() must not retry (and fail) writeEndArray()
        assertEquals(0, ex.getSuppressed().length);
    }

    @Test
    public void writeValuesAsArrayPreservesWriteEndArrayExceptionWhenCloseAlsoFails() throws Exception
    {
        CloseTrackingOutputStream out = new CloseTrackingOutputStream() {
            @Override
            public void close() throws IOException {
                super.close();
                throw new IOException("close failed");
            }
        };
        IllegalStateException ex = writeAndFailClose(FAILING_END_ARRAY_WRITER.writeValuesAsArray(out));
        assertTrue(out.closed, "Owned OutputStream should be closed even when writeEndArray fails");
        // Close failure recorded as suppressed (wrapped by generator)
        assertEquals(1, ex.getSuppressed().length);
        Throwable closeFail = ex.getSuppressed()[0].getCause();
        assertInstanceOf(IOException.class, closeFail);
        assertEquals("close failed", closeFail.getMessage());
    }

    // But a caller-supplied generator must not be closed, even if writeEndArray fails
    @Test
    public void writeValuesAsArrayLeavesCallerGeneratorOpenWhenWriteEndArrayFails() throws Exception
    {
        CloseTrackingOutputStream out = new CloseTrackingOutputStream();
        JsonGenerator g = FAILING_END_ARRAY_WRITER.createGenerator(out);
        writeAndFailClose(FAILING_END_ARRAY_WRITER.writeValuesAsArray(g));
        assertFalse(g.isClosed(), "Caller-supplied generator should not be closed");
        assertFalse(out.closed, "Caller-supplied generator's OutputStream should not be closed");

        // Caller cleans up: must avoid auto-closing the open array (would fail again)
        g.configure(StreamWriteFeature.AUTO_CLOSE_CONTENT, false);
        g.close();
        assertTrue(out.closed);
    }
}
