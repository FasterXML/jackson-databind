package tools.jackson.databind.deser;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonDeserializeAs;

import tools.jackson.core.*;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdDeserializer;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.newJsonMapper;
import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

/**
 * This unit test suite tests use of "value" Annotations;
 * annotations that define actual type (Class) to use for
 * deserialization.
 */
@SuppressWarnings("serial")
public class ValueAnnotationsDeserTest
{
    /*
    /**********************************************************
    /* Annotated root classes for @JsonDeserialize#as / #using
    /**********************************************************
     */

    @JsonDeserialize(using=RootStringDeserializer.class)
    interface RootString {
        public String contents();
    }

    static class RootStringImpl implements RootString
    {
        final String _contents;

        public RootStringImpl(String x) { _contents = x; }

        @Override
        public String contents() { return _contents; }
        public String contents2() { return _contents; }
    }

    @JsonDeserialize(as=RootInterfaceImpl.class)
    interface RootInterface {
        public String getA();
    }

    @JsonDeserializeAs(value=RootInterfaceImpl.class)
    interface RootInterface2 {
        public String getA();
    }

    static class RootInterfaceImpl implements RootInterface, RootInterface2 {
        public String a;

        public RootInterfaceImpl() { }

        @Override
        public String getA() { return a; }
    }

    @JsonDeserialize(contentAs=RootStringImpl.class)
    static class RootMap extends HashMap<String,RootStringImpl> { }

    @JsonDeserializeAs(content=RootStringImpl.class)
    static class RootMap2 extends HashMap<String,RootStringImpl> { }

    @JsonDeserialize(contentAs=RootStringImpl.class)
    static class RootList extends LinkedList<RootStringImpl> { }

    @JsonDeserializeAs(content=RootStringImpl.class)
    static class RootList2 extends LinkedList<RootStringImpl> { }

    static class RootStringDeserializer
        extends StdDeserializer<RootString>
    {
        public RootStringDeserializer() { super(RootString.class); }

        @Override
        public RootString deserialize(JsonParser p, DeserializationContext ctxt)
        {
            if (p.hasToken(JsonToken.VALUE_STRING)) {
                return new RootStringImpl(p.getString());
            }
            return (RootString) ctxt.handleUnexpectedToken(getValueType(ctxt), p);
        }
    }

    /*
    /**********************************************************
    /* Annotated helper classes for @JsonDeserialize#as
    /**********************************************************
     */

    /* Class for testing valid {@link JsonDeserialize} annotation
     * with 'as' parameter to define concrete class to deserialize to
     */
    final static class CollectionHolder
    {
        Collection<String> _strings;

        /* Default for 'Collection' would probably be ArrayList or so;
         * let's try to make it a TreeSet instead.
         */
        @JsonDeserialize(as=TreeSet.class)
        public void setStrings(Collection<String> s)
        {
            _strings = s;
        }
    }

    /* Another class for testing valid {@link JsonDeserialize} annotation
     * with 'as' parameter to define concrete class to deserialize to
     */
    final static class MapHolder
    {
        // Let's also coerce numbers into Strings here
        Map<String,String> _data;

        /* Default for 'Collection' would be HashMap,
         * let's try to make it a TreeMap instead.
         */
        @JsonDeserialize(as=TreeMap.class)
        public void setStrings(Map<String,String> s)
        {
            _data = s;
        }
    }

    // @JsonDeserializeAs variants of CollectionHolder/MapHolder

    static class CollectionHolder2
    {
        Collection<String> _strings;

        @JsonDeserializeAs(TreeSet.class)
        public void setStrings(Collection<String> s)
        {
            _strings = s;
        }
    }

    static class MapHolder2
    {
        Map<String,String> _data;

        @JsonDeserializeAs(TreeMap.class)
        public void setStrings(Map<String,String> s)
        {
            _data = s;
        }
    }

    /* Another class for testing valid {@link JsonDeserialize} annotation
     * with 'as' parameter, but with array
     */
    final static class ArrayHolder
    {
        String[] _strings;

        @JsonDeserialize(as=String[].class)
        public void setStrings(Object[] o)
        {
            // should be passed instances of proper type, as per annotation
            _strings = (String[]) o;
        }
    }

    static class ArrayHolder2
    {
        String[] _strings;

        @JsonDeserializeAs(String[].class)
        public void setStrings(Object[] o)
        {
            _strings = (String[]) o;
        }
    }

    /* Another class for testing broken {@link JsonDeserialize} annotation
     * with 'as' parameter; one with incompatible type
     */
    final static class BrokenCollectionHolder
    {
        @JsonDeserialize(as=String.class) // not assignable to Collection
        public void setStrings(Collection<String> s) { }
    }

    /*
    /**********************************************************
    /* Annotated helper classes for @JsonDeserialize.keyAs
    /**********************************************************
     */

    final static class StringWrapper
    {
        final String _string;

        public StringWrapper(String s) { _string = s; }
    }

    final static class MapKeyHolder
    {
        Map<Object, String> _map;

        @JsonDeserialize(keyAs=StringWrapper.class)
        public void setMap(Map<Object,String> m)
        {
            // type should be ok, but no need to cast here (won't matter)
            _map = m;
        }
    }

    final static class MapKeyHolder2
    {
        Map<Object, String> _map;

        @JsonDeserializeAs(keys=StringWrapper.class)
        public void setMap(Map<Object,String> m)
        {
            // type should be ok, but no need to cast here (won't matter)
            _map = m;
        }
    }

    final static class BrokenMapKeyHolder
    {
        // Invalid: Integer not a sub-class of String
        @JsonDeserialize(keyAs=Integer.class)
        public void setStrings(Map<String,String> m) { }
    }

    /*
    /**********************************************************
    /* Annotated helper classes for @JsonDeserialize#contentAs
    /**********************************************************
     */

    final static class ListContentHolder
    {
        List<?> _list;

        @JsonDeserialize(contentAs=StringWrapper.class)
        public void setList(List<?> l) {
            _list = l;
        }
    }

    // for [databind#2553]
    @SuppressWarnings("rawtypes")
    static class List2553 {
        @JsonDeserialize(contentAs = Item2553.class)
        public List items;
    }

    static class Item2553 {
        public String name;
    }

    final static class InvalidContentClass
    {
        /* Such annotation not allowed, since it makes no sense;
         * non-container classes have no contents to annotate (but
         * note that it is possible to first use @JsonDesiarialize.as
         * to mark Object as, say, a List, and THEN use
         * @JsonDeserialize.contentAs!)
         */
        @JsonDeserialize(contentAs=String.class)
            public void setValue(Object x) { }
    }

    final static class ArrayContentHolder
    {
        Object[] _data;

        @JsonDeserialize(contentAs=Long.class)
        public void setData(Object[] o)
        { // should have proper type, but no need to coerce here
            _data = o;
        }
    }

    final static class MapContentHolder
    {
        Map<Object,Object> _map;

        @JsonDeserialize(contentAs=Integer.class)
        public void setMap(Map<Object,Object> m)
        {
            _map = m;
        }
    }

    // @JsonDeserializeAs variants of content classes

    final static class ListContentHolder2
    {
        List<?> _list;

        @JsonDeserializeAs(content=StringWrapper.class)
        public void setList(List<?> l) {
            _list = l;
        }
    }

    final static class ArrayContentHolder2
    {
        Object[] _data;

        @JsonDeserializeAs(content=Long.class)
        public void setData(Object[] o)
        {
            _data = o;
        }
    }

    final static class MapContentHolder2
    {
        Map<Object,Object> _map;

        @JsonDeserializeAs(content=Integer.class)
        public void setMap(Map<Object,Object> m)
        {
            _map = m;
        }
    }

    /*
    /**********************************************************
    /* Test methods for @JsonDeserialize#as
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    // Both "old" (`as`) and "new" variants of annotation
    @Test
    public void testOverrideClassValid() throws Exception
    {
        final String colJson = "{ \"strings\" : [ \"test\" ] }";
        _verifyTreeSet(MAPPER.readValue(colJson, CollectionHolder.class)._strings);
        _verifyTreeSet(MAPPER.readValue(colJson, CollectionHolder2.class)._strings);

        // note: expecting conversion from number to String, as well
        final String mapJson = "{ \"strings\" :  { \"a\" : 3 } }";
        _verifyTreeMap(MAPPER.readValue(mapJson, MapHolder.class)._data);
        _verifyTreeMap(MAPPER.readValue(mapJson, MapHolder2.class)._data);

        _verifyStringArray(MAPPER.readValue(colJson, ArrayHolder.class)._strings);
        _verifyStringArray(MAPPER.readValue(colJson, ArrayHolder2.class)._strings);
    }

    private void _verifyTreeSet(Collection<String> strs) {
        assertEquals(1, strs.size());
        assertEquals(TreeSet.class, strs.getClass());
        assertEquals("test", strs.iterator().next());
    }

    private void _verifyTreeMap(Map<String,String> strs) {
        assertEquals(1, strs.size());
        assertEquals(TreeMap.class, strs.getClass());
        assertEquals("3", strs.get("a"));
    }

    private void _verifyStringArray(String[] strs) {
        assertEquals(1, strs.length);
        assertEquals(String[].class, strs.getClass());
        assertEquals("test", strs[0]);
    }

    @Test
    public void testOverrideClassInvalid() throws Exception
    {
        // should fail due to incompatible Annotation
        try {
            BrokenCollectionHolder result = MAPPER.readValue
                ("{ \"strings\" : [ ] }", BrokenCollectionHolder.class);
            fail("Expected a failure, but got results: "+result);
        } catch (DatabindException jme) {
            verifyException(jme, "not subtype of");
        }
    }

    /*
    /**********************************************************
    /* Test methods for @JsonDeserialize#as used for root values
    /**********************************************************
     */

    @Test
    public void testRootInterfaceAs() throws Exception
    {
        RootInterface value = MAPPER.readValue("{\"a\":\"abc\" }", RootInterface.class);
        assertInstanceOf(RootInterfaceImpl.class, value);
        assertEquals("abc", value.getA());

        RootInterface2 value2 = MAPPER.readValue("{\"a\":\"abc\" }", RootInterface2.class);
        assertInstanceOf(RootInterfaceImpl.class, value2);
        assertEquals("abc", value2.getA());
    }

    @Test
    public void testRootInterfaceUsing() throws Exception
    {
        RootString value = MAPPER.readValue("\"xxx\"", RootString.class);
        assertInstanceOf(RootString.class, value);
        assertEquals("xxx", value.contents());
    }

    @Test
    public void testRootMapAndListAs() throws Exception
    {
        _verifyRootString(MAPPER.readValue("{\"a\":\"b\"}", RootMap.class), "a", "b");
        _verifyRootString(MAPPER.readValue("{\"a\":\"b\"}", RootMap2.class), "a", "b");

        RootList value = MAPPER.readValue("[ \"c\" ]", RootList.class);
        assertEquals(1, value.size());
        _verifyRootString(value.get(0), "c");
        RootList2 value2 = MAPPER.readValue("[ \"c\" ]", RootList2.class);
        assertEquals(1, value2.size());
        _verifyRootString(value2.get(0), "c");
    }

    private void _verifyRootString(Map<?,?> map, String key, String exp) {
        assertEquals(1, map.size());
        _verifyRootString(map.get(key), exp);
    }

    private void _verifyRootString(Object v, String exp) {
        assertEquals(RootStringImpl.class, v.getClass());
        assertEquals(exp, ((RootString) v).contents());
    }

    /*
    /**********************************************************
    /* Test methods for @JsonDeserialize#keyAs
    /**********************************************************
     */

    @Test
    public void testOverrideKeyClassValid() throws Exception
    {
        final String json = "{ \"map\" : { \"xxx\" : \"yyy\" } }";
        _verifyWrapperKey(MAPPER.readValue(json, MapKeyHolder.class)._map);
        _verifyWrapperKey(MAPPER.readValue(json, MapKeyHolder2.class)._map);
    }

    private void _verifyWrapperKey(Map<?,?> map) {
        assertEquals(1, map.size());
        Map.Entry<?,?> en = map.entrySet().iterator().next();

        Object key = en.getKey();
        assertEquals(StringWrapper.class, key.getClass());
        assertEquals("xxx", ((StringWrapper) key)._string);
        assertEquals("yyy", en.getValue());
    }

    @Test
    public void testOverrideKeyClassInvalid() throws Exception
    {
        // should fail due to incompatible Annotation
        try {
            BrokenMapKeyHolder result = MAPPER.readValue
                ("{ \"123\" : \"xxx\" }", BrokenMapKeyHolder.class);
            fail("Expected a failure, but got results: "+result);
        } catch (DatabindException jme) {
            verifyException(jme, "not subtype of");
        }
    }

    /*
    /**********************************************************
    /* Test methods for @JsonDeserialize#contentAs
    /**********************************************************
     */

    @Test
    public void testOverrideContentClassValid() throws Exception
    {
        final String listJson = "{ \"list\" : [ \"abc\" ] }";
        _verifyWrapperContent(MAPPER.readValue(listJson, ListContentHolder.class)._list);
        _verifyWrapperContent(MAPPER.readValue(listJson, ListContentHolder2.class)._list);

        final String arrayJson = "{ \"data\" : [ 1, 2, 3 ] }";
        _verifyLongArray(MAPPER.readValue(arrayJson, ArrayContentHolder.class)._data);
        _verifyLongArray(MAPPER.readValue(arrayJson, ArrayContentHolder2.class)._data);

        final String mapJson = "{ \"map\" : { \"a\" : 9 } }";
        _verifyIntegerContent(MAPPER.readValue(mapJson, MapContentHolder.class)._map);
        _verifyIntegerContent(MAPPER.readValue(mapJson, MapContentHolder2.class)._map);
    }

    private void _verifyWrapperContent(List<?> list) {
        assertEquals(1, list.size());
        Object value = list.get(0);
        assertEquals(StringWrapper.class, value.getClass());
        assertEquals("abc", ((StringWrapper) value)._string);
    }

    private void _verifyLongArray(Object[] data) {
        assertEquals(3, data.length);
        assertEquals(Long[].class, data.getClass());
        assertEquals(1L, data[0]);
        assertEquals(2L, data[1]);
        assertEquals(3L, data[2]);
    }

    private void _verifyIntegerContent(Map<?,?> map) {
        assertEquals(1, map.size());
        Object ob = map.values().iterator().next();
        assertEquals(Integer.class, ob.getClass());
        assertEquals(Integer.valueOf(9), ob);
    }

    // [databind#2553]
    @Test
    public void testRawListTypeContentAs() throws Exception
    {
        List2553 list =  MAPPER.readValue("{\"items\": [{\"name\":\"item1\"}]}", List2553.class);
        assertEquals(1, list.items.size());
        Object value = list.items.get(0);
        assertEquals(Item2553.class, value.getClass());
        assertEquals("item1", ((Item2553) value).name);
    }
}
