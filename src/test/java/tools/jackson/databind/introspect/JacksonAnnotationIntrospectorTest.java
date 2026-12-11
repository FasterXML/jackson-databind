package tools.jackson.databind.introspect;

import java.io.StringWriter;
import java.util.*;

import javax.xml.namespace.QName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.*;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class JacksonAnnotationIntrospectorTest
    extends DatabindTestUtil
{
    public static enum EnumExample {
        VALUE1;
    }

    public static class JacksonExample
    {
        protected String attributeProperty;
        protected String elementProperty;
        protected List<String> wrappedElementProperty;
        protected EnumExample enumProperty;
        protected QName qname;

        @JsonSerialize(using=QNameSerializer.class)
        public QName getQname()
        {
            return qname;
        }

        @JsonDeserialize(using=QNameDeserializer.class)
        public void setQname(QName qname)
        {
            this.qname = qname;
        }

        @JsonProperty("myattribute")
        public String getAttributeProperty()
        {
            return attributeProperty;
        }

        @JsonProperty("myattribute")
        public void setAttributeProperty(String attributeProperty)
        {
            this.attributeProperty = attributeProperty;
        }

        @JsonProperty("myelement")
        public String getElementProperty()
        {
            return elementProperty;
        }

        @JsonProperty("myelement")
        public void setElementProperty(String elementProperty)
        {
            this.elementProperty = elementProperty;
        }

        @JsonProperty("mywrapped")
        public List<String> getWrappedElementProperty()
        {
            return wrappedElementProperty;
        }

        @JsonProperty("mywrapped")
        public void setWrappedElementProperty(List<String> wrappedElementProperty)
        {
            this.wrappedElementProperty = wrappedElementProperty;
        }

        public EnumExample getEnumProperty()
        {
            return enumProperty;
        }

        public void setEnumProperty(EnumExample enumProperty)
        {
            this.enumProperty = enumProperty;
        }
    }

    public static class QNameSerializer extends ValueSerializer<QName> {

        @Override
        public void serialize(QName value, JsonGenerator g, SerializationContext ctxt)
        {
            g.writeString(value.toString());
        }
    }

    public static class QNameDeserializer extends StdDeserializer<QName>
    {
        public QNameDeserializer() { super(QName.class); }
        @Override
        public QName deserialize(JsonParser p, DeserializationContext ctxt)
        {
            if (!p.hasToken(JsonToken.VALUE_STRING)) {
                 throw new IllegalArgumentException("Unexpected token "+p.currentToken());
            }
            return QName.valueOf(p.getString());
        }
    }

    @JsonIgnoreType
    static class IgnoredType { }

    static class IgnoredSubType extends IgnoredType { }

    // Test to ensure we can override enum settings
    static class LcEnumIntrospector extends JacksonAnnotationIntrospector
    {
        private static final long serialVersionUID = 1L;

        @Override
        public String[] findEnumValues(MapperConfig<?> config, AnnotatedClass annotatedClass,
                Enum<?>[] enumValues, String[] names) {
            // kinda sorta wrong, but for testing's sake...
            for (int i = 0, len = enumValues.length; i < len; ++i) {
                names[i] = enumValues[i].name().toLowerCase();
            }
            return names;
        }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    /**
     * tests getting serializer/deserializer instances.
     */
    @Test
    public void testSerializeDeserializeWithJaxbAnnotations() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .build();
        JacksonExample ex = new JacksonExample();
        QName qname = new QName("urn:hi", "hello");
        ex.setQname(qname);
        ex.setAttributeProperty("attributeValue");
        ex.setElementProperty("elementValue");
        ex.setWrappedElementProperty(Arrays.asList("wrappedElementValue"));
        ex.setEnumProperty(EnumExample.VALUE1);
        StringWriter writer = new StringWriter();
        mapper.writeValue(writer, ex);
        writer.flush();
        writer.close();

        String json = writer.toString();
        JacksonExample readEx = mapper.readValue(json, JacksonExample.class);

        assertEquals(ex.qname, readEx.qname);
        assertEquals(ex.attributeProperty, readEx.attributeProperty);
        assertEquals(ex.elementProperty, readEx.elementProperty);
        assertEquals(ex.wrappedElementProperty, readEx.wrappedElementProperty);
        assertEquals(ex.enumProperty, readEx.enumProperty);
    }

    @Test
    public void testEnumHandling() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .annotationIntrospector(new LcEnumIntrospector())
                .build();
        assertEquals("\"value1\"", mapper.writeValueAsString(EnumExample.VALUE1));
        EnumExample result = mapper.readValue(q("value1"), EnumExample.class);
        assertEquals(EnumExample.VALUE1, result);
    }

    /*
    /**********************************************************************
    /* Test methods, findPolymorphicBaseType
    /**********************************************************************
     */

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    static class AnnotatedBase { }

    static class AnnotatedSub extends AnnotatedBase { }

    static class AnnotatedSubSub extends AnnotatedSub { }

    static class UnannotatedBase { }

    static class UnannotatedSub extends UnannotatedBase { }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    interface AnnotatedIface { }

    static class ImplOfAnnotatedIface implements AnnotatedIface { }

    // [databind#4983]: findPolymorphicBaseType walks supertypes to find @JsonTypeInfo
    @Test
    public void testFindPolymorphicBaseType() throws Exception
    {
        // For a direct subclass of an annotated base, should find the base type
        _verifyPolymorphicBaseType(AnnotatedSub.class, AnnotatedBase.class);
        // For a sub-sub-class, should still find first annotated supertype
        _verifyPolymorphicBaseType(AnnotatedSubSub.class, AnnotatedBase.class);
        // No @JsonTypeInfo anywhere in the hierarchy -> null
        _verifyPolymorphicBaseType(UnannotatedSub.class, null);
        // Class implementing an annotated interface -> should find the interface
        _verifyPolymorphicBaseType(ImplOfAnnotatedIface.class, AnnotatedIface.class);
        // The annotated class itself has no supertypes with @JsonTypeInfo -> null
        _verifyPolymorphicBaseType(AnnotatedBase.class, null);
    }

    private void _verifyPolymorphicBaseType(Class<?> cls, Class<?> expBase)
    {
        ObjectMapper mapper = newJsonMapper();
        JacksonAnnotationIntrospector intr = new JacksonAnnotationIntrospector();
        SerializationConfig config = mapper.serializationConfig();
        JavaType type = mapper.constructType(cls);
        AnnotatedClass ac = AnnotatedClassResolver.resolve(config, type, config);
        JavaType result = intr.findPolymorphicBaseType(config, ac, null, type);
        if (expBase == null) {
            assertNull(result, cls.getSimpleName());
        } else {
            assertNotNull(result, cls.getSimpleName());
            assertEquals(expBase, result.getRawClass(), cls.getSimpleName());
        }
    }

    // Sub-class using copy constructor, to create re-configured copies
    static class CopyingIntrospector extends JacksonAnnotationIntrospector {
        private static final long serialVersionUID = 1L;

        public CopyingIntrospector() { }

        protected CopyingIntrospector(CopyingIntrospector src) {
            super(src);
        }
    }

    @Test
    public void testCopyConstructor() throws Exception
    {
        CopyingIntrospector src = new CopyingIntrospector();
        assertTrue(new CopyingIntrospector(src)._cfgConstructorPropertiesImpliesCreator);

        src.setConstructorPropertiesImpliesCreator(false);
        CopyingIntrospector copy = new CopyingIntrospector(src);
        assertFalse(copy._cfgConstructorPropertiesImpliesCreator);
        // cached state is not shared
        assertNotNull(copy._annotationsInside);
        assertNotSame(src._annotationsInside, copy._annotationsInside);
        // and copy is independent of source
        src.setConstructorPropertiesImpliesCreator(true);
        assertFalse(copy._cfgConstructorPropertiesImpliesCreator);
    }
}
