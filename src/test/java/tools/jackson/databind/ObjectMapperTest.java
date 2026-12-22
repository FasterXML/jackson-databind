package tools.jackson.databind;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.core.*;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.core.type.ResolvedType;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.MinimalPrettyPrinter;
import tools.jackson.databind.cfg.DeserializationContexts;
import tools.jackson.databind.cfg.SerializationContexts;
import tools.jackson.databind.deser.DeserializerCache;
import tools.jackson.databind.introspect.JacksonAnnotationIntrospector;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.*;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.MockDataInput;
import tools.jackson.databind.type.SimpleType;

import static org.junit.jupiter.api.Assertions.*;

public class ObjectMapperTest extends DatabindTestUtil
{
    static class Bean {
        int value = 3;

        public void setX(int v) { value = v; }

        protected Bean() { }
        public Bean(int v) { value = v; }
    }

    static class EmptyBean { }

    @SuppressWarnings("serial")
    static class MyAnnotationIntrospector extends JacksonAnnotationIntrospector { }

    // for [databind#689]
    @SuppressWarnings("serial")
    static class FooPrettyPrinter extends MinimalPrettyPrinter {
        public FooPrettyPrinter() {
            super(" /*foo*/ ");
        }

        @Override
        public void writeArrayValueSeparator(JsonGenerator g)
        {
            g.writeRaw(" , ");
        }
    }

    static class CloseableValue implements Closeable
    {
        public int x;

        public boolean closed;

        @Override
        public void close() throws IOException {
            closed = true;
        }
    }

    private final JsonMapper MAPPER = newJsonMapper();

    @TempDir
    Path tempDir;

    /*
    /**********************************************************************
    /* Test methods, config
    /**********************************************************************
     */

    @Test
    public void testFeatureDefaults()
    {
        assertTrue(MAPPER.isEnabled(TokenStreamFactory.Feature.CANONICALIZE_PROPERTY_NAMES));
        assertTrue(MAPPER.isEnabled(JsonWriteFeature.QUOTE_PROPERTY_NAMES));
        assertTrue(MAPPER.isEnabled(StreamReadFeature.AUTO_CLOSE_SOURCE));
        assertTrue(MAPPER.isEnabled(StreamWriteFeature.AUTO_CLOSE_TARGET));
        assertFalse(MAPPER.isEnabled(JsonWriteFeature.ESCAPE_NON_ASCII));
        assertTrue(MAPPER.isEnabled(JsonWriteFeature.WRITE_NAN_AS_STRINGS));
        JsonMapper mapper = JsonMapper.builder()
                .disable(StreamWriteFeature.FLUSH_PASSED_TO_STREAM)
                .disable(JsonWriteFeature.WRITE_NAN_AS_STRINGS)
                .build();
        assertFalse(mapper.isEnabled(StreamWriteFeature.FLUSH_PASSED_TO_STREAM));
        assertFalse(mapper.isEnabled(JsonWriteFeature.WRITE_NAN_AS_STRINGS));
    }

    @Test
    public void testRebuild()
    {
        ObjectMapper legacyMapper = new ObjectMapper();
        assertNotNull(legacyMapper.version());
        assertNotNull(legacyMapper.tokenStreamFactory());
        assertNotSame(legacyMapper, legacyMapper.rebuild().build());

        JsonMapper newMapper = JsonMapper.builder().build();
        assertNotNull(newMapper.version());
        assertNotNull(newMapper.tokenStreamFactory());
        assertNotSame(newMapper, newMapper.rebuild().build());
    }

    @Test
    public void testProps()
    {
        // should have default factory
        assertNotNull(MAPPER.getNodeFactory());
        JsonNodeFactory nf = new JsonNodeFactory();
        JsonMapper m = JsonMapper.builder()
                .nodeFactory(nf)
                .build();
        assertNull(m.getInjectableValues());
        assertSame(nf, m.getNodeFactory());
    }

    // Test to ensure that we can check property ordering defaults...
    @Test
    public void testConfigForPropertySorting() throws Exception
    {
        ObjectMapper m = newJsonMapper();

        // sort-alphabetically is disabled by default:
        assertEquals(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY.enabledByDefault(),
                m.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertEquals(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST.enabledByDefault(),
                m.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));

        SerializationConfig sc = m.serializationConfig();
        assertEquals(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY.enabledByDefault(),
                sc.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertEquals(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY.enabledByDefault(),
                sc.shouldSortPropertiesAlphabetically());
        assertEquals(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST.enabledByDefault(),
                sc.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));

        DeserializationConfig dc = m.deserializationConfig();
        assertEquals(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY.enabledByDefault(),
                dc.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertEquals(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY.enabledByDefault(),
                dc.shouldSortPropertiesAlphabetically());
        assertEquals(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST.enabledByDefault(),
                dc.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));

        // but when enabled, should be visible:
        m = jsonMapperBuilder()
                .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .disable(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST)
                .build();
        assertTrue(m.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertFalse(m.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));
        sc = m.serializationConfig();
        assertTrue(sc.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertTrue(sc.shouldSortPropertiesAlphabetically());
        assertFalse(sc.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));
        dc = m.deserializationConfig();
        // and not just via SerializationConfig, but also via DeserializationConfig
        assertTrue(dc.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertTrue(dc.shouldSortPropertiesAlphabetically());
        assertFalse(dc.isEnabled(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST));
    }

    /*
    /**********************************************************************
    /* Test methods, other
    /**********************************************************************
     */
    
    @Test
    public void testDeserializationContextCache() throws Exception
    {
        ObjectMapper m = newJsonMapper();
        final String JSON = "{ \"x\" : 3 }";

        DeserializationContexts.DefaultImpl dc = (DeserializationContexts.DefaultImpl) m._deserializationContexts;
        DeserializerCache cache = dc.cacheForTests();

        assertEquals(0, cache.cachedDeserializersCount());
        // and then should get one constructed for:
        Bean bean = m.readValue(JSON, Bean.class);
        assertNotNull(bean);
        // Since 2.6, serializer for int also cached:
        assertEquals(2, cache.cachedDeserializersCount());
        cache.flushCachedDeserializers();
        assertEquals(0, cache.cachedDeserializersCount());

        // 07-Nov-2014, tatu: As per [databind#604] verify that Maps also get cached
        m = new ObjectMapper();
        dc = (DeserializationContexts.DefaultImpl) m._deserializationContexts;
        cache = dc.cacheForTests();

        List<?> stuff = m.readValue("[ ]", List.class);
        assertNotNull(stuff);
        // may look odd, but due to "Untyped" deserializer thing, we actually have
        // 4 deserializers (int, List<?>, Map<?,?>, Object)
        assertEquals(4, cache.cachedDeserializersCount());
    }

    // For [databind#689]
    @Test
    public void testCustomDefaultPrettyPrinter() throws Exception
    {
        final int[] input = new int[] { 1, 2 };

        JsonMapper vanilla = newJsonMapper();

        // without anything else, compact:
        assertEquals("[1,2]", vanilla.writeValueAsString(input));
        assertEquals("[1,2]", vanilla.writer().writeValueAsString(input));

        // or with default, get... defaults:
        JsonMapper m = JsonMapper.builder()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .build();
        assertEquals("[ 1, 2 ]", m.writeValueAsString(input));
        assertEquals("[ 1, 2 ]", vanilla.writerWithDefaultPrettyPrinter().writeValueAsString(input));
        assertEquals("[ 1, 2 ]", vanilla.writer().withDefaultPrettyPrinter().writeValueAsString(input));

        // but then with our custom thingy...
        m = JsonMapper.builder()
                .defaultPrettyPrinter(new FooPrettyPrinter())
                .enable(SerializationFeature.INDENT_OUTPUT)
                .build();
        assertEquals("[1 , 2]", m.writeValueAsString(input));
        assertEquals("[1 , 2]", m.writerWithDefaultPrettyPrinter().writeValueAsString(input));
        assertEquals("[1 , 2]", m.writer().withDefaultPrettyPrinter().writeValueAsString(input));

        // and yet, can disable too
        assertEquals("[1,2]", m.writer().without(SerializationFeature.INDENT_OUTPUT)
                .writeValueAsString(input));
    }

    @Test
    public void testDataOutputViaMapper() throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectNode input = MAPPER.createObjectNode();
        input.put("a", 1);
        final String exp = "{\"a\":1}";
        try (DataOutputStream data = new DataOutputStream(bytes)) {
            MAPPER.writeValue((DataOutput) data, input);
        }
        assertEquals(exp, bytes.toString(StandardCharsets.UTF_8));

        // and also via ObjectWriter...
        bytes.reset();
        try (DataOutputStream data = new DataOutputStream(bytes)) {
            MAPPER.writer().writeValue((DataOutput) data, input);
        }
        assertEquals(exp, bytes.toString(StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testDataInputViaMapper() throws Exception
    {
        DataInput input = new MockDataInput("{\"a\":1, \"b\":[1, 2, 3]}");
        Map<String,Object> map = (Map<String,Object>) MAPPER.readValue(input, Map.class);
        assertEquals(1, map.get("a"));

        input = new MockDataInput("{\"a\":1, \"b\": [1, true]}");
        // and via ObjectReader
        map = MAPPER.readerFor(Map.class)
                .readValue(input);
        assertEquals(1, map.get("a"));

        input = new MockDataInput("{\"a\":1, \"b\": [\"abc\"]}");
        JsonNode n = MAPPER.readerFor(Map.class)
                .readTree(input);
        assertNotNull(n);
    }

    @Test
    public void testRegisterDependentModules() {

        final SimpleModule secondModule = new SimpleModule() {
            @Override
            public Object getRegistrationId() {
                return "dep1";
            }
        };

        final SimpleModule thirdModule = new SimpleModule() {
            @Override
            public Object getRegistrationId() {
                return "dep2";
            }
        };

        final SimpleModule mainModule = new SimpleModule() {
            @Override
            public Iterable<? extends JacksonModule> getDependencies() {
                return Arrays.asList(secondModule, thirdModule);
            }

            @Override
            public Object getRegistrationId() {
                return "main";
            }
        };

        ObjectMapper objectMapper = jsonMapperBuilder()
                .addModule(mainModule)
                .build();

        Collection<JacksonModule> mods = objectMapper.registeredModules();
        List<Object> ids = mods.stream().map(mod -> mod.getRegistrationId())
                .toList();
        assertEquals(Arrays.asList("dep1", "dep2", "main"), ids);
    }

    // [databind#5941]: transitive (multi-level) module dependencies must all be registered
    @Test
    public void testRegisterTransitiveModuleDependencies() {
        final SimpleModule moduleA = new SimpleModule() {
            @Override
            public Object getRegistrationId() { return "A"; }
        };
        final SimpleModule moduleB = new SimpleModule() {
            @Override
            public Iterable<? extends JacksonModule> getDependencies() {
                return Arrays.asList(moduleA);
            }
            @Override
            public Object getRegistrationId() { return "B"; }
        };
        final SimpleModule moduleC = new SimpleModule() {
            @Override
            public Iterable<? extends JacksonModule> getDependencies() {
                return Arrays.asList(moduleB);
            }
            @Override
            public Object getRegistrationId() { return "C"; }
        };

        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(moduleC)
                .build();

        List<Object> ids = mapper.registeredModules().stream()
                .map(JacksonModule::getRegistrationId)
                .toList();
        assertEquals(Arrays.asList("A", "B", "C"), ids);
    }

    @Test
    public void testHasExplicitTimeZone() throws Exception
    {
        final TimeZone DEFAULT_TZ = TimeZone.getTimeZone("UTC");

        // By default, not explicitly set
        assertFalse(MAPPER.serializationConfig().hasExplicitTimeZone());
        assertFalse(MAPPER.deserializationConfig().hasExplicitTimeZone());
        assertEquals(DEFAULT_TZ, MAPPER.serializationConfig().getTimeZone());
        assertEquals(DEFAULT_TZ, MAPPER.deserializationConfig().getTimeZone());
        assertFalse(MAPPER.reader().getConfig().hasExplicitTimeZone());
        assertFalse(MAPPER.writer().getConfig().hasExplicitTimeZone());

        final TimeZone TZ = TimeZone.getTimeZone("GMT+4");

        // should be able to set it via mapper
        ObjectMapper mapper = JsonMapper.builder()
                .defaultTimeZone(TZ)
                .build();
        assertSame(TZ, mapper.serializationConfig().getTimeZone());
        assertSame(TZ, mapper.deserializationConfig().getTimeZone());
        assertTrue(mapper.serializationConfig().hasExplicitTimeZone());
        assertTrue(mapper.deserializationConfig().hasExplicitTimeZone());
        assertTrue(mapper.reader().getConfig().hasExplicitTimeZone());
        assertTrue(mapper.writer().getConfig().hasExplicitTimeZone());

        // ... as well as via ObjectReader/-Writer
        {
            final ObjectReader r = MAPPER.reader().with(TZ);
            assertTrue(r.getConfig().hasExplicitTimeZone());
            assertSame(TZ, r.getConfig().getTimeZone());
            final ObjectWriter w = MAPPER.writer().with(TZ);
            assertTrue(w.getConfig().hasExplicitTimeZone());
            assertSame(TZ, w.getConfig().getTimeZone());

            // but can also remove explicit definition
            final ObjectReader r2 = r.with((TimeZone) null);
            assertFalse(r2.getConfig().hasExplicitTimeZone());
            assertEquals(DEFAULT_TZ, r2.getConfig().getTimeZone());
            final ObjectWriter w2 = w.with((TimeZone) null);
            assertFalse(w2.getConfig().hasExplicitTimeZone());
            assertEquals(DEFAULT_TZ, w2.getConfig().getTimeZone());
        }
    }

    /*
    /**********************************************************************
    /* Test methods, input/output variants: [databind#2013] (and other similar)
    /**********************************************************************
     */

    @Test
    public void createParserVariants() throws Exception
    {
        final String JSON = q("value");
        final Path path = tempFile(tempDir, JSON);

        _verifyParser(MAPPER.createParser(new ByteArrayInputStream(utf8Bytes(JSON))));
        _verifyParser(MAPPER.createParser(path.toFile()));
        _verifyParser(MAPPER.createParser(path));
        _verifyParser(MAPPER.createParser(new StringReader(JSON)));
        _verifyParser(MAPPER.createParser(utf8Bytes(JSON)));
        _verifyParser(MAPPER.createParser(JSON));
        _verifyParser(MAPPER.createParser(JSON.toCharArray()));
        _verifyParser(MAPPER.createParser(new MockDataInput(JSON)));
    }

    private void _verifyParser(JsonParser p) {
        try (p) {
            assertEquals("value", p.nextStringValue());
        }
    }

    @Test
    public void createGeneratorVariants() throws Exception
    {
        verifyWrites(tempDir, q("value"),
                out -> _writeString(MAPPER.createGenerator(out)),
                out -> _writeString(MAPPER.createGenerator(out)),
                f -> _writeString(MAPPER.createGenerator(f, JsonEncoding.UTF8)),
                p -> _writeString(MAPPER.createGenerator(p, JsonEncoding.UTF8)),
                w -> _writeString(MAPPER.createGenerator(w)));
    }

    private void _writeString(JsonGenerator g) {
        try (g) {
            g.writeString("value");
        }
    }

    @Test
    public void readTreeVariants() throws Exception
    {
        final String JSON = q("value");
        final byte[] BYTES = utf8Bytes(JSON);
        final Path path = tempFile(tempDir, JSON);

        assertEquals("value", MAPPER.readTree(new ByteArrayInputStream(BYTES)).stringValue());
        assertEquals("value", MAPPER.readTree(path.toFile()).stringValue());
        assertEquals("value", MAPPER.readTree(path).stringValue());
        assertEquals("value", MAPPER.readTree(new StringReader(JSON)).stringValue());
        assertEquals("value", MAPPER.readTree(BYTES).stringValue());
        assertEquals("value", MAPPER.readTree(BYTES, 0, BYTES.length).stringValue());
        assertEquals("value", MAPPER.readTree(JSON).stringValue());
    }

    @Test
    public void readValueVariants() throws Exception
    {
        final String JSON = q("value");
        final byte[] BYTES = utf8Bytes(JSON);
        final Path path = tempFile(tempDir, JSON);
        final JavaType TYPE = MAPPER.constructType(String.class);
        final TypeReference<String> TYPE_REF = new TypeReference<String>() {};

        assertEquals("value", MAPPER.readValue(new ByteArrayInputStream(BYTES), String.class));
        assertEquals("value", MAPPER.readValue(new ByteArrayInputStream(BYTES), TYPE));
        assertEquals("value", MAPPER.readValue(new ByteArrayInputStream(BYTES), TYPE_REF));

        assertEquals("value", MAPPER.readValue(path.toFile(), String.class));
        assertEquals("value", MAPPER.readValue(path.toFile(), TYPE));
        assertEquals("value", MAPPER.readValue(path.toFile(), TYPE_REF));

        assertEquals("value", MAPPER.readValue(path, String.class));
        assertEquals("value", MAPPER.readValue(path, TYPE));
        assertEquals("value", MAPPER.readValue(path, TYPE_REF));

        assertEquals("value", MAPPER.readValue(new StringReader(JSON), String.class));
        assertEquals("value", MAPPER.readValue(new StringReader(JSON), TYPE));
        assertEquals("value", MAPPER.readValue(new StringReader(JSON), TYPE_REF));

        assertEquals("value", MAPPER.readValue(BYTES, String.class));
        assertEquals("value", MAPPER.readValue(BYTES, TYPE));
        assertEquals("value", MAPPER.readValue(BYTES, TYPE_REF));
        assertEquals("value", MAPPER.readValue(BYTES, 0, BYTES.length, String.class));
        assertEquals("value", MAPPER.readValue(BYTES, 0, BYTES.length, SimpleType.constructUnsafe(String.class)));
        assertEquals("value", MAPPER.readValue(BYTES, 0, BYTES.length, TYPE_REF));

        assertEquals("value", MAPPER.readValue(JSON, String.class));
        assertEquals("value", MAPPER.readValue(JSON, TYPE));
        assertEquals("value", MAPPER.readValue(JSON, TYPE_REF));

        assertEquals("value", MAPPER.readValue(new MockDataInput(BYTES), String.class));
        assertEquals("value", MAPPER.readValue(new MockDataInput(BYTES), TYPE));
        assertEquals("value", MAPPER.readValue(new MockDataInput(BYTES), TYPE_REF));

        try (JsonParser p = MAPPER.createParser(JSON)) {
            assertEquals("value", MAPPER.readValue(p, String.class));
        }
        try (JsonParser p = MAPPER.createParser(JSON)) {
            assertEquals("value", MAPPER.readValue(p, TYPE));
        }
        try (JsonParser p = MAPPER.createParser(JSON)) {
            assertEquals("value", MAPPER.readValue(p, (ResolvedType) TYPE));
        }
        try (JsonParser p = MAPPER.createParser(JSON)) {
            assertEquals("value", MAPPER.readValue(p, TYPE_REF));
        }
    }

    @Test
    public void writeValueVariants() throws Exception
    {
        verifyWrites(tempDir, q("value"),
                out -> MAPPER.writeValue(out, "value"),
                out -> MAPPER.writeValue(out, "value"),
                f -> MAPPER.writeValue(f, "value"),
                p -> MAPPER.writeValue(p, "value"),
                w -> MAPPER.writeValue(w, "value"));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonGenerator g = MAPPER.createGenerator(bytes)) {
            MAPPER.writeValue(g, "value");
            // written (and flushed) without closing generator
            assertEquals(q("value"), utf8String(bytes));
        }
    }

    @SuppressWarnings("rawtypes")
    @Test
    public void nullArgumentsFail() throws Exception
    {
        final ObjectMapper m = MAPPER;

        assertNullArgFails(() -> m.createParser((InputStream) null));
        assertNullArgFails(() -> m.createParser((DataInput) null));
        assertNullArgFails(() -> m.createParser((Path) null));
        assertNullArgFails(() -> m.createParser((File) null));
        assertNullArgFails(() -> m.createParser((Reader) null));
        assertNullArgFails(() -> m.createParser((String) null));
        assertNullArgFails(() -> m.createParser((byte[]) null));
        assertNullArgFails(() -> m.createParser((byte[]) null, -1, -1));
        assertNullArgFails(() -> m.createParser((char[]) null));
        assertNullArgFails(() -> m.createParser((char[]) null, -1, -1));

        assertNullArgFails(() -> m.createGenerator((OutputStream) null));
        assertNullArgFails(() -> m.createGenerator((OutputStream) null, null));
        assertNullArgFails(() -> m.createGenerator((DataOutput) null));
        assertNullArgFails(() -> m.createGenerator((Path) null, null));
        assertNullArgFails(() -> m.createGenerator((File) null, null));
        assertNullArgFails(() -> m.createGenerator((Writer) null));

        assertNullArgFails(() -> m.readTree((InputStream) null));
        assertNullArgFails(() -> m.readTree((Path) null));
        assertNullArgFails(() -> m.readTree((File) null));
        assertNullArgFails(() -> m.readTree((Reader) null));
        assertNullArgFails(() -> m.readTree((String) null));
        assertNullArgFails(() -> m.readTree((byte[]) null));
        assertNullArgFails(() -> m.readTree((byte[]) null, -1, -1));

        final JavaType MAP_TYPE = SimpleType.constructUnsafe(Map.class);
        final TypeReference<Map> MAP_REF = new TypeReference<Map>() {};
        assertNullArgFails(() -> m.readValue((InputStream) null, Map.class));
        assertNullArgFails(() -> m.readValue((InputStream) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((InputStream) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((DataInput) null, Map.class));
        assertNullArgFails(() -> m.readValue((DataInput) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((DataInput) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((Path) null, Map.class));
        assertNullArgFails(() -> m.readValue((Path) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((Path) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((File) null, Map.class));
        assertNullArgFails(() -> m.readValue((File) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((File) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((Reader) null, Map.class));
        assertNullArgFails(() -> m.readValue((Reader) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((Reader) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((String) null, Map.class));
        assertNullArgFails(() -> m.readValue((String) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((String) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((JsonParser) null, Map.class));
        assertNullArgFails(() -> m.readValue((JsonParser) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((JsonParser) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((byte[]) null, Map.class));
        assertNullArgFails(() -> m.readValue((byte[]) null, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((byte[]) null, MAP_REF));
        assertNullArgFails(() -> m.readValue((byte[]) null, -1, -1, Map.class));
        assertNullArgFails(() -> m.readValue((byte[]) null, -1, -1, MAP_TYPE));
        assertNullArgFails(() -> m.readValue((byte[]) null, -1, -1, MAP_REF));

        assertNullArgFails(() -> m.writeValue((OutputStream) null, null));
        assertNullArgFails(() -> m.writeValue((DataOutput) null, null));
        assertNullArgFails(() -> m.writeValue((Path) null, null));
        assertNullArgFails(() -> m.writeValue((File) null, null));
        assertNullArgFails(() -> m.writeValue((Writer) null, null));
        assertNullArgFails(() -> m.writeValue((JsonGenerator) null, null));
    }

    /**
     * Verifies that {@link ObjectMapper} can read from and write to {@link Path}s
     * whose {@link Path#getFileSystem()} is not the {@linkplain FileSystems#getDefault() default file system}.
     */
    @Test
    public void readValueWriteValuePathNonDefaultFileSystem() throws IOException {
        Path zipFile = Files.createTempFile(tempDir, "", ".zip");
        // write an empty zip archive to the temp file
        try (OutputStream out = Files.newOutputStream(zipFile);
             ZipOutputStream zipped = new ZipOutputStream(out)) {
        }

        // Open the empty zip archive as a file system.
        try (FileSystem zipFs = FileSystems.newFileSystem(zipFile, (ClassLoader) null)) {
            Path jsonFile = zipFs.getPath("/test.json");
            MAPPER.writeValue(jsonFile, "value");
            assertEquals(q("value"), Files.readString(jsonFile));
            assertEquals("value", MAPPER.readValue(jsonFile, String.class));
        }
    }

    /*
    /**********************************************************************
    /* Helper methods, shared with ObjectWriterTest
    /**********************************************************************
     */

    @FunctionalInterface
    interface OutputWrite<T> {
        void write(T target) throws Exception;
    }

    static Path tempFile(Path dir, String contents) throws IOException {
        return Files.writeString(Files.createTempFile(dir, "", ".json"), contents);
    }

    /**
     * Verifies that writing to each kind of output target produces expected content.
     */
    static void verifyWrites(Path dir, String exp,
            OutputWrite<OutputStream> toStream, OutputWrite<DataOutput> toDataOutput,
            OutputWrite<File> toFile, OutputWrite<Path> toPath, OutputWrite<Writer> toWriter)
        throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        toStream.write(bytes);
        assertEquals(exp, bytes.toString(StandardCharsets.UTF_8));

        bytes = new ByteArrayOutputStream();
        toDataOutput.write(new DataOutputStream(bytes));
        assertEquals(exp, bytes.toString(StandardCharsets.UTF_8));

        Path path = Files.createTempFile(dir, "", ".json");
        toFile.write(path.toFile());
        assertEquals(exp, Files.readString(path));

        path = Files.createTempFile(dir, "", ".json");
        toPath.write(path);
        assertEquals(exp, Files.readString(path));

        StringWriter w = new StringWriter();
        toWriter.write(w);
        assertEquals(exp, w.toString());
    }

    static void assertNullArgFails(Executable action)
    {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action);
        verifyException(e, "Argument \"");
        verifyException(e, "\" is null");
    }

    @Test
    public void testWithCloseCloseable() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(SerializationFeature.CLOSE_CLOSEABLE)
                .build();
        CloseableValue input = new CloseableValue();
        assertFalse(input.closed);
        byte[] json = mapper.writeValueAsBytes(input);
        assertNotNull(json);
        assertTrue(input.closed);

        // and diff overload
        input = new CloseableValue();
        StringWriter w = new StringWriter();
        try (JsonGenerator g = mapper.createGenerator(w)) {
            mapper.writeValue(g, input);
        }
        assertNotNull(w.toString());
        assertTrue(input.closed);
    }

    @Test
    public void testClearCaches() throws Exception
    {
        ObjectMapper m = newJsonMapper();

        // At first, ser/deser caches should be empty
        assertEquals(0, ((DeserializationContexts.DefaultImpl) m._deserializationContexts)
                .cacheForTests().cachedDeserializersCount());
        assertEquals(0, m._rootDeserializers.size());
        assertEquals(0, ((SerializationContexts.DefaultImpl) m._serializationContexts)
                .cacheForTests().size());

        // Serialize and deserialize to fill caches
        final String JSON = "{ \"x\" : 3 }";
        Bean bean = m.readValue(JSON, Bean.class);
        assertNotNull(bean);
        m.writeValueAsString("test");
        // Caches should not be empty any longer
        assertNotEquals(0, m._rootDeserializers.size());
        assertNotEquals(0, ((DeserializationContexts.DefaultImpl) m._deserializationContexts)
                .cacheForTests().cachedDeserializersCount());
        assertNotEquals(0, ((SerializationContexts.DefaultImpl)m._serializationContexts)
                .cacheForTests().size());

        // Clear caches
        m.clearCaches();

        // Caches should be empty
        assertEquals(0, ((DeserializationContexts.DefaultImpl) m._deserializationContexts)
                .cacheForTests().cachedDeserializersCount());
        assertEquals(0, m._rootDeserializers.size());
        assertEquals(0, ((SerializationContexts.DefaultImpl) m._serializationContexts)
                .cacheForTests().size());
    }
}
