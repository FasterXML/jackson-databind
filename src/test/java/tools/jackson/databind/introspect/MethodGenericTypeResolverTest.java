package tools.jackson.databind.introspect;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.type.TypeBindings;

import static org.junit.jupiter.api.Assertions.*;

public class MethodGenericTypeResolverTest extends DatabindTestUtil
{
    private static final TypeResolutionContext EMPTY_CONTEXT =
            new TypeResolutionContext.Empty(defaultTypeFactory());

    public static <T> AtomicReference<T> simple(T input) {
        throw new UnsupportedOperationException();
    }

    public static AtomicReference<?> noGenerics(String input) {
        throw new UnsupportedOperationException();
    }

    public static <T> Map<T, T> mapWithSameKeysAndValues(List<T> input) {
        throw new UnsupportedOperationException();
    }

    public static <T> Map<?, ?> disconnected(List<T> input) {
        throw new UnsupportedOperationException();
    }

    public static <A, B> Map<A, B> multipleTypeVariables(Map<A, B> input) {
        throw new UnsupportedOperationException();
    }

    public static <A, B> Map<? extends A, ? extends B> multipleTypeVariablesWithUpperBound(Map<A, B> input) {
        throw new UnsupportedOperationException();
    }

    public static class StubA {
        private final String value;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        StubA(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }

    public static class StubB extends StubA {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public StubB(String value) {
            super(value);
        }
    }

    // Cases where no bindings can (or need to) be resolved
    @Test
    public void testNoBindings() {
        assertNull(_bind("noGenerics", type(String.class)));
        assertNull(_bind("simple", type(AtomicReference.class)));
        // Result does not use type variables
        assertNull(_bind("disconnected", type(new TypeReference<Map<String, String>>() { })));
        assertNull(_bind("noGenerics", type(new TypeReference<Map<String, String>>() { })));
        // Mapping the result to a common supertype is not supported.
        assertNull(_bind("multipleTypeVariables", type(new TypeReference<HashMap<Integer, Long>>() { })));
    }

    @Test
    public void testWithRepeatedGenericInReturn() {
        assertEquals(asMap("T", type(String.class)),
                asMap(_bind("mapWithSameKeysAndValues", type(new TypeReference<Map<String, String>>() { }))));

        // With increasing specificity
        TypeBindings bindingsAb = _bind("mapWithSameKeysAndValues",
                type(new TypeReference<Map<StubA, StubB>>() { }));
        TypeBindings bindingsBa = _bind("mapWithSameKeysAndValues",
                type(new TypeReference<Map<StubB, StubA>>() { }));
        assertEquals(asMap(bindingsBa), asMap(bindingsAb));
        assertEquals(asMap(bindingsBa), asMap("T", type(StubB.class)));
    }

    @Test
    public void testMultipleTypeVariables() {
        final JavaType resultType = type(new TypeReference<Map<Integer, Long>>() { });
        final Map<String, JavaType> exp = asMap("A", type(Integer.class), "B", type(Long.class));
        assertEquals(exp, asMap(_bind("multipleTypeVariables", resultType)));
        // and with upper bounds
        assertEquals(exp, asMap(_bind("multipleTypeVariablesWithUpperBound", resultType)));
    }

    private static TypeBindings _bind(String methodName, JavaType resultType) {
        return MethodGenericTypeResolver.bindMethodTypeParameters(
                method(methodName), resultType, EMPTY_CONTEXT);
    }

    private static Method method(String name) {
        Method result = null;
        for (Method method : MethodGenericTypeResolverTest.class.getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) && name.equals(method.getName())) {
                if (result != null) {
                    throw new AssertionError("Multiple methods discovered with name "
                            + name + ": " + result + " and " + method);
                }
                result = method;
            }
        }
        assertNotNull(result, "Failed to find method");
        return result;
    }

    private static JavaType type(TypeReference<?> reference) {
        return type(reference.getType());
    }

    private static JavaType type(Type type) {
        return EMPTY_CONTEXT.resolveType(type);
    }

    private static Map<String, JavaType> asMap(TypeBindings bindings) {
        assertNotNull(bindings);
        Map<String, JavaType> result = new HashMap<>(bindings.size());
        for (int i = 0; i < bindings.size(); i++) {
            result.put(bindings.getBoundName(i), bindings.getBoundType(i));
        }
        assertEquals(bindings.size(), result.size());
        return result;
    }

    private static Map<String, JavaType> asMap(String name, JavaType javaType) {
        return Collections.singletonMap(name, javaType);
    }

    private static Map<String, JavaType> asMap(
            String name0, JavaType javaType0, String name1, JavaType javaType1) {
        Map<String, JavaType> result = new HashMap<>(2);
        result.put(name0, javaType0);
        result.put(name1, javaType1);
        return result;
    }
}
