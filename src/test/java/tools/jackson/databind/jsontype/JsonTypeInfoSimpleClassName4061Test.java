package tools.jackson.databind.jsontype;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.jsontype.impl.SimpleNameIdResolver;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for <a href="https://github.com/FasterXML/jackson-databind/issues/4061">
 * [databind#4061] Add JsonTypeInfo.Id.SIMPLE_NAME
 */
public class JsonTypeInfoSimpleClassName4061Test extends DatabindTestUtil
{
    @JsonTypeInfo(
            use = JsonTypeInfo.Id.SIMPLE_NAME)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = InnerSub4061A.class),
            @JsonSubTypes.Type(value = InnerSub4061B.class)
    })
    static class InnerSuper4061 { }

    static class InnerSub4061A extends InnerSuper4061 { }

    static class InnerSub4061B extends InnerSuper4061 { }

    @JsonTypeInfo(
            use = JsonTypeInfo.Id.MINIMAL_CLASS)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = MinimalInnerSub4061A.class),
            @JsonSubTypes.Type(value = MinimalInnerSub4061B.class)
    })
    static class MinimalInnerSuper4061 { }

    static class MinimalInnerSub4061A extends MinimalInnerSuper4061 { }

    static class MinimalInnerSub4061B extends MinimalInnerSuper4061 { }

    @JsonTypeInfo(
            use = JsonTypeInfo.Id.SIMPLE_NAME)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = MixedSub4061A.class),
            @JsonSubTypes.Type(value = MixedSub4061B.class)
    })
    static class MixedSuper4061 { }

    @JsonTypeInfo(
            use = JsonTypeInfo.Id.MINIMAL_CLASS)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = MixedMinimalSub4061A.class),
            @JsonSubTypes.Type(value = MixedMinimalSub4061B.class)
    })
    static class MixedMinimalSuper4061 { }

    static class Root {
        @JsonMerge
        public MergeChild child;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.SIMPLE_NAME)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = MergeChildA.class, name = "MergeChildA"),
            @JsonSubTypes.Type(value = MergeChildB.class, name = "MergeChildB")
    })
    static abstract class MergeChild {
    }

    static class MergeChildA extends MergeChild {
        public String name;
    }

    static class MergeChildB extends MergeChild {
        public String code;
    }

    static class PolyWrapperForAlias {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME,
                include = JsonTypeInfo.As.WRAPPER_ARRAY)
        @JsonSubTypes({
                @JsonSubTypes.Type(value = AliasBean.class,name = "ab")})
        public Object value;

        protected PolyWrapperForAlias() { }
        
        public PolyWrapperForAlias(Object v) { value = v; }
    }

    static class AliasBean {
        @JsonAlias({ "nm", "Name" })
        public String name;
        int _xyz;
        int _a;

        @JsonCreator
        public AliasBean(@JsonProperty("a") @JsonAlias("A") int a) {
            _a = a;
        }

        @JsonAlias({ "Xyz" })
        public void setXyz(int x) {
            _xyz = x;
        }
    }

    @JsonTypeInfo(
            use = JsonTypeInfo.Id.SIMPLE_NAME)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = DuplicateSubClass.class),
            @JsonSubTypes.Type(value = tools.jackson.databind.jsontype.DuplicateSubClass.class)
    })
    static class DuplicateSuperClass { }
    
    static class DuplicateSubClass extends DuplicateSuperClass { }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */
    
    private final ObjectMapper MAPPER = newJsonMapper();

    // inner class that has contains dollar sign
    @Test
    public void testSimpleClassNameRoundTrip() throws Exception
    {
        // Inner class
        _verifyRoundTrip(a2q("{'@type':'InnerSub4061A'}"), new InnerSub4061A(), InnerSuper4061.class);
        // inner class that has contains dollar sign
        _verifyRoundTrip(a2q("{'@c':'.JsonTypeInfoSimpleClassName4061Test$MinimalInnerSub4061A'}"),
                new MinimalInnerSub4061A(), MinimalInnerSuper4061.class);
        // Basic : non-inner class, without dollar sign
        _verifyRoundTrip(a2q("{'@type':'BasicSub4061A'}"), new BasicSub4061A(), BasicSuper4061.class);
        // Mixed SimpleClassName : parent as inner, subtype as basic
        _verifyRoundTrip(a2q("{'@type':'MixedSub4061A'}"), new MixedSub4061A(), MixedSuper4061.class);
        // Mixed MinimalClass : parent as inner, subtype as basic
        _verifyRoundTrip(a2q("{'@c':'.MixedMinimalSub4061A'}"), new MixedMinimalSub4061A(),
                MixedMinimalSuper4061.class);
    }

    private void _verifyRoundTrip(String json, Object input, Class<?> baseType) throws Exception
    {
        assertEquals(json, MAPPER.writeValueAsString(input));
        Object bean = MAPPER.readValue(json, baseType);
        assertInstanceOf(baseType, bean, json);
        assertInstanceOf(input.getClass(), bean, json);
    }

    @Test
    public void testPolymorphicNewObject() throws Exception
    {
        String jsonStr = "{\"child\": { \"@type\": \"MergeChildA\", \"name\": \"I'm child A\" }}";
        
        Root root = MAPPER.readValue(jsonStr, Root.class);

        MergeChildA mergeChildA = assertInstanceOf(MergeChildA.class, root.child);
        assertEquals("I'm child A", mergeChildA.name);
    }

    // case insenstive type name
    @Test
    public void testPolymorphicNewObjectCaseInsensitive() throws Exception
    {
        String jsonStr = "{\"child\": { \"@type\": \"mergechilda\", \"name\": \"I'm child A\" }}";
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES)
                .build();

        Root root = mapper.readValue(jsonStr, Root.class);

        MergeChildA mergeChildA = assertInstanceOf(MergeChildA.class, root.child);
        assertEquals("I'm child A", mergeChildA.name);
    }

    @Test
    public void testPolymorphicNewObjectUnknownTypeId() throws Exception
    {
        try {
            MAPPER.readValue("{\"child\": { \"@type\": \"UnknownChildA\", \"name\": \"I'm child A\" }}", Root.class);    
        } catch (InvalidTypeIdException e) {
            verifyException(e, "Could not resolve type id 'UnknownChildA' as a subtype of");
        }
    }

    @Test
    public void testAliasWithPolymorphic() throws Exception
    {
        String jsonStr = a2q("{'value': ['ab', {'nm' : 'Bob', 'A' : 17} ] }");
        
        PolyWrapperForAlias value = MAPPER.readValue(jsonStr, PolyWrapperForAlias.class);
        
        assertNotNull(value.value);
        AliasBean bean = (AliasBean) value.value;
        assertEquals("Bob", bean.name);
        assertEquals(17, bean._a);
    }

    @Test
    public void testGetMechanism()
    {
        final DeserializationConfig config = MAPPER.deserializationConfig();
        JavaType javaType = config.constructType(InnerSub4061B.class);
        List<NamedType> namedTypes = new ArrayList<>();
        namedTypes.add(new NamedType(InnerSub4061A.class));
        namedTypes.add(new NamedType(InnerSub4061B.class));
        
        SimpleNameIdResolver idResolver = SimpleNameIdResolver.construct(config, javaType, namedTypes, false, true);
        
        assertEquals(JsonTypeInfo.Id.SIMPLE_NAME, idResolver.getMechanism());
    }

    @Test
    public void testDuplicateNameLastOneWins() throws Exception
    {
        String jsonStr = a2q("{'@type':'DuplicateSubClass'}");
        
        // deser
        DuplicateSuperClass bean = MAPPER.readValue(jsonStr, DuplicateSuperClass.class);
        assertInstanceOf(tools.jackson.databind.jsontype.DuplicateSubClass.class, bean);
    }
}

@JsonTypeInfo(
        use = JsonTypeInfo.Id.SIMPLE_NAME)
@JsonSubTypes({
        @JsonSubTypes.Type(value = BasicSub4061A.class),
        @JsonSubTypes.Type(value = BasicSub4061B.class)
})
class BasicSuper4061 { }

class BasicSub4061A extends BasicSuper4061 { }

class BasicSub4061B extends BasicSuper4061 { }

class MixedSub4061A extends JsonTypeInfoSimpleClassName4061Test.MixedSuper4061 { }

class MixedSub4061B extends JsonTypeInfoSimpleClassName4061Test.MixedSuper4061 { }

class MixedMinimalSub4061A extends JsonTypeInfoSimpleClassName4061Test.MixedMinimalSuper4061 { }

class MixedMinimalSub4061B extends JsonTypeInfoSimpleClassName4061Test.MixedMinimalSuper4061 { }

class DuplicateSubClass extends JsonTypeInfoSimpleClassName4061Test.DuplicateSuperClass { }
