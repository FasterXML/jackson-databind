package tools.jackson.databind;

import java.io.*;
import java.nio.file.Path;
import java.util.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonView;

import tools.jackson.core.*;
import tools.jackson.core.io.SerializedString;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapperTest.CloseableValue;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.ObjectMapperTest.assertNullArgFails;
import static tools.jackson.databind.ObjectMapperTest.verifyWrites;

/**
 * Unit tests for checking features added to {@link ObjectWriter}, such
 * as adding of explicit pretty printer.
 */
public class ObjectWriterTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    @TempDir
    Path tempDir;

    // [databind#1687] Views for valueToTree
    static class ViewA { }
    static class ViewB { }

    static class ViewBean {
        @JsonView(ViewA.class)
        public String a = "1";

        @JsonView(ViewB.class)
        public String b = "2";
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    static class PolyBase {
    }

    @JsonTypeName("A")
    static class ImplA extends PolyBase {
        public int value;

        public ImplA(int v) { value = v; }
    }

    @JsonTypeName("B")
    static class ImplB extends PolyBase {
        public int b;

        public ImplB(int v) { b = v; }
    }

    /*
    /**********************************************************
    /* Test methods, normal operation
    /**********************************************************
     */

    @Test
    public void testPrettyPrinter() throws Exception
    {
        ObjectWriter writer = MAPPER.writer();
        HashMap<String, Integer> data = new HashMap<>();
        data.put("a", 1);

        // default: no indentation
        assertEquals(a2q("{'a':1}"), writer.writeValueAsString(data));

        // and then with standard
        writer = writer.withDefaultPrettyPrinter();

        // pretty printer uses system-specific line feeds, so we do that as well.
        String lf = System.lineSeparator();
        assertEquals(a2q("{" + lf + "  'a' : 1" + lf + "}"), writer.writeValueAsString(data));

        // and finally, again without indentation
        writer = writer.with((PrettyPrinter) null);
        assertEquals(a2q("{'a':1}"), writer.writeValueAsString(data));
    }

    @Test
    public void testPrefetch() throws Exception
    {
        ObjectWriter writer = MAPPER.writer();
        assertFalse(writer.hasPrefetchedSerializer());
        writer = writer.forType(String.class);
        assertTrue(writer.hasPrefetchedSerializer());
    }

    @Test
    public void testObjectWriterFeatures() throws Exception
    {
        ObjectWriter writer = MAPPER.writer()
                .without(JsonWriteFeature.QUOTE_PROPERTY_NAMES);
        Map<String,Integer> map = new HashMap<>();
        map.put("a", 1);
        assertEquals("{a:1}", writer.writeValueAsString(map));
        // but can also reconfigure
        assertEquals(a2q("{'a':1}"), writer.with(JsonWriteFeature.QUOTE_PROPERTY_NAMES)
                .writeValueAsString(map));
    }

    @Test
    public void testObjectWriterWithNode() throws Exception
    {
        ObjectWriter W = MAPPER.writer();
        assertNotNull(W.jsonNodeFactory());
        ObjectNode stuff = W.createObjectNode();
        stuff.put("a", 5);
        ObjectWriter writer = MAPPER.writerFor(JsonNode.class);
        String json = writer.writeValueAsString(stuff);
        assertEquals(a2q("{'a':5}"), json);

        assertTrue(W.createArrayNode().isArray());
    }

    @Test
    public void testPolymorphicWithTyping() throws Exception
    {
        ObjectWriter writer = MAPPER.writerFor(PolyBase.class);
        String json;

        json = writer.writeValueAsString(new ImplA(3));
        assertEquals(a2q("{'type':'A','value':3}"), json);
        json = writer.writeValueAsString(new ImplB(-5));
        assertEquals(a2q("{'type':'B','b':-5}"), json);
    }

    @Test
    public void testForNoType() throws Exception
    {
        // Just for code coverage (branches)
        assertNotNull(MAPPER.writerFor((Class<?>) null));
        assertNotNull(MAPPER.writerFor((JavaType) null));
        assertNotNull(MAPPER.writerFor((TypeReference<?>) null));
    }

    @Test
    public void testNoPrefetch() throws Exception
    {
        ObjectWriter w = MAPPER.writer()
                .without(SerializationFeature.EAGER_SERIALIZER_FETCH);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        w.writeValue(out, 3);
        out.close();
        assertEquals("3", utf8String(out));
    }

    @Test
    public void testWithCloseCloseable() throws Exception
    {
        ObjectWriter w = MAPPER.writer()
                .with(SerializationFeature.CLOSE_CLOSEABLE);
        assertTrue(w.isEnabled(SerializationFeature.CLOSE_CLOSEABLE));
        CloseableValue input = new CloseableValue();
        assertFalse(input.closed);
        byte[] json = w.writeValueAsBytes(input);
        assertNotNull(json);
        assertTrue(input.closed);
        input.close();
        
        // and via explicitly passed generator
        JsonGenerator g = MAPPER.createGenerator(new StringWriter());
        input = new CloseableValue();
        assertFalse(input.closed);
        w.writeValue(g, input);
        assertTrue(input.closed);
        g.close();
        input.close();
    }

    @Test
    public void testViewSettings() throws Exception
    {
        ObjectWriter w = MAPPER.writer();
        ObjectWriter newW = w.withView(String.class);
        assertNotSame(w, newW);
        assertSame(newW, newW.withView(String.class));

        // Avoid using the default Locale so that a new ObjectWriter will be
        // created when calling `with(Locale)`.
        Locale newLocale = notTheDefaultLocale();

        newW = w.with(newLocale);
        assertNotSame(w, newW);
        assertSame(newW, newW.with(newLocale));
    }

    // [databind#1687]: Verify that `ObjectWriter.valueToTree()` respects `@JsonView`
    @Test
    public void testValueToTreeWithView() throws Exception
    {
        ViewBean input = new ViewBean();

        // ViewA: should include "a" but not "b"
        JsonNode treeA = MAPPER.writerWithView(ViewA.class).valueToTree(input);
        assertTrue(treeA.has("a"));
        assertFalse(treeA.has("b"));

        // ViewB: should include "b" but not "a"
        JsonNode treeB = MAPPER.writerWithView(ViewB.class).valueToTree(input);
        assertFalse(treeB.has("a"));
        assertTrue(treeB.has("b"));

        // Verify valueToTree matches writeValueAsString for same view
        ObjectWriter writerA = MAPPER.writerWithView(ViewA.class);
        assertEquals(MAPPER.readTree(writerA.writeValueAsString(input)),
                writerA.valueToTree(input));
    }

    private Locale notTheDefaultLocale() {
        return Arrays.stream(Locale.getAvailableLocales())
                .filter(locale -> !locale.equals(Locale.getDefault()))
                .findAny()
                .get();
    }

    @Test
    public void testMiscSettings() throws Exception
    {
        ObjectWriter w = MAPPER.writer();
        assertSame(MAPPER.tokenStreamFactory(), w.generatorFactory());
        assertFalse(w.hasPrefetchedSerializer());
        assertNotNull(w.typeFactory());

        ObjectWriter newW = w.with(Base64Variants.MODIFIED_FOR_URL);
        assertNotSame(w, newW);
        assertSame(newW, newW.with(Base64Variants.MODIFIED_FOR_URL));

        w = w.withAttributes(Collections.emptyMap());
        w = w.withAttribute("a", "b");
        assertEquals("b", w.getAttributes().getAttribute("a"));
        w = w.withoutAttribute("a");
        assertNull(w.getAttributes().getAttribute("a"));
    }

    @Test
    public void testRootValueSettings() throws Exception
    {
        ObjectWriter w = MAPPER.writer();

        // First, root name:
        ObjectWriter newW = w.withRootName("foo");
        assertNotSame(w, newW);
        assertSame(newW, newW.withRootName(PropertyName.construct("foo")));
        w = newW;
        newW = w.withRootName((String) null);
        assertNotSame(w, newW);
        assertSame(newW, newW.withRootName((PropertyName) null));

        // Then root value separator

        w = w.withRootValueSeparator(new SerializedString(","));
        assertSame(w, w.withRootValueSeparator(new SerializedString(",")));
        assertSame(w, w.withRootValueSeparator(","));

         newW = w.withRootValueSeparator("/");
        assertNotSame(w, newW);
        assertSame(newW, newW.withRootValueSeparator("/"));

        newW = w.withRootValueSeparator((String) null);
        assertNotSame(w, newW);

        newW = w.withRootValueSeparator((SerializableString) null);
        assertNotSame(w, newW);
    }

    @Test
    public void testFeatureSettings() throws Exception
    {
        ObjectWriter w = MAPPER.writer();
        assertFalse(w.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES));
        assertFalse(w.isEnabled(StreamWriteFeature.STRICT_DUPLICATE_DETECTION));
        ObjectWriter newW = w.with(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS,
                SerializationFeature.INDENT_OUTPUT);
        assertNotSame(w, newW);
        assertTrue(newW.isEnabled(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS));
        assertTrue(newW.isEnabled(SerializationFeature.INDENT_OUTPUT));
        assertSame(newW, newW.with(SerializationFeature.INDENT_OUTPUT));
        assertSame(newW, newW.withFeatures(SerializationFeature.INDENT_OUTPUT));

        newW = w.withFeatures(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS,
                SerializationFeature.INDENT_OUTPUT);
        assertNotSame(w, newW);

        newW = w.without(SerializationFeature.FAIL_ON_EMPTY_BEANS,
                SerializationFeature.EAGER_SERIALIZER_FETCH);
        assertNotSame(w, newW);
        assertFalse(newW.isEnabled(SerializationFeature.FAIL_ON_EMPTY_BEANS));
        assertFalse(newW.isEnabled(SerializationFeature.EAGER_SERIALIZER_FETCH));
        assertSame(newW, newW.without(SerializationFeature.FAIL_ON_EMPTY_BEANS));
        assertSame(newW, newW.withoutFeatures(SerializationFeature.FAIL_ON_EMPTY_BEANS));

        assertNotSame(w, w.withoutFeatures(SerializationFeature.FAIL_ON_EMPTY_BEANS,
                SerializationFeature.EAGER_SERIALIZER_FETCH));
    }

    @Test
    public void testStreamWriteFeatures() throws Exception
    {
        ObjectWriter w = MAPPER.writer();
        assertNotSame(w, w.with(JsonWriteFeature.ESCAPE_NON_ASCII));
        assertNotSame(w, w.withFeatures(JsonWriteFeature.ESCAPE_NON_ASCII));
        assertSame(w, w.without(JsonWriteFeature.ESCAPE_NON_ASCII));
        assertSame(w, w.withoutFeatures(JsonWriteFeature.ESCAPE_NON_ASCII));
        
        assertTrue(w.isEnabled(StreamWriteFeature.AUTO_CLOSE_TARGET));
        assertNotSame(w, w.without(StreamWriteFeature.AUTO_CLOSE_TARGET));
        assertNotSame(w, w.withoutFeatures(StreamWriteFeature.AUTO_CLOSE_TARGET));
        assertSame(w, w.with(StreamWriteFeature.AUTO_CLOSE_TARGET));
        assertSame(w, w.withFeatures(StreamWriteFeature.AUTO_CLOSE_TARGET));
    }

    @Test
    public void testDatatypeFeatures() throws Exception
    {
        ObjectWriter w = MAPPER.writer();

        assertNotNull(w.withFeatures(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS,
                EnumFeature.WRITE_ENUM_KEYS_USING_INDEX));
        assertNotNull(w.withoutFeatures(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS,
                EnumFeature.WRITE_ENUM_KEYS_USING_INDEX));
    }

    /*
    /**********************************************************
    /* Test methods, failures
    /**********************************************************
     */

    @Test
    public void testArgumentChecking() throws Exception
    {
        final ObjectWriter w = MAPPER.writer();
        try {
            w.acceptJsonFormatVisitor((JavaType) null, null);
            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            verifyException(e, a2q("argument 'type' is null"));
        }
    }

    @Test
    public void testSchema() throws Exception
    {
        FormatSchema schema = new BogusSchema();
        try {
            MAPPER.writer(schema);
            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            verifyException(e, "Cannot use FormatSchema");
        }
        try {
            MAPPER.writerFor(String.class)
                .with(new BogusSchema());
            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            verifyException(e, "Cannot use FormatSchema");
        }

        // But this is ok:
        assertNotNull(MAPPER.writer((FormatSchema) null));
    }

    /*
    /**********************************************************
    /* Test methods, output variants
    /**********************************************************
     */

    @Test
    public void createGeneratorVariants() throws Exception
    {
        final ObjectWriter W = MAPPER.writer();
        verifyWrites(tempDir, q("value"),
                out -> _writeString(W.createGenerator(out)),
                out -> _writeString(W.createGenerator(out)),
                f -> _writeString(W.createGenerator(f, JsonEncoding.UTF8)),
                p -> _writeString(W.createGenerator(p, JsonEncoding.UTF8)),
                w -> _writeString(W.createGenerator(w)));
    }

    private void _writeString(JsonGenerator g) {
        try (g) {
            g.writeString("value");
        }
    }

    @Test
    public void writeValueVariants() throws Exception
    {
        final ObjectWriter W = MAPPER.writer();
        verifyWrites(tempDir, q("value"),
                out -> W.writeValue(out, "value"),
                out -> W.writeValue(out, "value"),
                f -> W.writeValue(f, "value"),
                p -> W.writeValue(p, "value"),
                w -> W.writeValue(w, "value"));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonGenerator g = MAPPER.createGenerator(bytes)) {
            W.writeValue(g, "value");
            assertEquals(q("value"), utf8String(bytes));
        }
    }

    @Test
    public void writeValuesVariants() throws Exception
    {
        final ObjectWriter W = MAPPER.writer();
        verifyWrites(tempDir, q("value"),
                out -> _writeSequence(W.writeValues(out)),
                out -> _writeSequence(W.writeValues(out)),
                f -> _writeSequence(W.writeValues(f)),
                p -> _writeSequence(W.writeValues(p)),
                w -> _writeSequence(W.writeValues(w)));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonGenerator g = MAPPER.createGenerator(bytes)) {
            // written (and flushed) without closing SequenceWriter
            W.writeValues(g).write("value");
            assertEquals(q("value"), utf8String(bytes));
        }
    }

    @Test
    public void writeValuesAsArrayVariants() throws Exception
    {
        final ObjectWriter W = MAPPER.writer();
        verifyWrites(tempDir, a2q("['value']"),
                out -> _writeSequence(W.writeValuesAsArray(out)),
                out -> _writeSequence(W.writeValuesAsArray(out)),
                f -> _writeSequence(W.writeValuesAsArray(f)),
                p -> _writeSequence(W.writeValuesAsArray(p)),
                w -> _writeSequence(W.writeValuesAsArray(w)));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonGenerator g = MAPPER.createGenerator(bytes)) {
            _writeSequence(W.writeValuesAsArray(g));
        }
        assertEquals(a2q("['value']"), utf8String(bytes));
    }

    private void _writeSequence(SequenceWriter w) {
        try (w) {
            w.write("value");
            w.flush();
        }
    }

    @Test
    public void nullArgumentsFail() throws Exception
    {
        final ObjectWriter w = MAPPER.writer();

        assertNullArgFails(() -> w.createGenerator((OutputStream) null));
        assertNullArgFails(() -> w.createGenerator((OutputStream) null, null));
        assertNullArgFails(() -> w.createGenerator((DataOutput) null));
        assertNullArgFails(() -> w.createGenerator((Path) null, null));
        assertNullArgFails(() -> w.createGenerator((File) null, null));
        assertNullArgFails(() -> w.createGenerator((Writer) null));

        assertNullArgFails(() -> w.writeValue((OutputStream) null, null));
        assertNullArgFails(() -> w.writeValue((DataOutput) null, null));
        assertNullArgFails(() -> w.writeValue((Path) null, null));
        assertNullArgFails(() -> w.writeValue((File) null, null));
        assertNullArgFails(() -> w.writeValue((Writer) null, null));
        assertNullArgFails(() -> w.writeValue((JsonGenerator) null, null));

        assertNullArgFails(() -> w.writeValues((OutputStream) null));
        assertNullArgFails(() -> w.writeValues((DataOutput) null));
        assertNullArgFails(() -> w.writeValues((Path) null));
        assertNullArgFails(() -> w.writeValues((File) null));
        assertNullArgFails(() -> w.writeValues((Writer) null));
        assertNullArgFails(() -> w.writeValues((JsonGenerator) null));

        assertNullArgFails(() -> w.writeValuesAsArray((OutputStream) null));
        assertNullArgFails(() -> w.writeValuesAsArray((DataOutput) null));
        assertNullArgFails(() -> w.writeValuesAsArray((Path) null));
        assertNullArgFails(() -> w.writeValuesAsArray((File) null));
        assertNullArgFails(() -> w.writeValuesAsArray((Writer) null));
        assertNullArgFails(() -> w.writeValuesAsArray((JsonGenerator) null));
    }
}
