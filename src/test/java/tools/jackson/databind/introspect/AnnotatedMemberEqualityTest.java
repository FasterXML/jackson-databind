package tools.jackson.databind.introspect;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

public class AnnotatedMemberEqualityTest extends DatabindTestUtil
{
    static class SomeBean {
        private String value;

        public SomeBean(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }

    static class NoArgBean {
        public NoArgBean() { }
    }

    static class FactoryBean {
        String name;
        int count;

        public static FactoryBean create() {
            return new FactoryBean();
        }

        public static FactoryBean create(String name, int count) {
            FactoryBean bean = new FactoryBean();
            bean.name = name;
            bean.count = count;
            return bean;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // [databind#3187]
    @Test
    public void testAnnotatedMemberEquality() {
        AnnotatedClass instance1 = _resolve(SomeBean.class);
        AnnotatedClass instance2 = _resolve(SomeBean.class);
        assertEquals(instance1, instance2);

        AnnotatedConstructor constructor1 = instance1.getConstructors().get(0);
        AnnotatedConstructor constructor2 = instance2.getConstructors().get(0);
        assertEquals(constructor1.getAnnotated(), constructor2.getAnnotated());
        assertEquals(constructor1, constructor2);
        assertEquals(constructor1.getParameter(0), constructor2.getParameter(0));

        String methodName = "setValue";
        Class<?>[] paramTypes = {String.class};
        AnnotatedMethod method1 = instance1.findMethod(methodName, paramTypes);
        AnnotatedMethod method2 = instance2.findMethod(methodName, paramTypes);
        assertEquals(method1.getAnnotated(), method2.getAnnotated());
        assertEquals(method1, method2);
        assertEquals(method1.getParameter(0), method2.getParameter(0));

        AnnotatedField field1 = instance1.fields().iterator().next();
        AnnotatedField field2 = instance2.fields().iterator().next();
        assertEquals(field1.getAnnotated(), field2.getAnnotated());
        assertEquals(field1, field2);
    }

    @Test
    public void testAnnotatedConstructorRawParameterTypeIsCached() {
        AnnotatedConstructor constructor = _resolve(SomeBean.class).getConstructors().get(0);

        assertNull(constructor._paramClasses);
        assertEquals(String.class, constructor.getRawParameterType(0));
        Class<?>[] paramTypes = constructor._paramClasses;
        assertNull(constructor.getRawParameterType(1));
        assertSame(paramTypes, constructor._paramClasses);
    }

    // [databind#6187]: invokers not constructed eagerly, and only the one used is built
    @Test
    public void annotatedConstructorBuildsInvokersLazily() throws Exception {
        AnnotatedConstructor constructor = _resolve(SomeBean.class).getConstructors().get(0);
        _assertInvokers("ctor, initial", constructor, false, false, false);

        SomeBean created = (SomeBean) constructor.call(new Object[] { "x" });
        assertEquals("x", created.getValue());
        _assertInvokers("ctor, call(args)", constructor, false, false, true);

        SomeBean viaCall1 = (SomeBean) constructor.call1("y");
        assertEquals("y", viaCall1.getValue());
        _assertInvokers("ctor, call1()", constructor, false, true, true);

        // and then nullary constructor
        constructor = _resolve(NoArgBean.class).getDefaultConstructor();
        assertNotNull(constructor);
        _assertInvokers("default ctor, initial", constructor, false, false, false);
        Object noArg = constructor.call();
        assertEquals(NoArgBean.class, noArg.getClass());
        _assertInvokers("default ctor, call()", constructor, true, false, false);
    }

    // [databind#6198]: same for methods
    @SuppressWarnings("deprecation")
    @Test
    public void annotatedMethodBuildsInvokersLazily() throws Exception {
        AnnotatedClass instance = _resolve(SomeBean.class);
        AnnotatedMethod getter = instance.findMethod("getValue", new Class<?>[0]);
        assertNotNull(getter);
        _assertInvokers("getter, initial", getter, false, false, false);
        assertEquals("x", getter.callOn(new SomeBean("x")));
        _assertInvokers("getter, callOn()", getter, false, true, false);

        AnnotatedMethod setter = instance.findMethod("setValue", new Class<?>[] { String.class });
        SomeBean bean = new SomeBean("old");
        setter.callOnWith(bean, "new");
        assertEquals("new", bean.getValue());
        _assertInvokers("setter, callOnWith()", setter, false, false, true);

        AnnotatedClass factoryClass = _resolve(FactoryBean.class);
        AnnotatedMethod factory = _findFactory(factoryClass, 0);
        Object created = factory.call();
        assertEquals(FactoryBean.class, created.getClass());
        _assertInvokers("factory, call()", factory, true, false, false);

        factory = _findFactory(factoryClass, 2);
        FactoryBean created2 = (FactoryBean) factory.call(new Object[] { "x", 3 });
        assertEquals("x", created2.name);
        assertEquals(3, created2.count);
        _assertInvokers("factory, call(args)", factory, false, false, true);
    }

    private AnnotatedClass _resolve(Class<?> cls) {
        DeserializationConfig context = MAPPER.deserializationConfig();
        return AnnotatedClassResolver.resolve(context, MAPPER.constructType(cls), context);
    }

    private AnnotatedMethod _findFactory(AnnotatedClass ac, int paramCount) {
        for (AnnotatedMethod m : ac.getFactoryMethods()) {
            if ("create".equals(m.getName()) && m.getParameterCount() == paramCount) {
                return m;
            }
        }
        fail("No 'create' factory method with "+paramCount+" parameters");
        return null;
    }

    private void _assertInvokers(String desc, AnnotatedConstructor ctor,
            boolean expNullary, boolean expUnary, boolean expWithArgs) {
        _assertInvokers(desc, ctor._invokerNullary, ctor._invokerUnary, ctor._invokerWithArgs,
                expNullary, expUnary, expWithArgs);
    }

    private void _assertInvokers(String desc, AnnotatedMethod method,
            boolean expNullary, boolean expUnary, boolean expWithArgs) {
        _assertInvokers(desc, method._invokerNullary, method._invokerUnary, method._invokerWithArgs,
                expNullary, expUnary, expWithArgs);
    }

    private void _assertInvokers(String desc, Object nullary, Object unary, Object withArgs,
            boolean expNullary, boolean expUnary, boolean expWithArgs) {
        assertEquals(expNullary, nullary != null, desc+": nullary invoker");
        assertEquals(expUnary, unary != null, desc+": unary invoker");
        assertEquals(expWithArgs, withArgs != null, desc+": with-args invoker");
    }
}
