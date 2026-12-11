package tools.jackson.databind.deser.jdk;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.MismatchedInputException;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

@SuppressWarnings("serial")
public class MapDeserializationTest
{
    // [databind#2757]
    static class MyMap2757 extends LinkedHashMap<String, String> {
        public MyMap2757() { }

        public void setValue(StringWrapper w) { }
        public void setValue(IntWrapper w) { }

        public long getValue() { return 0L; }
    }

    static class BrokenMap
        extends HashMap<Object,Object>
    {
        // No default ctor, nor @JsonCreators
//        public BrokenMap(boolean dummy, boolean dummy2) { super(); }
        public BrokenMap(Object dummy) { super(); }
    }

    @JsonDeserialize(using=CustomMapDeserializer.class)
    static class CustomMap extends LinkedHashMap<String,String> { }

    static class CustomMapDeserializer extends StdDeserializer<CustomMap>
    {
        public CustomMapDeserializer() { super(CustomMap.class); }
        @Override
        public CustomMap deserialize(JsonParser p, DeserializationContext ctxt)
        {
            CustomMap result = new CustomMap();
            result.put("x", p.getString());
            return result;
        }
    }

    static class KeyType {
        protected String value;

        private KeyType(String v, boolean bogus) {
            value = v;
        }

        @JsonCreator
        public static KeyType create(String v) {
            return new KeyType(v, true);
        }
    }

    public static class EnumMapContainer {
        @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY, property="@class")
        public EnumMap<KeyEnum,ITestType> testTypes;
    }

    public static class ListContainer {
        public List<ITestType> testTypes;
    }

    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY, property="@class")
    public static interface ITestType { }

    public static enum KeyEnum {
        A, B
    }
    public static enum ConcreteType implements ITestType {
        ONE, TWO;
    }

    static class ClassStringMap extends HashMap<Class<?>,String> { }

    protected static class ObjectWrapper {
        final Object object;
        protected ObjectWrapper(final Object object) {
            this.object = object;
        }
        public Object getObject() { return object; }

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static ObjectWrapper jsonValue(final Object object) {
            return new ObjectWrapper(object);
        }
    }

    static class ObjectWrapperMap extends HashMap<String, ObjectWrapper> { }

    static class AbstractMapWrapper {
        public AbstractMap<String, Integer> values;
    }

    /*
    /**********************************************************
    /* Test methods, untyped (Object valued) maps
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testBigUntypedMap() throws Exception
    {
        Map<String,Object> map = new LinkedHashMap<>();
        for (int i = 0; i < 1100; ++i) {
            if ((i & 1) == 0) {
                map.put(String.valueOf(i), Integer.valueOf(i));
            } else {
                Map<String,Object> map2 = new LinkedHashMap<>();
                map2.put("x", Integer.valueOf(i));
                map.put(String.valueOf(i), map2);
            }
        }
        String json = MAPPER.writeValueAsString(map);
        Object bound = MAPPER.readValue(json, Object.class);

        assertInstanceOf(Map.class, bound);
        assertEquals(map.size(), ((Map<?,?>) bound).size());
        assertEquals(map, bound);
    }

    /**
     * Let's also try another way to express "gimme a Map" deserialization;
     * this time by specifying a Map class, to reduce need to cast
     */
    @Test
    public void untypedMapViaMapType() throws Exception
    {
        @SuppressWarnings("unchecked")
        HashMap<String,Object> result = MAPPER.readValue("{ \"a\" : \"x\" }", HashMap.class);
        assertEquals(1, result.size());
        assertEquals("x", result.get("a"));

        Map<?,?> result2 = MAPPER.readValue("{\"a\":[{\"a\":\"b\"},\"value\"]}", Map.class);
        assertEquals(1, result2.size());
        assertEquals(2, ((Collection<?>) result2.get("a")).size());

        String JSON = "{ \"var1\":\"val1\", \"var2\":\"val2\", "
            +"\"subvars\": ["
            +" {  \"subvar1\" : \"subvar2\", \"x\" : \"y\" }, "
            +" { \"a\":1 } ]"
            +" }"
            ;
        result2 = MAPPER.readValue(JSON, Map.class);
        assertEquals(3, result2.size());
    }

    private static final String UNTYPED_MAP_JSON =
            "{ \"double\":42.0, \"string\":\"string\","
            +"\"boolean\":true, \"list\":[\"list0\"],"
            +"\"null\":null }";

    @Test
    public void mapsWithWrapperValues() throws Exception
    {
        _doTestUntyped(MAPPER.readValue(UNTYPED_MAP_JSON, ObjectWrapperMap.class));
        _doTestUntyped(MAPPER.readValue(UNTYPED_MAP_JSON,
             new TypeReference<Map<String, ObjectWrapper>>() { }));
    }

    private void _doTestUntyped(final Map<String, ObjectWrapper> map)
    {
        ObjectWrapper w = map.get("double");
        assertNotNull(w);
        assertEquals(Double.valueOf(42), w.getObject());
        assertEquals("string", map.get("string").getObject());
        assertEquals(Boolean.TRUE, map.get("boolean").getObject());
        assertEquals(Collections.singletonList("list0"), map.get("list").getObject());
        assertTrue(map.containsKey("null"));
        assertNull(map.get("null"));
        assertEquals(5, map.size());
    }

    @Test
    public void testFromEmptyString() throws Exception
    {
        ObjectMapper m = jsonMapperBuilder()
                .configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT, true)
                .build();
        Map<?,?> result = m.readValue(q(""), Map.class);
        assertNull(result);
    }

    /*
    /**********************************************************
    /* Test methods, typed maps
    /**********************************************************
     */

    @Test
    public void typedMaps() throws Exception
    {
        // to get typing, must use type reference
        Map<String,Integer> result = MAPPER.readValue("{ \"foo\" : 13, \"bar\" : -39, \n \"\" : 0 }",
                new TypeReference<HashMap<String,Integer>>() { });
        assertEquals(HashMap.class, result.getClass());
        assertEquals(3, result.size());
        assertEquals(Integer.valueOf(13), result.get("foo"));
        assertEquals(Integer.valueOf(-39), result.get("bar"));
        assertEquals(Integer.valueOf(0), result.get(""));
        assertNull(result.get("foobar"));
        assertNull(result.get(" "));

        // Let's also check that it is possible to do type conversions
        // to allow use of non-String Map keys.
        Map<?,?> result2 = MAPPER.readValue("{ \"1\" : true, \"-1\" : false }",
                new TypeReference<HashMap<Integer,Boolean>>() { });
        assertEquals(HashMap.class, result2.getClass());
        assertEquals(2, result2.size());
        assertEquals(Boolean.TRUE, result2.get(Integer.valueOf(1)));
        assertEquals(Boolean.FALSE, result2.get(Integer.valueOf(-1)));
        assertNull(result2.get("foobar"));
        assertNull(result2.get(0));

        Map<String,String> result3 = MAPPER.readValue("{ \"a\" : \"b\" }",
                new TypeReference<TreeMap<String,String>>() { });
        assertEquals(TreeMap.class, result3.getClass());
        assertEquals(Map.of("a", "b"), result3);

        // Also ok to have incomplete information about Map class itself, as long as
        // it's something we good guess about: for example, <code>Map.Class</code> will
        // be replaced by something like <code>HashMap.class</code>, if given.
        result = MAPPER.readValue("{ \"a\" : 1, \"b\" : 2, \"c\" : -99 }",
                new TypeReference<Map<String,Integer>>() { });
        assertEquals(Map.of("a", 1, "b", 2, "c", -99), result);
    }

    @Test
    public void testAbstractMapDefault() throws Exception
    {
        final AbstractMapWrapper result = MAPPER.readValue("{\"values\":{\"foo\":42}}",
                AbstractMapWrapper.class);
        assertNotNull(result);
        assertEquals(LinkedHashMap.class, result.values.getClass());
    }

    /*
    /**********************************************************
    /* Test methods, updating
    /**********************************************************
     */

    @Test
    public void testMapUpdate()
    {
        Map<String,String> map = new HashMap<>();
        Object result = MAPPER.readerFor(Map.class)
                .withValueToUpdate(map)
                .readValue("{ }");
        assertSame(map, result);
        assertEquals(0, map.size());

        result = MAPPER.readerFor(Map.class)
                .withValueToUpdate(map)
                .readValue("{\"key\": null }");
        assertSame(map, result);
        assertEquals(1, map.size());
        assertEquals(Collections.singletonMap("key", null), map);

        result = MAPPER.readerFor(Map.class)
                .withValueToUpdate(map)
                .readValue("{\"key\": false }");
        assertSame(map, result);
        assertEquals(1, map.size());
        assertEquals(Collections.singletonMap("key", Boolean.FALSE), map);
    }

    /*
    /**********************************************************
    /* Test methods, maps with enums
    /**********************************************************
     */

    @Test
    public void mapsWithEnums() throws Exception
    {
        // to get typing, must use type reference
        EnumMap<CollectionDeserializationTest.Key,String> result = MAPPER.readValue(
                "{ \"KEY1\" : \"\", \"WHATEVER\" : null }",
                new TypeReference<EnumMap<CollectionDeserializationTest.Key,String>>() { });

        assertEquals(EnumMap.class, result.getClass());
        assertEquals(2, result.size());
        assertEquals("", result.get(CollectionDeserializationTest.Key.KEY1));
        // null should be ok too...
        assertTrue(result.containsKey(CollectionDeserializationTest.Key.WHATEVER));
        assertNull(result.get(CollectionDeserializationTest.Key.WHATEVER));
        // plus we have nothing for this key
        assertFalse(result.containsKey(CollectionDeserializationTest.Key.KEY2));

        Map<?,?> result2 = MAPPER.readValue("{ \"KEY2\" : \"WHATEVER\" }",
                new TypeReference<Map<CollectionDeserializationTest.Key,CollectionDeserializationTest.Key>>() { });
        assertEquals(Map.of(CollectionDeserializationTest.Key.KEY2, CollectionDeserializationTest.Key.WHATEVER),
                result2);
    }

    @Test
    public void testEnumPolymorphicSerializationTest() throws Exception
    {
        ObjectMapper mapper = new ObjectMapper();
        List<ITestType> testTypesList = new ArrayList<ITestType>();
        testTypesList.add(ConcreteType.ONE);
        testTypesList.add(ConcreteType.TWO);
        ListContainer listContainer = new ListContainer();
        listContainer.testTypes = testTypesList;
        String json = mapper.writeValueAsString(listContainer);
        listContainer = mapper.readValue(json, ListContainer.class);
        EnumMapContainer enumMapContainer = new EnumMapContainer();
        EnumMap<KeyEnum,ITestType> testTypesMap = new EnumMap<KeyEnum,ITestType>(KeyEnum.class);
        testTypesMap.put(KeyEnum.A, ConcreteType.ONE);
        testTypesMap.put(KeyEnum.B, ConcreteType.TWO);
        enumMapContainer.testTypes = testTypesMap;

        json = mapper.writeValueAsString(enumMapContainer);
        enumMapContainer = mapper.readValue(json, EnumMapContainer.class);
    }

    /*
    /**********************************************************
    /* Test methods, maps with Date
    /**********************************************************
     */

    @Test
    public void testDateMap() throws Exception
    {
    	 Date date1=new Date(123456000L);
    	 DateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);

    	 String JSON = "{ \""+  fmt.format(date1)+"\" : \"\", \""+new Date(0).getTime()+"\" : null }";
    	 HashMap<Date,String> result=  MAPPER.readValue
    	            (JSON, new TypeReference<HashMap<Date,String>>() { });

    	 assertNotNull(result);
    	 assertEquals(HashMap.class, result.getClass());
    	 assertEquals(2, result.size());

    	 assertTrue(result.containsKey(date1));
    	 assertEquals("", result.get(new Date(123456000L)));

    	 assertTrue(result.containsKey(new Date(0)));
    	 assertNull(result.get(new Date(0)));
    }

    /*
    /**********************************************************
    /* Test methods, maps with various alternative key types
    /**********************************************************
     */

    @Test
    public void testCalendarMap() throws Exception
    {
        // 18-Jun-2015, tatu: Should be safest to use default timezone that mapper would use
        TimeZone tz = MAPPER.serializationConfig().getTimeZone();
        Calendar c = Calendar.getInstance(tz);

        c.setTimeInMillis(123456000L);
        DateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
        String JSON = "{ \""+fmt.format(c.getTime())+"\" : \"\", \""+new Date(0).getTime()+"\" : null }";
        HashMap<Calendar,String> result = MAPPER.readValue
                (JSON, new TypeReference<HashMap<Calendar,String>>() { });

        assertNotNull(result);
        assertEquals(HashMap.class, result.getClass());
        assertEquals(2, result.size());

        assertTrue(result.containsKey(c));
        assertEquals("", result.get(c));
        c.setTimeInMillis(0);
        assertTrue(result.containsKey(c));
        assertNull(result.get(c));
    }

    @Test
    public void otherKeyTypes() throws Exception
    {
        UUID uuid = UUID.nameUUIDFromBytes(utf8Bytes("foobar"));
        _verifySingleKey(uuid, MAPPER.readValue("{ \""+uuid+"\":4}",
                new TypeReference<Map<UUID,Object>>() { }));
        // (Locale keys tested by `LocaleDeserializationTest`)
        Currency currency = Currency.getInstance("USD");
        _verifySingleKey(currency, MAPPER.readValue("{ \"" + currency + "\":4}",
                new TypeReference<Map<Currency, Object>>() { }));

        ClassStringMap map = MAPPER.readValue(a2q("{'java.lang.String':'foo'}"),
                ClassStringMap.class);
        assertEquals(1, map.size());
        assertEquals("foo", map.get(String.class));

        Map<CharSequence,String> result = MAPPER.readValue(a2q("{'a':'b'}"),
                new TypeReference<Map<CharSequence,String>>() { });
        assertEquals(1, result.size());
        assertEquals("b", result.get("a"));
    }

    private void _verifySingleKey(Object expKey, Map<?,?> result)
    {
        assertEquals(1, result.size());
        Object ob = result.keySet().iterator().next();
        assertEquals(expKey.getClass(), ob.getClass());
        assertEquals(expKey, ob);
    }

    // Test confirming that @JsonCreator may be used with Map Key types
    @Test
    public void testKeyWithCreator() throws Exception
    {
        // first, key should deserialize normally:
        KeyType key = MAPPER.readValue(q("abc"), KeyType.class);
        assertEquals("abc", key.value);

        Map<KeyType,Integer> map = MAPPER.readValue("{\"foo\":3}", new TypeReference<Map<KeyType,Integer>>() {} );
        assertEquals(1, map.size());
        key = map.keySet().iterator().next();
        assertEquals("foo", key.value);
    }

    /*
    /**********************************************************
    /* Test methods, annotated Maps
    /**********************************************************
     */

    /**
     * Simple test to ensure that @JsonDeserialize.using is
     * recognized
     */
    @Test
    public void testMapWithDeserializer() throws Exception
    {
        CustomMap result = MAPPER.readValue(q("xyz"), CustomMap.class);
        assertEquals(1, result.size());
        assertEquals("xyz", result.get("x"));
    }

    /*
    /**********************************************************
    /* Error tests
    /**********************************************************
     */

    @Test
    public void mapErrors() throws Exception
    {
        final TypeReference<?> TYPE = new TypeReference<Map<String,String>>() { };
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("[ 1, 2 ]", TYPE));
        verifyException(e, "JsonToken.START_ARRAY");

        e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("true", TYPE));
        verifyException(e, "from Boolean value (token `JsonToken.VALUE_TRUE`)");

        e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readerFor(TYPE)
                    .withValueToUpdate(new HashMap<>())
                    .readValue("true"));
        verifyException(e, "from Boolean value (token `JsonToken.VALUE_TRUE`)");

        // Map with no default constructor
        InvalidDefinitionException e2 = assertThrows(InvalidDefinitionException.class,
                () -> MAPPER.readValue("{ \"a\" : 3 }", BrokenMap.class));
        verifyException(e2, "no default constructor found");
    }

    // [databind#2757]: should allow deserialization as Map despite conflicting setters
    @Test
    public void testCanDeserializeMap2757() throws Exception
    {
        MyMap2757 input = new MyMap2757();
        input.put("a", "b");
        final String json = MAPPER.writeValueAsString(input);
        MyMap2757 x = MAPPER.readValue(json, MyMap2757.class);
        assertEquals(1, x.size());
        assertEquals("b", input.get("a"));
    }
}
