package tools.jackson.databind;

import java.io.*;
import java.nio.file.Path;
import java.util.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.core.*;
import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.core.type.ResolvedType;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.cfg.ContextAttributes;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.node.*;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.TokenBuffer;

import static org.junit.jupiter.api.Assertions.*;

public class ObjectReaderTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    @TempDir
    Path tempDir;

    static class POJO {
        public Map<String, Object> name;
    }

    static class FilePerson {
        public String name;
    }

    /*
    /**********************************************************************
    /* Test methods, simple read/write with defaults
    /**********************************************************************
     */

    @Test
    public void testSimpleAltSources() throws Exception
    {
        final String JSON = "[1]";
        final byte[] BYTES = utf8Bytes(JSON);
        final Object EXP = Arrays.asList(1);
        try (JsonParser p = MAPPER.createParser(JSON)) {
            assertEquals(EXP, MAPPER
                    .readerFor(Object.class)
                    .readValue(p));
        }
        assertEquals(EXP, MAPPER
                .readerFor(Object.class)
                .readValue(BYTES));
        assertEquals(EXP, MAPPER
                .readerFor(Object.class)
                .readValue(BYTES, 0, BYTES.length));

        assertEquals(EXP, MAPPER
                .readerFor(Object.class)
                .readValue(JSON));
        assertEquals(EXP, MAPPER
                .readerFor(Object.class)
                .readValue(new StringReader(JSON)));
        
        // but also failure mode(s)
        try {
            MAPPER.readerFor(Object.class)
                .readValue(new byte[0]);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "No content to map due to end-of-input");
        }
    }

    // [databind#2693]: convenience read methods:
    @Test
    public void readerForContainerOf() throws Exception
    {
        Object value = MAPPER.readerForArrayOf(ABC.class)
                .readValue(a2q("[ 'A', 'C' ]"));
        assertEquals(ABC[].class, value.getClass());
        assertArrayEquals(new ABC[] { ABC.A, ABC.C }, (ABC[]) value);

        value = MAPPER.readerForListOf(ABC.class)
                .readValue(a2q("[ 'B', 'C' ]"));
        assertEquals(ArrayList.class, value.getClass());
        assertEquals(Arrays.asList(ABC.B, ABC.C), value);

        value = MAPPER.readerForMapOf(ABC.class)
                .readValue(a2q("{'key' : 'B' }"));
        assertEquals(LinkedHashMap.class, value.getClass());
        assertEquals(Collections.singletonMap("key", ABC.B), value);
    }

    /*
    /**********************************************************************
    /* Test methods, some alternative JSON settings
    /**********************************************************************
     */

    @Test
    public void testJsonReadFeaturesComments() throws Exception
    {
        final String JSON = "[ /* foo */ 7 ]";
        // default won't accept comments, let's change that:
        ObjectReader reader = MAPPER.readerFor(int[].class)
                .with(JsonReadFeature.ALLOW_JAVA_COMMENTS);

        int[] value = reader.readValue(JSON);
        assertNotNull(value);
        assertEquals(1, value.length);
        assertEquals(7, value[0]);

        // but also can go back
        try {
            reader.without(JsonReadFeature.ALLOW_JAVA_COMMENTS).readValue(JSON);
            fail("Should not have passed");
        } catch (StreamReadException e) {
            verifyException(e, "Unexpected character");
            verifyException(e, "maybe a (non-standard) comment");
        }
    }

    @Test
    public void testJsonReadFeaturesCtrlChars() throws Exception
    {
        String FIELD = "a\tb";
        String VALUE = "\t";
        String JSON = "{ "+q(FIELD)+" : "+q(VALUE)+"}";
        Map<?, ?> result;

        // First: by default, unescaped control characters should not work
        try {
            result = MAPPER.readValue(JSON, Map.class);
            fail("Should not pass with defaylt settings");
        } catch (StreamReadException e) {
            verifyException(e, "Illegal unquoted character");
        }

        // But both ObjectReader:
        result = MAPPER.readerFor(Map.class)
                .with(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
                .readValue(JSON);
        assertEquals(1, result.size());

        // and new mapper should work
        ObjectMapper mapper2 = JsonMapper.builder()
                .enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
                .build();
        result = mapper2.readerFor(Map.class)
                .readValue(JSON);
        assertEquals(1, result.size());
    }

    /*
    /**********************************************************************
    /* Test methods, config setting verification
    /**********************************************************************
     */

    @Test
    public void featureSettings() throws Exception
    {
        ObjectReader r = MAPPER.reader();
        assertFalse(r.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES));

        r = r.withoutFeatures(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES,
                DeserializationFeature.FAIL_ON_INVALID_SUBTYPE);
        assertFalse(r.isEnabled(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES));
        assertFalse(r.isEnabled(DeserializationFeature.FAIL_ON_INVALID_SUBTYPE));
        r = r.withFeatures(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES,
                DeserializationFeature.FAIL_ON_INVALID_SUBTYPE);
        assertTrue(r.isEnabled(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES));
        assertTrue(r.isEnabled(DeserializationFeature.FAIL_ON_INVALID_SUBTYPE));

        // alternative method too... can't recall why two
        assertSame(r, r.with(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES,
                DeserializationFeature.FAIL_ON_INVALID_SUBTYPE));

        // and another one
        assertSame(r, r.with(r.getConfig()));

        // StreamReadFeatures
        r = MAPPER.reader();
        assertFalse(r.isEnabled(StreamReadFeature.IGNORE_UNDEFINED));
        ObjectReader r2 = r.with(StreamReadFeature.IGNORE_UNDEFINED);
        assertTrue(r2.isEnabled(StreamReadFeature.IGNORE_UNDEFINED));
        ObjectReader r3 = r2.without(StreamReadFeature.IGNORE_UNDEFINED);
        assertFalse(r3.isEnabled(StreamReadFeature.IGNORE_UNDEFINED));

        r = r.withFeatures(StreamReadFeature.AUTO_CLOSE_SOURCE,
                StreamReadFeature.CLEAR_CURRENT_TOKEN_ON_CLOSE);
        assertTrue(r.isEnabled(StreamReadFeature.AUTO_CLOSE_SOURCE));
        assertTrue(r.isEnabled(StreamReadFeature.CLEAR_CURRENT_TOKEN_ON_CLOSE));

        r = r.withoutFeatures(StreamReadFeature.AUTO_CLOSE_SOURCE,
                StreamReadFeature.CLEAR_CURRENT_TOKEN_ON_CLOSE);
        assertFalse(r.isEnabled(StreamReadFeature.AUTO_CLOSE_SOURCE));
        assertFalse(r.isEnabled(StreamReadFeature.CLEAR_CURRENT_TOKEN_ON_CLOSE));

        // JsonReadFeatures
        r = MAPPER.reader().withFeatures(JsonReadFeature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER,
                JsonReadFeature.ALLOW_JAVA_COMMENTS);

        assertNotSame(r, r.withoutFeatures(JsonReadFeature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER,
                JsonReadFeature.ALLOW_JAVA_COMMENTS));

        // DatatypeFeatures
        r = MAPPER.reader().withFeatures(EnumFeature.READ_ENUM_KEYS_USING_INDEX,
                EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        assertTrue(r.isEnabled(EnumFeature.READ_ENUM_KEYS_USING_INDEX));
        assertTrue(r.isEnabled(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS));

        r = r.withoutFeatures(EnumFeature.READ_ENUM_KEYS_USING_INDEX,
                EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        assertFalse(r.isEnabled(EnumFeature.READ_ENUM_KEYS_USING_INDEX));
        assertFalse(r.isEnabled(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS));
    }

    @Test
    public void testMiscSettings() throws Exception
    {
        ObjectReader r = MAPPER.reader();
        assertSame(MAPPER.tokenStreamFactory(), r.parserFactory());

        assertNotNull(r.typeFactory());
        assertNull(r.getInjectableValues());

        r = r.withAttributes(Collections.emptyMap());
        ContextAttributes attrs = r.getAttributes();
        assertNotNull(attrs);
        assertNull(attrs.getAttribute("abc"));
        assertSame(r, r.withoutAttribute("foo"));

        ObjectReader newR = r.forType(MAPPER.constructType(String.class));
        assertNotSame(r, newR);
        assertSame(newR, newR.forType(String.class));

        DeserializationProblemHandler probH = new DeserializationProblemHandler() {
        };
        newR = r.withHandler(probH);
        assertNotSame(r, newR);
        assertSame(newR, newR.withHandler(probH));

        // value type
        r = MAPPER.reader();
        assertNull(r.getValueType());
        r = r.forType(String.class);
        assertEquals(MAPPER.constructType(String.class), r.getValueType());

        // and reader creation with alternate settings
        JsonNodeFactory nf = new JsonNodeFactory();
        assertSame(nf, MAPPER.reader(nf).jsonNodeFactory());
        assertEquals(Base64Variants.MODIFIED_FOR_URL,
                MAPPER.reader(Base64Variants.MODIFIED_FOR_URL).getConfig().getBase64Variant());
    }

    @Test
    public void testNoPrefetch() throws Exception
    {
        ObjectReader r = MAPPER.reader()
                .without(DeserializationFeature.EAGER_DESERIALIZER_FETCH);
        Number n = r.forType(Integer.class).readValue("123 ");
        assertEquals(Integer.valueOf(123), n);
    }

    /*
    /**********************************************************************
    /* Test methods, createParser() variants
    /**********************************************************************
     */

    @Test
    void createParserVariants() throws Exception
    {
        final ObjectReader R = MAPPER.reader();
        Path path = ObjectMapperTest.tempFile(tempDir, "{}");
        try (JsonParser p = R.createParser(path.toFile())) {
            assertNotNull(p);
        }
        try (JsonParser p = R.createParser(path)) {
            assertNotNull(p);
        }

        try (JsonParser p = R.createParser(
                new ByteArrayInputStream(utf8Bytes("{}")))) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.END_OBJECT, p.nextToken());
        }
        try (JsonParser p = R.createParser(new StringReader("[]"))) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.END_ARRAY, p.nextToken());
        }
        try (JsonParser p = R.createParser(new byte[0])) {
            assertNotNull(p);
        }
        try (JsonParser p = R.createParser(new byte[0], 0, 0)) {
            assertNotNull(p);
        }
        try (JsonParser p = R.createParser("[]")) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.END_ARRAY, p.nextToken());
        }
        try (JsonParser p = R.createParser("[]".toCharArray())) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.END_ARRAY, p.nextToken());
        }

        try (JsonParser p = R.createParser("[]".toCharArray(), 0, 2)) {
            assertNotNull(p);
        }
    }

    @Test
    public void testParserConfigViaReader() throws Exception
    {
        try (JsonParser p = MAPPER.reader()
                .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .createParser("[ ]")) {
            assertTrue(p.isEnabled(StreamReadFeature.STRICT_DUPLICATE_DETECTION));
        }
    }

    /*
    /**********************************************************************
    /* Test methods, readXxx() variants
    /**********************************************************************
     */

    @Test
    public void testReadValuesVariants()
    {
        final ObjectReader R = MAPPER.reader();
        try (JsonParser p = R.createParser("[]")) {
            assertNotNull(R.readValues(p, List.class));
        }
        try (JsonParser p = R.createParser("[]")) {
            assertNotNull(R.readValues(p, R.constructType(List.class)));
        }
        try (JsonParser p = R.createParser("[]")) {
            assertNotNull(R.readValues(p, (ResolvedType) R.constructType(List.class)));
        }
        try (JsonParser p = R.createParser("[]")) {
            assertNotNull(R.readValues(p, new TypeReference<List<String>>() { }));
        }
        try (TokenBuffer tb = TokenBuffer.forGeneration()) {
            tb.writeStartArray();
            tb.writeEndArray();
            assertNotNull(R.forType(List.class).readValues(tb));
        }
    }

    @Test
    public void testReadTreeVariants()
    {
        final ObjectReader R = MAPPER.reader();
        final String JSON = "[]";
        final byte[] JSON_B = utf8Bytes(JSON);
        final JsonNode EXP = R.createArrayNode();

        assertEquals(EXP, R.readTree(JSON));
        assertEquals(EXP, R.readTree(new StringReader(JSON)));
        assertEquals(EXP, R.readTree(JSON_B));
        assertEquals(EXP, R.readTree(JSON_B, 0, JSON_B.length));
        assertEquals(EXP, R.readTree(new ByteArrayInputStream(JSON_B)));
    }

    /*
    /**********************************************************************
    /* Test methods, JsonPointer
    /**********************************************************************
     */

    @Test
    public void pointerLoading() throws Exception {
        final String source = a2q("{'foo':{'bar':{'caller':{'name':{'value':1234}}}}}");

        // first, without pointer, via tree
        JsonNode node = MAPPER.readTree(source).at("/foo/bar/caller");
        _verifyPOJO(MAPPER.treeToValue(node, POJO.class), 1234);

        // then with pointer, as value
        ObjectReader reader = MAPPER.readerFor(POJO.class).at("/foo/bar/caller");
        _verifyPOJO(reader.readValue(source), 1234);

        // and as tree
        node = MAPPER.readerFor(POJO.class).at(JsonPointer.compile("/foo/bar/caller"))
                .readTree(source);
        assertTrue(node.has("name"));
        assertEquals(a2q("{'value':1234}"), node.get("name").toString());

        // and via MappingIterator
        try (MappingIterator<POJO> itr = reader.readValues(source)) {
            _verifyPOJO(itr.next(), 1234);
            assertFalse(itr.hasNext());
        }
    }

    @Test
    public void pointerLoadingMappingIteratorMany() throws Exception {
        final String source = a2q("{'foo':{'bar':{'caller':[{'name':{'value':1234}}, {'name':{'value':5678}}]}}}");

        ObjectReader reader = MAPPER.readerFor(POJO.class).at("/foo/bar/caller");

        try (MappingIterator<POJO> itr = reader.readValues(source)) {
            _verifyPOJO(itr.next(), 1234);
            assertTrue(itr.hasNext());
            _verifyPOJO(itr.next(), 5678);
            assertFalse(itr.hasNext());
        }
    }

    private void _verifyPOJO(POJO pojo, int exp) {
        assertNotNull(pojo.name);
        assertEquals(Collections.singletonMap("value", exp), pojo.name);
    }

    // [databind#1637]
    @Test
    public void testPointerWithArrays() throws Exception
    {
        final String json = """
                {
                "wrapper1": {
                  "set1": ["one", "two", "three"],
                  "set2": ["four", "five", "six"]
                },
                "wrapper2": {
                  "set1": ["one", "two", "three"],
                  "set2": ["four", "five", "six"]
                }
                }
                """;

        final Pojo1637 testObject = MAPPER.readerFor(Pojo1637.class)
                .at("/wrapper1")
                .readValue(json);
        assertNotNull(testObject);

        assertNotNull(testObject.set1);
        assertTrue(!testObject.set1.isEmpty());

        assertNotNull(testObject.set2);
        assertTrue(!testObject.set2.isEmpty());
    }

    public static class Pojo1637 {
        public Set<String> set1;
        public Set<String> set2;
    }

    /*
    /**********************************************************************
    /* Test methods, other
    /**********************************************************************
     */

    @Test
    public void testJsonNodeCreation() throws Exception
    {
        final ObjectReader R = MAPPER.reader();
        assertTrue(R.createArrayNode().isArray());
        assertTrue(R.createObjectNode().isObject());
        assertTrue(R.booleanNode(true).isBoolean());
        assertTrue(R.nullNode().isNull());
        assertTrue(R.missingNode().isMissingNode());
        assertTrue(R.stringNode("abc").isString());
    }
    
    @Test
    public void testTreeToValue() throws Exception
    {
        ArrayNode n = MAPPER.createArrayNode();
        n.add("xyz");
        ObjectReader r = MAPPER.readerFor(String.class);
        List<?> list = r.treeToValue(n, List.class);
        assertEquals(1, list.size());

        // since 2.13:
        String[] arr = r.treeToValue(n, MAPPER.constructType(String[].class));
        assertEquals(1, arr.length);
        assertEquals("xyz", arr[0]);
    }

    @Test
    public void testCodecUnsupportedWrites() throws Exception
    {
        ObjectReader r = MAPPER.readerFor(String.class);
        JsonGenerator g = MAPPER.createGenerator(new StringWriter());
        ObjectNode n = MAPPER.createObjectNode();
        try {
            r.writeTree(g, n);
            fail("Should not pass");
        } catch (UnsupportedOperationException e) {
            ;
        }
    }

    /*
    /**********************************************************************
    /* Test methods, failures, other
    /**********************************************************************
     */

    @Test
    public void testMissingType() throws Exception
    {
        ObjectReader r = MAPPER.reader();
        try {
            r.readValue("1");
            fail("Should not pass");
        } catch (InvalidDefinitionException e) {
            verifyException(e, "No value type configured");
        }
    }

    @Test
    public void testSchema() throws Exception
    {
        ObjectReader r = MAPPER.readerFor(String.class);

        // Ok to try to set `null` schema, always works:
        assertNotNull(MAPPER.reader((FormatSchema) null));
        r = r.with((FormatSchema) null);
        
        try {
            // but not schema that doesn't match format (no schema exists for json)
            r = r.with(new BogusSchema());

            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            verifyException(e, "Cannot use FormatSchema");
        }

        try {
            MAPPER.reader(new BogusSchema());
            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            verifyException(e, "Cannot use FormatSchema");
        }
    }

    // For [databind#2297]
    @Test
    public void testUnknownFields() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder().addHandler(new DeserializationProblemHandler(){
            @Override
            public boolean handleUnknownProperty(DeserializationContext ctxt, JsonParser p, ValueDeserializer<?> deserializer, Object beanOrClass, String propertyName) {
                ctxt.readTree(p);
                return true;
            }
        }).build();
        A2297 aObject = mapper.readValue(a2q("{'unknownField' : 1, 'knownField': 'test'}"),
                A2297.class);

        assertEquals("test", aObject.knownField);
    }

    // For [databind#2297]
    private static class A2297 {
        String knownField;

        @JsonCreator
        private A2297(@JsonProperty("knownField") String knownField) {
            this.knownField = knownField;
        }
    }

    // [databind#3699]: custom object, array node classes
    @Test
    public void customContainerNodes() throws Exception
    {
        ObjectNode objectNode = (ObjectNode) MAPPER.readTree(a2q("{'x': 1, 'y': 2}"));
        Point point = MAPPER.readerFor(Point.class).readValue(new CustomObjectNode(objectNode));
        assertEquals(1, point.x);
        assertEquals(2, point.y);

        ArrayNode arrayNode = (ArrayNode) MAPPER.readTree(
                new StringReader(a2q("[{'x': 1, 'y': 2}]")));
        Point[] points = MAPPER.readerFor(Point[].class).readValue(new DelegatingArrayNode(arrayNode));
        assertEquals(1, points.length);
        assertEquals(1, points[0].x);
        assertEquals(2, points[0].y);
    }

    // for [databind#3699]
    static class CustomObjectNode extends BaseJsonNode
    {
        private static final long serialVersionUID = 1L;

        private final ObjectNode _delegate;

        CustomObjectNode(ObjectNode delegate) {
            _delegate = delegate;
        }

        @Override
        protected String _valueDesc() {
            return "<CUSTOM>";
        }
        
        @Override
        public boolean isObject() {
            return true;
        }

        @Override
        public int size() {
            return _delegate.size();
        }

        @Override
        public Set<Map.Entry<String, JsonNode>> properties() {
            return _delegate.properties();
        }

        @Override
        public Collection<JsonNode> values() {
            return Collections.emptyList();
        }

        @Override
        public JsonToken asToken() {
            return JsonToken.START_OBJECT;
        }

        @Override
        public void serialize(JsonGenerator g, SerializationContext ctxt) {
            // ignore, will not be called
        }

        @Override
        public void serializeWithType(JsonGenerator g, SerializationContext ctxt, TypeSerializer typeSer) {
            // ignore, will not be called
        }

        @Override
        public CustomObjectNode deepCopy() {
            return new CustomObjectNode(_delegate);
        }

        @Override
        public JsonNode get(int index) {
            return null;
        }

        @Override
        public JsonNode path(String fieldName) {
            return null;
        }

        @Override
        public JsonNode path(int index) {
            return null;
        }

        @Override
        protected JsonNode _at(JsonPointer ptr) {
            return null;
        }

        @Override
        public JsonNodeType getNodeType() {
            return JsonNodeType.OBJECT;
        }

        @Override
        public String asString() {
            return "";
        }

        @Override
        public JsonNode findValue(String fieldName) {
            return null;
        }

        @Override
        public JsonNode findParent(String fieldName) {
            return null;
        }

        @Override
        public List<JsonNode> findValues(String fieldName, List<JsonNode> foundSoFar) {
            return Collections.emptyList();
        }

        @Override
        public List<String> findValuesAsString(String fieldName, List<String> foundSoFar) {
            return foundSoFar;
        }

        @Override
        public List<JsonNode> findParents(String fieldName, List<JsonNode> foundSoFar) {
            return foundSoFar;
        }

        @Override
        public boolean equals(Object o) {
            if (o == this) {
                return true;
            }
            if (!(o instanceof CustomObjectNode)) {
                return false;
            }
            CustomObjectNode other = (CustomObjectNode) o;
            return this._delegate.equals(other._delegate);
        }

        @Override
        public int hashCode() {
            return _delegate.hashCode();
        }

    }

    // for [databind#3699]
    static class DelegatingArrayNode extends BaseJsonNode
    {
        private static final long serialVersionUID = 1L;

        private final ArrayNode _delegate;

        DelegatingArrayNode(ArrayNode delegate) {
            this._delegate = delegate;
        }

        @Override
        protected String _valueDesc() {
            return "<CUSTOM>";
        }

        @Override
        public boolean isArray() {
            return true;
        }

        @Override
        public int size() {
            return _delegate.size();
        }

        @Override
        public Collection<JsonNode> values() {
            return _delegate.values();
        }

        @Override
        public JsonToken asToken() {
            return JsonToken.START_ARRAY;
        }

        @Override
        public void serialize(JsonGenerator g, SerializationContext ctxt) {
            // ignore, will not be called
        }

        @Override
        public void serializeWithType(JsonGenerator g, SerializationContext ctxt, TypeSerializer typeSer) {
            // ignore, will not be called
        }

        @Override
        public DelegatingArrayNode deepCopy() {
            return new DelegatingArrayNode(_delegate);
        }

        @Override
        public JsonNode get(int index) {
            return _delegate.get(index);
        }

        @Override
        public JsonNode path(String fieldName) {
            return null;
        }

        @Override
        public JsonNode path(int index) {
            return _delegate.path(index);
        }

        @Override
        protected JsonNode _at(JsonPointer ptr) {
            return null;
        }

        @Override
        public JsonNodeType getNodeType() {
            return JsonNodeType.ARRAY;
        }

        @Override
        public String asString() {
            return "";
        }

        @Override
        public JsonNode findValue(String fieldName) {
            return null;
        }

        @Override
        public JsonNode findParent(String fieldName) {
            return null;
        }

        @Override
        public List<JsonNode> findValues(String fieldName, List<JsonNode> foundSoFar) {
            return foundSoFar;
        }

        @Override
        public List<String> findValuesAsString(String fieldName, List<String> foundSoFar) {
            return foundSoFar;
        }

        @Override
        public List<JsonNode> findParents(String fieldName, List<JsonNode> foundSoFar) {
            return foundSoFar;
        }

        @Override
        public boolean equals(Object o) {
            if (o == this) {
                return true;
            }
            if (!(o instanceof DelegatingArrayNode)) {
                return false;
            }
            DelegatingArrayNode other = (DelegatingArrayNode) o;
            return this._delegate.equals(other._delegate);
        }

        @Override
        public int hashCode() {
            return _delegate.hashCode();
        }
    }

    // // // Tests for reading from Files

    @Test
    public void readFromFile() throws Exception {
        final ObjectReader r = MAPPER.readerFor(FilePerson.class);
        FilePerson bean = r.readValue(ObjectMapperTest.tempFile(tempDir,
                a2q("{ 'name': 'John Doe'}")).toFile());
        assertEquals("John Doe", bean.name);

        Path path = ObjectMapperTest.tempFile(tempDir,
                a2q("{ 'name': 'One'} { 'name': 'Two'}"));

        try (MappingIterator<FilePerson> iterator = r.readValues(path.toFile())) {
            _verifyWithMappingIterator(iterator, "One", "Two");
        }
        // And also with "java.nio.file.Path"
        try (MappingIterator<FilePerson> iterator = r.readValues(path)) {
            _verifyWithMappingIterator(iterator, "One", "Two");
        }
    }

    @Test
    public void readFromNonExistentOrEmptyFile() throws Exception {
        File file = new File("SHOULD_NOT_EXIST");
        assertFalse(file.exists());

        try {
            MAPPER.readValue(file, FilePerson.class);
            fail("should not pass");
        } catch (JacksonIOException e) {
            verifyException(e, "SHOULD_NOT_EXIST");
        }

        file = ObjectMapperTest.tempFile(tempDir, "").toFile();
        try {
            MAPPER.readerFor(FilePerson.class).readValue(file);
            fail("should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "No content to map due to end-of-input");
        }
    }

    private void _verifyWithMappingIterator(MappingIterator<FilePerson> iterator, String... names) throws Exception {
        for (String n : names) {
            assertEquals(n, iterator.next().name);
        }
        assertFalse(iterator.hasNext());
    }
}
