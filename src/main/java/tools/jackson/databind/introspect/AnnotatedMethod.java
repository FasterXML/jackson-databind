package tools.jackson.databind.introspect;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.Type;
import java.util.Objects;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.util.ClassUtil;

import static java.lang.invoke.MethodType.methodType;

import static tools.jackson.databind.util.ClassUtil.sneakyThrow;

public final class AnnotatedMethod
    extends AnnotatedWithParams
{
    // Invocation types for the arity-specific handles; constant so no per-use lookup
    private static final MethodType INVOKER_NULLARY_TYPE = methodType(Object.class);
    private static final MethodType INVOKER_UNARY_TYPE = methodType(Object.class, Object.class);
    private static final MethodType INVOKER_WITH_ARGS_TYPE
        = methodType(Object.class, Object.class, Object[].class);

    final protected transient Method _method;

    /**
     * Lazily resolved invocation handles, one per arity we support;
     * {@code volatile} so a racy first use is safely published (duplicate
     * resolution is harmless, handles are equivalent).
     */
    protected volatile MethodHandle _invokerNullary;
    protected volatile MethodHandle _invokerUnary;

    /**
     * Lazily resolved handle for {@link #callOnWith} and {@link #call(Object[])},
     * adapted to {@code (Object pojo, Object[] args)Object} (with {@code pojo}
     * ignored for static methods).
     * {@code volatile} so a racy first use is safely published (duplicate
     * resolution is harmless, handles are equivalent).
     */
    protected volatile MethodHandle _invokerWithArgs;

    // // Simple lazy-caching:

    /**
     * Lazily resolved raw parameter types; {@code volatile} to ensure safe
     * publication of the array contents (racy re-resolution is harmless).
     */
    protected volatile Class<?>[] _paramClasses;

    /*
    /**********************************************************************
    /* Life-cycle
    /**********************************************************************
     */

    public AnnotatedMethod(TypeResolutionContext ctxt, Method method,
            AnnotationMap classAnn, AnnotationMap[] paramAnnotations)
    {
        super(ctxt, classAnn, paramAnnotations);
        if (method == null) {
            throw new IllegalArgumentException("Cannot construct AnnotatedMethod with null Method");
        }
        _method = method;
    }

    @Override
    public AnnotatedMethod withAnnotations(AnnotationMap ann) {
        return new AnnotatedMethod(_typeContext, _method, ann, _paramAnnotations);
    }

    @Override
    public Method getAnnotated() { return _method; }

    @Override
    public int getModifiers() { return _method.getModifiers(); }

    @Override
    public String getName() { return _method.getName(); }

    /**
     * For methods, this returns declared return type, which is only
     * useful with getters (setters do not return anything; hence `Void`
     * would be returned here)
     */
    @Override
    public JavaType getType() {
        return _typeContext.resolveType(_method.getGenericReturnType());
    }

    /**
     * For methods, this returns declared return type, which is only
     * useful with getters (setters do not usually return anything;
     * hence "void" type is returned here)
     */
    @Override
    public Class<?> getRawType() {
        return _method.getReturnType();
    }

    /*
    /**********************************************************************
    /* AnnotatedWithParams
    /**********************************************************************
     */

    @Override
    public final Object call() throws Exception {
        try {
            return _invokerNullaryHandle().invokeExact();
        } catch (final Throwable e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * {@inheritDoc}
     *<p>
     * Note: no instance is passed, so calling a non-static method fails;
     * use {@link #callOnWith} for those.
     */
    @Override
    public final Object call(Object[] args) throws Exception {
        try {
            // Only used for static (factory) methods, so no instance to pass
            return _invokerWithArgsHandle().invokeExact((Object) null, args);
        } catch (final Throwable e) {
            throw sneakyThrow(e);
        }
    }

    @Override
    public final Object call1(Object arg) throws Exception {
        try {
            return _invokerUnaryHandle().invokeExact(arg);
        } catch (final Throwable e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * @deprecated Since 3.4: not used by Jackson itself, to be removed from 4.0
     */
    @Deprecated // since 3.4
    public final Object callOn(Object pojo) throws Exception {
        try {
            return _invokerUnaryHandle().invokeExact(pojo);
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    public final Object callOnWith(Object pojo, Object... args) throws Exception {
        try {
            return _invokerWithArgsHandle().invokeExact(pojo, args);
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private MethodHandle _invokerNullaryHandle() throws IllegalAccessException {
        MethodHandle h = _invokerNullary;
        if (h == null) {
            h = _unreflect().asType(INVOKER_NULLARY_TYPE);
            _invokerNullary = h;
        }
        return h;
    }

    private MethodHandle _invokerUnaryHandle() throws IllegalAccessException {
        MethodHandle h = _invokerUnary;
        if (h == null) {
            h = _unreflect().asType(INVOKER_UNARY_TYPE);
            _invokerUnary = h;
        }
        return h;
    }

    // Adapted once so that calls need neither `bindTo()` nor `invokeWithArguments()`:
    // both create and adapt a new handle on every call
    private MethodHandle _invokerWithArgsHandle() throws IllegalAccessException {
        MethodHandle h = _invokerWithArgs;
        if (h == null) {
            try {
                h = _unreflect().asSpreader(Object[].class, _method.getParameterCount());
                if (Modifier.isStatic(_method.getModifiers())) { // pojo ignored
                    h = MethodHandles.dropArguments(h, 0, Object.class);
                }
                h = h.asType(INVOKER_WITH_ARGS_TYPE);
            } catch (IllegalArgumentException e) {
                // [databind#6531] A legal JVM signature can exceed the method handle slot limit.
                try {
                    h = MethodHandles.lookup().findVirtual(AnnotatedMethod.class,
                            "_callReflectively", INVOKER_WITH_ARGS_TYPE).bindTo(this);
                } catch (NoSuchMethodException impossible) {
                    throw new IllegalStateException(impossible);
                }
            }
            _invokerWithArgs = h;
        }
        return h;
    }

    private Object _callReflectively(Object pojo, Object[] args) throws Throwable {
        try {
            return _method.invoke(pojo, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /**
     * Note: caller is expected to have called {@code ClassUtil.checkAndFixAccess()}
     * already; access checks are suppressed for an accessible {@link Method}.
     */
    private MethodHandle _unreflect() throws IllegalAccessException {
        // [databind#5231], [databind#6426] A varargs member unreflects to a variable-arity
        // handle, which would collect the (already array-valued) trailing argument into
        // another array when adapted: so all handles must be fixed-arity
        return MethodHandles.lookup().unreflect(_method).asFixedArity();
    }

    /*
    /**********************************************************************
    /* AnnotatedMember impl
    /**********************************************************************
     */

    @Override
    public int getParameterCount() {
        return _method.getParameterCount();
    }

    @Override
    public Class<?> getRawParameterType(int index)
    {
        Class<?>[] types = getRawParameterTypes();
        return (index >= types.length) ? null : types[index];
    }

    @Override
    public JavaType getParameterType(int index) {
        Type[] types = _method.getGenericParameterTypes();
        if (index >= types.length) {
            return null;
        }
        return _typeContext.resolveType(types[index]);
    }

    @Override
    public Parameter[] getNativeParameters() {
        return _method.getParameters();
    }

    @Override
    public Class<?> getDeclaringClass() { return _method.getDeclaringClass(); }

    @Override
    public Method getMember() { return _method; }

    @Override
    public void setValue(Object pojo, Object value) throws IllegalArgumentException
    {
        try {
            _method.invoke(pojo, value);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalArgumentException("Failed to setValue() with method "
                    +getFullName()+": "+ClassUtil.exceptionMessage(e), e);
        }
    }

    @Override
    public Object getValue(Object pojo) throws IllegalArgumentException
    {
        try {
            return _method.invoke(pojo, (Object[]) null);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalArgumentException("Failed to getValue() with method "
                    +getFullName()+": "+ClassUtil.exceptionMessage(e), e);
        }
    }

    /*
    /**********************************************************************
    /* Extended API, generic
    /**********************************************************************
     */

    @Override
    public String getFullName() {
        final String methodName = super.getFullName();
        switch (getParameterCount()) {
        case 0:
            return methodName+"()";
        case 1:
            return methodName+"("+getRawParameterType(0).getName()+")";
        default:
        }
        return "%s(%d params)".formatted(super.getFullName(), getParameterCount());
    }

    public Class<?>[] getRawParameterTypes()
    {
        Class<?>[] types = _paramClasses;
        if (types == null) {
            types = _method.getParameterTypes();
            _paramClasses = types;
        }
        return types;
    }

    public Class<?> getRawReturnType() {
        return _method.getReturnType();
    }

    /*
    /**********************************************************************
    /* Other
    /**********************************************************************
     */

    @Override
    public String toString() {
        return "[method "+getFullName()+"]";
    }

    @Override
    public int hashCode() {
        return _method.hashCode();
    }

    @Override
    public boolean equals(Object o) {
        if (o == this) return true;
        if (!ClassUtil.hasClass(o, getClass())) {
            return false;
        }
        AnnotatedMethod other = (AnnotatedMethod) o;
        return Objects.equals(_method, other._method);
    }
}
