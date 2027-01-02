package tools.jackson.databind.deser.jdk;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.io.IOException;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link StackTraceElementDeserializer}.
 */
public class StackTraceElementDeserTest extends DatabindTestUtil
{
    static class StackTraceHolder {
        public StackTraceElement[] trace;
    }

    // [databind#429]: mix-in that renames StackTraceElement properties
    abstract static class StackTraceElementMixIn {
        @JsonProperty("class")
        public abstract String getClassName();

        @JsonProperty("method")
        public abstract String getMethodName();

        @JsonProperty("file")
        public abstract String getFileName();

        @JsonProperty("line")
        public abstract int getLineNumber();
    }

    // [databind#429]
    static class StackTraceBean {
        public final static int NUM = 13;

        @JsonProperty("Location")
        @JsonDeserialize(using=MyStackTraceElementDeserializer.class)
        protected StackTraceElement location;
    }

    static class MyStackTraceElementDeserializer extends StdDeserializer<StackTraceElement>
    {
        public MyStackTraceElementDeserializer() { super(StackTraceElement.class); }

        @Override
        public StackTraceElement deserialize(JsonParser p,
                DeserializationContext ctxt) {
            p.skipChildren();
            return new StackTraceElement("a", "b", "b", StackTraceBean.NUM);
        }
    }
    
    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /*
    /**********************************************************************
    /* Tests for basic deserialization
    /**********************************************************************
     */

    @Test
    public void basicStackTraceElement() throws Exception
    {
        _assertSTE(MAPPER.readValue(a2q("{'className':'com.example.Foo','methodName':'doStuff',"
                + "'fileName':'Foo.java','lineNumber':42}"), StackTraceElement.class),
                "com.example.Foo", "doStuff", "Foo.java", 42);

        // All fields use defaults
        _assertSTE(MAPPER.readValue("{}", StackTraceElement.class),
                "", "", "", -1);
    }

    private static void _assertSTE(StackTraceElement result,
            String className, String methodName, String fileName, int lineNumber)
    {
        assertNotNull(result);
        assertEquals(className, result.getClassName());
        assertEquals(methodName, result.getMethodName());
        assertEquals(fileName, result.getFileName());
        assertEquals(lineNumber, result.getLineNumber());
    }

    /*
    /**********************************************************************
    /* Tests for Java 9+ fields (module info)
    /**********************************************************************
     */

    @Test
    public void withModuleInfo() throws Exception
    {
        StackTraceElement result = MAPPER.readValue(a2q("{'className':'com.example.Bar','methodName':'run',"
                + "'fileName':'Bar.java','lineNumber':100,"
                + "'moduleName':'my.module','moduleVersion':'2.0',"
                + "'classLoaderName':'app'}"), StackTraceElement.class);
        _assertSTE(result, "com.example.Bar", "run", "Bar.java", 100);
        assertEquals("my.module", result.getModuleName());
        assertEquals("2.0", result.getModuleVersion());
        assertEquals("app", result.getClassLoaderName());

        result = MAPPER.readValue(a2q("{'className':'Test','methodName':'test',"
                + "'fileName':'Test.java','lineNumber':1,"
                + "'moduleName':null,'moduleVersion':null,'classLoaderName':null}"),
                StackTraceElement.class);
        assertNotNull(result);
        assertNull(result.getModuleName());
        assertNull(result.getModuleVersion());
        assertNull(result.getClassLoaderName());
    }

    /*
    /**********************************************************************
    /* Tests for round-trip
    /**********************************************************************
     */

    @Test
    public void roundTrip() throws Exception
    {
        StackTraceElement orig = new StackTraceElement(
                "appLoader", "java.base", "17.0.1",
                "java.lang.String", "valueOf", "String.java", 3456);
        assertEquals(orig, MAPPER.readValue(MAPPER.writeValueAsString(orig), StackTraceElement.class));

        // and from an actual exception
        StackTraceElement first = new RuntimeException("test").getStackTrace()[0];
        StackTraceElement result = MAPPER.readValue(MAPPER.writeValueAsString(first),
                StackTraceElement.class);
        _assertSTE(result, first.getClassName(), first.getMethodName(),
                first.getFileName(), first.getLineNumber());
    }

    /*
    /**********************************************************************
    /* Tests for array of StackTraceElements
    /**********************************************************************
     */

    @Test
    public void stackTraceArray() throws Exception
    {
        String json = a2q("[{'className':'A','methodName':'a','fileName':'A.java','lineNumber':1},"
                + "{'className':'B','methodName':'b','fileName':'B.java','lineNumber':2}]");
        StackTraceElement[] result = MAPPER.readValue(json, StackTraceElement[].class);
        assertEquals(2, result.length);
        assertEquals("A", result[0].getClassName());
        assertEquals("B", result[1].getClassName());

        assertEquals(0, MAPPER.readValue("[]", StackTraceElement[].class).length);
    }

    @Test
    public void testStackTraceInHolder() throws Exception
    {
        String json = a2q("{'trace':["
                + "{'className':'X','methodName':'doX','fileName':'X.java','lineNumber':99}"
                + "]}");
        StackTraceHolder result = MAPPER.readValue(json, StackTraceHolder.class);
        assertNotNull(result);
        assertNotNull(result.trace);
        assertEquals(1, result.trace.length);
        assertEquals("X", result.trace[0].getClassName());
        assertEquals(99, result.trace[0].getLineNumber());
    }

    /*
    /**********************************************************************
    /* Tests for edge cases
    /**********************************************************************
     */

    @Test
    public void edgeCases() throws Exception
    {
        // Adapter class has fields like 'declaringClass', 'nativeMethod', 'format'
        // that don't map to StackTraceElement constructor args directly
        StackTraceElement result = MAPPER.readValue(a2q("{'className':'Test','methodName':'m','fileName':'T.java',"
                + "'lineNumber':5,'nativeMethod':true,'declaringClass':'Test',"
                + "'format':'some format'}"), StackTraceElement.class);
        assertEquals("Test", result.getClassName());

        // Some formats may provide lineNumber as a String
        result = MAPPER.readValue(
                a2q("{'className':'Cls','methodName':'m','fileName':'Cls.java','lineNumber':'77'}"),
                StackTraceElement.class);
        assertEquals(77, result.getLineNumber());

        // Single-value array unwrapping
        result = MAPPER.readerFor(StackTraceElement.class)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue(a2q("[{'className':'W','methodName':'wrap','fileName':'W.java','lineNumber':1}]"));
        assertEquals("W", result.getClassName());
    }

    // [databind#6712]: if handler replaces nested Array, rest of content must be
    // processed normally
    @Test
    public void nestedArrayWithProblemHandler() throws Exception
    {
        final StackTraceElement replacement = new StackTraceElement("Handled", "m", "H.java", 1);
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public Object handleUnexpectedToken(DeserializationContext ctxt,
                            JavaType targetType, JsonToken t, JsonParser p, String failureMsg) {
                        p.skipChildren();
                        return replacement;
                    }
                })
                .build();
        StackTraceElement[] result = mapper.readValue("""
                [ [ [ {"className":"A"} ] ],
                  {"className":"B","methodName":"m","fileName":"B.java","lineNumber":2} ]
                """, StackTraceElement[].class);
        assertEquals(2, result.length);
        assertSame(replacement, result[0]);
        assertEquals("B", result[1].getClassName());
    }

    /*
    /**********************************************************************
    /* Tests for [databind#429]: mix-in @JsonProperty support
    /**********************************************************************
     */

    // [databind#429]
    @Test
    public void deserWithMixInPropertyNames() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .addMixIn(StackTraceElement.class, StackTraceElementMixIn.class)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();

        _assertSTE(mapper.readValue(a2q("{'class':'com.example.Foo','method':'doStuff',"
                + "'file':'Foo.java','line':42}"), StackTraceElement.class),
                "com.example.Foo", "doStuff", "Foo.java", 42);

        // Round-trip: serialization uses mix-in names too
        StackTraceElement orig = new StackTraceElement(
                "appLoader", "java.base", "17.0.1",
                "java.lang.String", "valueOf", "String.java", 3456);
        String json = mapper.writeValueAsString(orig);
        assertTrue(json.contains("\"class\""));
        assertTrue(json.contains("\"method\""));
        assertTrue(json.contains("\"file\""));
        assertTrue(json.contains("\"line\""));
        _assertSTE(mapper.readValue(json, StackTraceElement.class), orig.getClassName(),
                orig.getMethodName(), orig.getFileName(), orig.getLineNumber());

        // [databind#429]: ensure standard (no mix-in) deserialization still works
        _assertSTE(MAPPER.readValue(a2q("{'className':'com.example.Bar','methodName':'run',"
                + "'fileName':'Bar.java','lineNumber':100}"), StackTraceElement.class),
                "com.example.Bar", "run", "Bar.java", 100);
    }

    // [databind#429]
    @Test
    public void testStackTraceElementWithCustom() throws Exception
    {
        // first, via bean that contains StackTraceElement
        StackTraceBean bean = MAPPER.readValue(a2q("{'Location':'foobar'}"),
                StackTraceBean.class);
        assertNotNull(bean.location);
        assertEquals(StackTraceBean.NUM, bean.location.getLineNumber());

        // and then directly, iff registered
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule()
                        .addDeserializer(StackTraceElement.class, new MyStackTraceElementDeserializer()))
                .build();
        StackTraceElement elem = mapper.readValue("123", StackTraceElement.class);
        assertNotNull(elem);
        assertEquals(StackTraceBean.NUM, elem.getLineNumber());

        // and finally, even as part of real exception

        IOException ioe = mapper.readValue(a2q("{'stackTrace':[ 123, 456 ]}"),
                IOException.class);
        assertNotNull(ioe);
        StackTraceElement[] traces = ioe.getStackTrace();
        assertNotNull(traces);
        assertEquals(2, traces.length);
        assertEquals(StackTraceBean.NUM, traces[0].getLineNumber());
        assertEquals(StackTraceBean.NUM, traces[1].getLineNumber());
    }

    // [databind#6649]: explicit null className/methodName must not throw raw NPE
    @Test
    public void testNullClassAndMethodName() throws Exception
    {
        StackTraceElement elem = MAPPER.readValue(
                a2q("{'className':null,'methodName':'m','lineNumber':1}"),
                StackTraceElement.class);
        assertEquals("", elem.getClassName());
        assertEquals("m", elem.getMethodName());
        assertEquals(1, elem.getLineNumber());

        elem = MAPPER.readValue(
                a2q("{'className':'C','methodName':null,'lineNumber':2}"),
                StackTraceElement.class);
        assertEquals("C", elem.getClassName());
        assertEquals("", elem.getMethodName());
        assertEquals(2, elem.getLineNumber());
    }

}
