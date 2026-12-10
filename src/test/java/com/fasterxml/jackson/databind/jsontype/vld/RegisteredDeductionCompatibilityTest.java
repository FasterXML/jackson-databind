package com.fasterxml.jackson.databind.jsontype.vld;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.jsontype.*;
import com.fasterxml.jackson.databind.jsontype.impl.StdTypeResolverBuilder;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class RegisteredDeductionCompatibilityTest extends DatabindTestUtil {
    static class Point { public int x; }
    static class Circle { public int radius; }
    static class ShapeHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
        @JsonSubTypes({@JsonSubTypes.Type(value = Point.class, name = "point"),
                @JsonSubTypes.Type(Circle.class)})
        public Object shape;
    }

    static class ModuleHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
        public Object shape;
    }

    private final ObjectMapper blocking = jsonMapperBuilder()
            .enable(MapperFeature.BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES).build();
    private final String pointJson = a2q("{'shape':{'x':3}}");

    @Test
    public void annotatedRegistrationWithBlocking() throws Exception {
        assertEquals(3, assertInstanceOf(Point.class, blocking.readValue(pointJson, ShapeHolder.class).shape).x);
        assertEquals(5, assertInstanceOf(Circle.class, blocking.readValue(a2q("{'shape':{'radius':5}}"), ShapeHolder.class).shape).radius);
    }

    @Test
    public void programmaticRegistrationWithBlocking() throws Exception {
        blocking.registerSubtypes(new NamedType(Point.class, "point"));
        assertEquals(3, assertInstanceOf(Point.class, blocking.readValue(pointJson, ModuleHolder.class).shape).x);
    }

    @Test
    public void noRegisteredTypesStillDenied() {
        assertThrows(InvalidDefinitionException.class, () -> blocking.readValue(pointJson, ModuleHolder.class));
    }

    @Test
    public void explicitBaseDenialWinsOverRegistration() {
        ObjectMapper mapper = jsonMapperBuilder().enable(MapperFeature.BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES)
                .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                        .denyForExactBaseType(Object.class).allowIfSubType(Point.class).build())
                .build();
        assertThrows(InvalidDefinitionException.class, () -> mapper.readValue(pointJson, ShapeHolder.class));
    }

    @Test
    public void lookupIsLimitedToRegisteredTypes() throws Exception {
        JavaType base = blocking.constructType(Object.class);
        TypeIdResolver ids = new StdTypeResolverBuilder().init(JsonTypeInfo.Id.DEDUCTION, null)
                .buildTypeDeserializer(blocking.getDeserializationConfig(), base,
                        Collections.singletonList(new NamedType(Point.class))).getTypeIdResolver();
        assertEquals(Point.class, ids.typeFromId(blocking.getDeserializationContext(), Point.class.getName()).getRawClass());
        assertThrows(InvalidTypeIdException.class, () -> ids.typeFromId(blocking.getDeserializationContext(), Circle.class.getName()));
    }
}
