package tools.jackson.databind.jsontype;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class BaseTypeAsDefaultTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")
    static class Parent {
    }

    static class Child extends Parent {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class", defaultImpl = ChildOfChild.class)
    static abstract class AbstractParentWithDefault {
    }

    static class ChildOfAbstract extends AbstractParentWithDefault {
    }

    static class ChildOfChild extends ChildOfAbstract {
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER_WITH_BASE =  jsonMapperBuilder()
                .enable(MapperFeature.USE_BASE_TYPE_AS_DEFAULT_IMPL)
                .build();

    private final ObjectMapper MAPPER_WITHOUT_BASE = jsonMapperBuilder()
            .disable(MapperFeature.USE_BASE_TYPE_AS_DEFAULT_IMPL)
            .build();

    private final ObjectMapper MAPPER_WITHOUT_BASE_OR_SUBTYPE_ID = jsonMapperBuilder()
            .disable(MapperFeature.USE_BASE_TYPE_AS_DEFAULT_IMPL)
            .disable(MapperFeature.REQUIRE_TYPE_ID_FOR_SUBTYPES)
            .build();

    @Test
    public void testWithBaseTypeAsDefault() throws Exception {
        _verifyRead(MAPPER_WITH_BASE, Parent.class, "{}", Parent.class);
        _verifyRead(MAPPER_WITH_BASE, Child.class, "{}", Child.class);
        _verifyRead(MAPPER_WITH_BASE, Parent.class,
                "{\"@class\":\""+Child.class.getName()+"\"}", Child.class);
        // should pass shouldn't it?
        _verifyRead(MAPPER_WITH_BASE, AbstractParentWithDefault.class, "{}", ChildOfChild.class);
        // with manual default
        _verifyRead(MAPPER_WITH_BASE, ChildOfAbstract.class, "{}", ChildOfChild.class);
    }

    // 12-Mar-2023, tatu: As per [databind#2968] Child case should work like so, but
    //   alas fix for 2.x not directly portable to 3.0 so need to comment out
    @Test
    public void testWithoutBaseTypeAsDefault() throws Exception {
        for (Class<?> type : new Class<?>[] { Parent.class, Child.class }) {
            InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                    () -> MAPPER_WITHOUT_BASE.readerFor(type).readValue("{}"),
                    type.getSimpleName());
            verifyException(e, "missing type id property '@class'");
        }

        // but ok if not requiring type id
        _verifyRead(MAPPER_WITHOUT_BASE_OR_SUBTYPE_ID, Child.class, "{}", Child.class);
    }

    private void _verifyRead(ObjectMapper mapper, Class<?> type, String json,
            Class<?> expType) throws Exception {
        Object o = mapper.readerFor(type).readValue(json);
        assertEquals(expType, o.getClass(), "Reading "+type.getSimpleName()+" from "+json);
    }
}
