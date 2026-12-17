package tools.jackson.databind.util;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.databind.*;
import tools.jackson.databind.introspect.*;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.type.TypeFactory;

import static org.junit.jupiter.api.Assertions.*;

public class SimpleBeanPropertyDefinitionTest extends DatabindTestUtil
{
    static class SimpleBean {
        public String name;

        public SimpleBean(String name) {
            this.name = name;
        }

        public String getName() { return name; }

        public void setName(String name) { this.name = name; }
    }

    static class AliasedBean {
        @JsonAlias({ "nm", "fullName" })
        public String name;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private AnnotatedClass _resolveAnnotatedClass(Class<?> cls) {
        DeserializationConfig config = MAPPER.deserializationConfig();
        JavaType type = MAPPER.constructType(cls);
        return AnnotatedClassResolver.resolve(config, type, config);
    }

    private AnnotatedField _fieldOf(Class<?> cls) {
        return _resolveAnnotatedClass(cls).fields().iterator().next();
    }

    private AnnotatedMethod _getterOf(Class<?> cls, String name) {
        return _resolveAnnotatedClass(cls).findMethod(name, new Class<?>[0]);
    }

    private AnnotatedMethod _setterOf(Class<?> cls, String name, Class<?>... paramTypes) {
        return _resolveAnnotatedClass(cls).findMethod(name, paramTypes);
    }

    private AnnotatedParameter _constructorParamOf(Class<?> cls, int index) {
        return _resolveAnnotatedClass(cls).getConstructors().get(0).getParameter(index);
    }

    private DeserializationConfig _config() {
        return MAPPER.deserializationConfig();
    }

    /*
    /**********************************************************************
    /* Test methods: construction / factory methods
    /**********************************************************************
     */

    @Test
    public void testConstructWithMemberAndName() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field);
        assertEquals("name", prop.getName());
        assertSame(field, prop.getPrimaryMember());

        PropertyName pn = PropertyName.construct("foo");
        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, pn);
        assertEquals("foo", prop2.getName());
    }

    @Test
    public void testConstructWithInclude() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null,
                (JsonInclude.Include) null);
        assertNotNull(prop.findInclusion());

        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null,
                JsonInclude.Include.USE_DEFAULTS);
        assertNotNull(prop2.findInclusion());

        SimpleBeanPropertyDefinition prop3 = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null,
                JsonInclude.Include.NON_NULL);
        assertEquals(JsonInclude.Include.NON_NULL,
                prop3.findInclusion().getValueInclusion());
    }

    @Test
    public void testConstructWithMetadata() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null,
                (JsonInclude.Value) null);
        // null metadata should default to STD_OPTIONAL
        assertEquals(PropertyMetadata.STD_OPTIONAL, prop.getMetadata());

        PropertyMetadata md = PropertyMetadata.STD_REQUIRED;
        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), md,
                (JsonInclude.Value) null);
        assertEquals(PropertyMetadata.STD_REQUIRED, prop2.getMetadata());
    }

    /*
    /**********************************************************************
    /* Test methods: fluent factories
    /**********************************************************************
     */

    @Test
    public void testWithSimpleName() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("foo"));
        BeanPropertyDefinition same = prop.withSimpleName("foo");
        assertSame(prop, same);

        BeanPropertyDefinition diff = prop.withSimpleName("bar");
        assertNotSame(prop, diff);
        assertEquals("bar", diff.getName());

        // PropertyName with a namespace
        PropertyName nameWithNs = PropertyName.construct("foo", "http://ns");
        SimpleBeanPropertyDefinition prop3 = SimpleBeanPropertyDefinition.construct(
                _config(), field, nameWithNs);
        // Same simple name but has namespace, so should create new instance
        BeanPropertyDefinition diff2 = prop3.withSimpleName("foo");
        assertNotSame(prop3, diff2);
        assertEquals("foo", diff2.getName());
    }

    @Test
    public void testWithName() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        PropertyName pn = PropertyName.construct("foo");
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, pn);
        BeanPropertyDefinition same = prop.withName(pn);
        assertSame(prop, same);

        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("foo"));
        PropertyName newName = PropertyName.construct("bar");
        BeanPropertyDefinition diff = prop2.withName(newName);
        assertNotSame(prop2, diff);
        assertEquals("bar", diff.getName());
    }

    @Test
    public void testWithMetadata() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        PropertyMetadata md = PropertyMetadata.STD_REQUIRED;
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), md,
                (JsonInclude.Value) null);
        BeanPropertyDefinition same = prop.withMetadata(PropertyMetadata.STD_REQUIRED);
        assertSame(prop, same);

        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), PropertyMetadata.STD_REQUIRED,
                (JsonInclude.Value) null);
        BeanPropertyDefinition diff = prop2.withMetadata(PropertyMetadata.STD_OPTIONAL);
        assertNotSame(prop2, diff);
    }

    @Test
    public void testWithInclusion() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        JsonInclude.Value incl = JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, null);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null, incl);
        BeanPropertyDefinition same = prop.withInclusion(incl);
        assertSame(prop, same);

        JsonInclude.Value incl2 = JsonInclude.Value.construct(JsonInclude.Include.NON_EMPTY, null);
        BeanPropertyDefinition diff = prop.withInclusion(incl2);
        assertNotSame(prop, diff);
    }

    /*
    /**********************************************************************
    /* Test methods: basic property info
    /**********************************************************************
     */

    @Test
    public void testNameAccessors() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("myProp"));
        assertEquals("myProp", prop.getName());
        assertEquals("myProp", prop.getInternalName());

        PropertyName pn = PropertyName.construct("myProp");
        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field, pn);
        assertEquals(pn, prop2.getFullName());

        assertTrue(prop2.hasName(PropertyName.construct("myProp")));
        assertFalse(prop2.hasName(PropertyName.construct("other")));

        SimpleBeanPropertyDefinition prop4 = SimpleBeanPropertyDefinition.construct(
                _config(), field);
        assertFalse(prop4.isExplicitlyIncluded());
        assertFalse(prop4.isExplicitlyNamed());
    }

    @Test
    public void testGetWrapperNameWithMember() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field);
        // No @JsonProperty(wrapperName) on the field, should return null
        PropertyName wn = prop.getWrapperName();
        assertNull(wn);
    }

    @Test
    public void testPrimaryType() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field);
        JavaType type = prop.getPrimaryType();
        assertEquals(String.class, type.getRawClass());

        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), null, PropertyName.construct("virtual"), null,
                (JsonInclude.Value) null);
        JavaType type2 = prop2.getPrimaryType();
        // Null member should return unknownType
        assertEquals(TypeFactory.unknownType(), type2);

        assertEquals(String.class, prop.getRawPrimaryType());

        assertEquals(Object.class, prop2.getRawPrimaryType());
    }

    @Test
    public void testFindAliases() {
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), null, PropertyName.construct("virtual"), null,
                (JsonInclude.Value) null);
        List<PropertyName> aliases = prop.findAliases();
        assertEquals(Collections.emptyList(), aliases);

        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop2 = SimpleBeanPropertyDefinition.construct(
                _config(), field);
        // No aliases2 defined on the field
        List<PropertyName> aliases2 = prop2.findAliases();
        assertEquals(Collections.emptyList(), aliases2);
    }

    /*
    /**********************************************************************
    /* Test methods: accessor detection with field member
    /**********************************************************************
     */

    @Test
    public void testAccessorsWithFieldMember() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field);

        // Field-based: hasField true, hasGetter/hasSetter/hasConstructorParameter false
        assertTrue(prop.hasField());
        assertFalse(prop.hasGetter());
        assertFalse(prop.hasSetter());
        assertFalse(prop.hasConstructorParameter());

        assertSame(field, prop.getField());
        assertNull(prop.getGetter());
        assertNull(prop.getSetter());
        assertNull(prop.getConstructorParameter());

        // getConstructorParameters should return empty iterator
        Iterator<AnnotatedParameter> it = prop.getConstructorParameters();
        assertFalse(it.hasNext());
    }

    /*
    /**********************************************************************
    /* Test methods: accessor detection with getter member
    /**********************************************************************
     */

    @Test
    public void testAccessorsWithGetterMember() {
        AnnotatedMethod getter = _getterOf(SimpleBean.class, "getName");
        assertNotNull(getter);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), getter);

        // Getter-based: hasGetter true, rest false
        assertTrue(prop.hasGetter());
        assertFalse(prop.hasSetter());
        assertFalse(prop.hasField());
        assertFalse(prop.hasConstructorParameter());

        assertSame(getter, prop.getGetter());
        assertNull(prop.getSetter());
        assertNull(prop.getField());
        assertNull(prop.getConstructorParameter());
    }

    /*
    /**********************************************************************
    /* Test methods: accessor detection with setter member
    /**********************************************************************
     */

    @Test
    public void testAccessorsWithSetterMember() {
        AnnotatedMethod setter = _setterOf(SimpleBean.class, "setName", String.class);
        assertNotNull(setter);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), setter);

        // Setter-based: hasSetter true, hasGetter false (1 param = not a getter)
        assertTrue(prop.hasSetter());
        assertFalse(prop.hasGetter());
        assertFalse(prop.hasField());
        assertFalse(prop.hasConstructorParameter());

        assertSame(setter, prop.getSetter());
        assertNull(prop.getGetter());
        assertNull(prop.getField());
        assertNull(prop.getConstructorParameter());
    }

    /*
    /**********************************************************************
    /* Test methods: accessor detection with constructor param member
    /**********************************************************************
     */

    @Test
    public void testAccessorsWithConstructorParameter() {
        AnnotatedParameter param = _constructorParamOf(SimpleBean.class, 0);
        assertNotNull(param);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), param);

        assertTrue(prop.hasConstructorParameter());
        assertFalse(prop.hasGetter());
        assertFalse(prop.hasSetter());
        assertFalse(prop.hasField());

        assertSame(param, prop.getConstructorParameter());
        assertNull(prop.getGetter());
        assertNull(prop.getSetter());
        assertNull(prop.getField());

        // getConstructorParameters should return single-element iterator
        Iterator<AnnotatedParameter> it = prop.getConstructorParameters();
        assertTrue(it.hasNext());
        assertSame(param, it.next());
        assertFalse(it.hasNext());
    }

    /*
    /**********************************************************************
    /* Test methods: accessor detection with null member (virtual prop)
    /**********************************************************************
     */

    @Test
    public void testAccessorsWithNullMember() {
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), null, PropertyName.construct("virtual"), null,
                (JsonInclude.Value) null);

        assertFalse(prop.hasGetter());
        assertFalse(prop.hasSetter());
        assertFalse(prop.hasField());
        assertFalse(prop.hasConstructorParameter());

        assertNull(prop.getGetter());
        assertNull(prop.getSetter());
        assertNull(prop.getField());
        assertNull(prop.getConstructorParameter());
        assertNull(prop.getPrimaryMember());
    }

    @Test
    public void testFindInclusion() {
        AnnotatedField field = _fieldOf(SimpleBean.class);
        JsonInclude.Value incl = JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, null);
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), field, PropertyName.construct("x"), null, incl);
        assertSame(incl, prop.findInclusion());
    }

    @Test
    public void testWrapperNameAndAliasesNullMember() {
        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                _config(), null, PropertyName.construct("virtual"), null,
                (JsonInclude.Value) null);
        assertNull(prop.getWrapperName());

        assertTrue(prop.findAliases().isEmpty());
    }

    /*
    /**********************************************************************
    /* Test methods: findAliases returning non-null aliases
    /**********************************************************************
     */

    @Test
    public void testFindAliasesWithJsonAlias() {
        // Use AliasedBean which has @JsonAlias on its field
        DeserializationConfig config = MAPPER.deserializationConfig();
        JavaType type = MAPPER.constructType(AliasedBean.class);
        AnnotatedClass ac = AnnotatedClassResolver.resolve(config, type, config);
        AnnotatedField field = ac.fields().iterator().next();

        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                config, field);
        List<PropertyName> aliases = prop.findAliases();
        assertNotNull(aliases);
        assertEquals(2, aliases.size());
    }

    /*
    /**********************************************************************
    /* Test methods: null AnnotationIntrospector branches
    /**********************************************************************
     */

    @Test
    public void testWrapperNameAndAliasesNullIntrospector() {
        ObjectMapper noIntrMapper = JsonMapper.builder()
                .annotationIntrospector(null)
                .build();
        DeserializationConfig config = noIntrMapper.deserializationConfig();
        JavaType type = noIntrMapper.constructType(SimpleBean.class);
        AnnotatedClass ac = AnnotatedClassResolver.resolve(config, type, config);
        AnnotatedField field = ac.fields().iterator().next();

        SimpleBeanPropertyDefinition prop = SimpleBeanPropertyDefinition.construct(
                config, field);
        assertNull(prop.getWrapperName());


        assertTrue(prop.findAliases().isEmpty());
    }
}
