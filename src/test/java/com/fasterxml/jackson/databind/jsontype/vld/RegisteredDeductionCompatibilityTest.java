package com.fasterxml.jackson.databind.jsontype.vld;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.annotation.JsonTypeIdResolver;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.jsontype.*;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6563]: Deduction must only resolve registered subtypes, never type ids
// from input (like "wrapper array" type ids), regardless of BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES
public class RegisteredDeductionCompatibilityTest extends DatabindTestUtil {
    static class Point { public int x; }
    static class Circle { public int radius; }
    // Not registered as a subtype anywhere
    public static class Unregistered { public int x; }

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

    private final String pointJson = a2q("{'shape':{'x':3}}");
    private final String unregisteredJson = a2q("{'shape':['"+Unregistered.class.getName()+"',{'x':3}]}");

    private ObjectMapper mapper(boolean blockUnsafe) {
        return jsonMapperBuilder()
                .configure(MapperFeature.BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES, blockUnsafe)
                .build();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void annotatedRegistration(boolean blockUnsafe) throws Exception {
        ObjectMapper mapper = mapper(blockUnsafe);
        assertEquals(3, assertInstanceOf(Point.class, mapper.readValue(pointJson, ShapeHolder.class).shape).x);
        assertEquals(5, assertInstanceOf(Circle.class,
                mapper.readValue(a2q("{'shape':{'radius':5}}"), ShapeHolder.class).shape).radius);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void programmaticRegistration(boolean blockUnsafe) throws Exception {
        ObjectMapper mapper = mapper(blockUnsafe);
        mapper.registerSubtypes(new NamedType(Point.class, "point"));
        assertEquals(3, assertInstanceOf(Point.class, mapper.readValue(pointJson, ModuleHolder.class).shape).x);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void customResolverHandlesRegisteredSubtype(boolean blockUnsafe) throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        CustomHolder holder = mapper(blockUnsafe).readerFor(CustomHolder.class)
                .withAttribute(PointResolver.class, called).readValue(pointJson);
        assertTrue(called.get());
        assertEquals(3, assertInstanceOf(Point.class, holder.shape).x);
    }

    // No type id ever accepted from input: not even class name of a registered subtype
    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void classNameFromInputRejected(boolean blockUnsafe) {
        ObjectMapper mapper = mapper(blockUnsafe);
        for (Class<?> type : new Class<?>[] { Point.class, Unregistered.class }) {
            String json = a2q("{'shape':['"+type.getName()+"',{'x':3}]}");
            InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                    () -> mapper.readValue(json, ShapeHolder.class));
            verifyException(e, "Unexpected input");
            // also with no subtypes at all
            assertThrows(InvalidTypeIdException.class,
                    () -> mapper.readValue(json, ModuleHolder.class));
            // and custom resolver is not even asked
            AtomicBoolean called = new AtomicBoolean();
            assertThrows(InvalidTypeIdException.class,
                    () -> mapper.readerFor(CustomHolder.class)
                        .withAttribute(PointResolver.class, called).readValue(json));
            assertFalse(called.get());
        }
    }

    // With `defaultImpl`, Array is given to it as-is (no type id read)
    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void classNameFromInputNotUsedWithDefaultImpl(boolean blockUnsafe) {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper(blockUnsafe).readValue(unregisteredJson, DefaultHolder.class));
        assertEquals(Point.class, e.getTargetType());
    }
}
