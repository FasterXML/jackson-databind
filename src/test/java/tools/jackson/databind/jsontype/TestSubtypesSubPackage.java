package tools.jackson.databind.jsontype;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.jsontype.TestSubtypesSubPackage.SuperType.InnerType;
import tools.jackson.databind.jsontype.subpackage.SubCSubPackage;
import tools.jackson.databind.testutil.DatabindTestUtil;

// For [databind#4983]: `JsonTypeInfo.Id.MINIMAL_CLASS` generates invalid type on sub-package
// For [databind#5247]: Faulty Serialization using `Id.MINIMAL_CLASS` (dup of #4983)
public class TestSubtypesSubPackage extends DatabindTestUtil
{
	// Extended by SubCSubPackage which is in a sub package
    @JsonTypeInfo(use=JsonTypeInfo.Id.MINIMAL_CLASS)
    public static abstract class SuperType {

        public static class InnerType extends SuperType {
        	public int b = 2;
        }
    }

    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS)
    static abstract class ClassIdBase { }

    static class ClassIdSub extends ClassIdBase {
        public int d;
    }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    public void testSubPackage() throws Exception
    {
    	// type should be computed consider base=SuperType (as it provides the annotation)
    	SubCSubPackage bean = new SubCSubPackage();
        assertEquals("{\"@c\":\".subpackage.SubCSubPackage\",\"c\":2}", MAPPER.writeValueAsString(bean));
    }

    @Test
    public void testInner() throws Exception
    {
    	// type should be computed consider base=SuperType (as it provides the annotation)
    	InnerType bean = new InnerType();
        assertEquals("{\"@c\":\".TestSubtypesSubPackage$SuperType$InnerType\",\"b\":2}", MAPPER.writeValueAsString(bean));
    }

    // [databind#5247]: verify round-trip (serialize then deserialize) works for sub-package types
    @Test
    public void testSubPackageRoundTrip() throws Exception
    {
        SubCSubPackage original = new SubCSubPackage();
        String json = MAPPER.writeValueAsString(original);
        SuperType result = MAPPER.readValue(json, SuperType.class);
        SubCSubPackage subCSubPackage = assertInstanceOf(SubCSubPackage.class, result);
        assertEquals(original.c, subCSubPackage.c);
    }

    // [databind#5247]: verify round-trip works for inner types too
    @Test
    public void testInnerRoundTrip() throws Exception
    {
        InnerType original = new InnerType();
        String json = MAPPER.writeValueAsString(original);
        SuperType result = MAPPER.readValue(json, SuperType.class);
        InnerType innerType = assertInstanceOf(InnerType.class, result);
        assertEquals(original.b, innerType.b);
    }

    // Declared type may be in different package than annotated super type
    @Test
    public void readAsDeclaredSubtype() throws Exception
    {
        SubCSubPackage result = MAPPER.readValue("""
                {"@c":".subpackage.SubCSubPackage","c":3}
                """, SubCSubPackage.class);
        assertEquals(3, result.c);
    }

    // Type ids need to be resolved against declared type, not annotated super type
    @Test
    public void typeIdResolvedAgainstDeclaredType() throws Exception
    {
        InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue("""
                        {"@c":".NoSuchType"}
                        """, SubCSubPackage.class));
        assertEquals(SubCSubPackage.class, e.getBaseType().getRawClass());

        e = assertThrows(InvalidTypeIdException.class,
                () -> MAPPER.readValue("""
                        {"@class":"no.such.Type"}
                        """, ClassIdSub.class));
        assertEquals(ClassIdSub.class, e.getBaseType().getRawClass());
    }
}
