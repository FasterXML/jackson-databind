package com.fasterxml.jackson.databind.jsontype.vld;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.annotation.JsonTypeIdResolver;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.jsontype.*;
import com.fasterxml.jackson.databind.jsontype.impl.StdTypeResolverBuilder;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;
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

    static class CustomHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
        @JsonSubTypes(@JsonSubTypes.Type(Point.class))
        @JsonTypeIdResolver(PointResolver.class)
        public Object shape;
    }

    static class DefaultHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION, defaultImpl = Point.class)
        public Object shape;
    }

    static class PointResolver extends TypeIdResolverBase {
        @Override public JsonTypeInfo.Id getMechanism() { return JsonTypeInfo.Id.CUSTOM; }
        @Override public String idFromValue(Object value) { return Point.class.getName(); }
        @Override public String idFromValueAndType(Object value, Class<?> type) { return Point.class.getName(); }

        @Override
        public JavaType typeFromId(DatabindContext ctxt, String id) {
            ((AtomicBoolean) ctxt.getAttribute(PointResolver.class)).set(true);
            return ctxt.constructType(Point.class);
        }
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
    public void customResolverHandlesRegisteredSubtype() throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        CustomHolder holder = blocking.readerFor(CustomHolder.class)
                .withAttribute(PointResolver.class, called).readValue(pointJson);
        assertTrue(called.get());
        assertEquals(3, assertInstanceOf(Point.class, holder.shape).x);
    }

    @Test
    public void explicitDefaultWithoutRegistrations() throws Exception {
        DefaultHolder holder = blocking.readValue(pointJson, DefaultHolder.class);
        assertEquals(3, assertInstanceOf(Point.class, holder.shape).x);
        holder = blocking.readValue(a2q("{'shape':{}}"), DefaultHolder.class);
        assertInstanceOf(Point.class, holder.shape);
    }

    @Test
    public void noRegisteredTypesStillDenied() {
        assertThrows(InvalidDefinitionException.class, () -> blocking.readValue(pointJson, ModuleHolder.class));
    }

    // Base type of deduction is only validated by the validator that blocking of
    // unsafe base types puts in place: custom validators behave as before (subtypes
    // still validated), whether blocking is enabled or not
    @Test
    public void customValidatorBaseDenialNotAppliedToDeduction() throws Exception {
        for (boolean blockUnsafe : new boolean[] { false, true }) {
            ObjectMapper mapper = jsonMapperBuilder()
                    .configure(MapperFeature.BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES, blockUnsafe)
                    .polymorphicTypeValidator(BasicPolymorphicTypeValidator.builder()
                            .denyForExactBaseType(Object.class).allowIfSubType(Point.class).build())
                    .build();
            assertEquals(3, assertInstanceOf(Point.class, mapper.readValue(pointJson, ShapeHolder.class).shape).x);
            assertEquals(3, assertInstanceOf(Point.class, mapper.readValue(pointJson, DefaultHolder.class).shape).x);
            CustomHolder custom = mapper.readerFor(CustomHolder.class)
                    .withAttribute(PointResolver.class, new AtomicBoolean())
                    .readValue(pointJson);
            assertEquals(3, assertInstanceOf(Point.class, custom.shape).x);
            // but subtypes are still validated: `Circle` not allowed
            assertThrows(InvalidTypeIdException.class,
                    () -> mapper.readValue(a2q("{'shape':{'radius':5}}"), ShapeHolder.class));
        }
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

    @Test
    public void customResolverCannotReturnAnUnregisteredType() {
        JavaType base = blocking.constructType(Object.class);
        JavaType unregistered = blocking.constructType(Circle.class);
        TypeIdResolver custom = new PointResolver() {
            @Override
            public JavaType typeFromId(DatabindContext ctxt, String id) {
                assertEquals(Point.class.getName(), id);
                return unregistered;
            }
        };
        TypeIdResolver ids = new StdTypeResolverBuilder().init(JsonTypeInfo.Id.DEDUCTION, custom)
                .buildTypeDeserializer(blocking.getDeserializationConfig(), base,
                        Collections.singletonList(new NamedType(Point.class))).getTypeIdResolver();
        assertThrows(InvalidTypeIdException.class,
                () -> ids.typeFromId(blocking.getDeserializationContext(), Point.class.getName()));
        assertThrows(InvalidTypeIdException.class,
                () -> ids.typeFromId(blocking.getDeserializationContext(), Circle.class.getName()));
    }
}
