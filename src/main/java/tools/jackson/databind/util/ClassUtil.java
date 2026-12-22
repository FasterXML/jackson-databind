package tools.jackson.databind.util;

import java.io.Closeable;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Stream;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.core.util.Named;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.PropertyName;
import tools.jackson.databind.annotation.JacksonStdImpl;

public final class ClassUtil
{
    private final static Class<?> CLS_OBJECT = Object.class;

    private final static Ctor[] NO_CTORS = new Ctor[0];

    private final static Iterator<Object> EMPTY_ITERATOR = Collections.emptyIterator();

    private final static List<String> JDK_PREFIXES = Arrays.asList(
            "java.",
            "javax.",
            "jdk.",
            "sun.",
            "com.sun.");

    /*
    /**********************************************************************
    /* Simple factory methods
    /**********************************************************************
     */

    @SuppressWarnings("unchecked")
    public static <T> Iterator<T> emptyIterator() {
        return (Iterator<T>) EMPTY_ITERATOR;
    }

    /**
     * @since 2.19
     */
    public static <T> Stream<T> emptyStream() {
        // Looking at its implementation, seems there ought to be simpler/more
        // efficient way to create and return a shared singleton but... no luck
        // so far. So just use this for convenience for now:
        return Stream.empty();
    }

    /*
    /**********************************************************************
    /* Methods that deal with inheritance
    /**********************************************************************
     */

    public static List<Class<?>> findRawSuperTypes(Class<?> cls, Class<?> endBefore, boolean addClassItself) {
        if ((cls == null) || (cls == endBefore) || (cls == Object.class)) {
            return Collections.emptyList();
        }
        List<Class<?>> result = new ArrayList<Class<?>>(8);
        _addRawSuperTypes(cls, endBefore, result, addClassItself);
        return result;
    }

    /**
     * Method for finding all super classes (but not super interfaces) of given class,
     * starting with the immediate super class and ending in the most distant one.
     * Class itself is included if <code>addClassItself</code> is true.
     *<p>
     * NOTE: mostly/only called to resolve mix-ins as that's where we do not care
     * about fully-resolved types, just associated annotations.
     */
    public static List<Class<?>> findSuperClasses(Class<?> cls, Class<?> endBefore,
            boolean addClassItself) {
        List<Class<?>> result = new ArrayList<Class<?>>(8);
        if ((cls != null) && (cls != endBefore))  {
            if (addClassItself) {
                result.add(cls);
            }
            while ((cls = cls.getSuperclass()) != null) {
                if (cls == endBefore) {
                    break;
                }
                result.add(cls);
            }
        }
        return result;
    }

    private static void _addRawSuperTypes(Class<?> cls, Class<?> endBefore, Collection<Class<?>> result, boolean addClassItself) {
        if (cls == endBefore || cls == null || cls == Object.class) { return; }
        if (addClassItself) {
            if (result.contains(cls)) { // already added, no need to check supers
                return;
            }
            result.add(cls);
        }
        for (Class<?> intCls : cls.getInterfaces()) {
            _addRawSuperTypes(intCls, endBefore, result, true);
        }
        _addRawSuperTypes(cls.getSuperclass(), endBefore, result, true);
    }

    /*
    /**********************************************************************
    /* Class type detection methods
    /**********************************************************************
     */

    /**
     * @return Null if class might be a bean; type String (that identifies
     *   why it's not a bean) if not
     */
    public static String canBeABeanType(Class<?> type)
    {
        // First: language constructs that ain't beans:
        if (type.isAnnotation()) {
            return "annotation";
        }
        if (type.isArray()) {
            return "array";
        }
        if (Enum.class.isAssignableFrom(type)) {
            return "enum";
        }
        if (type.isPrimitive()) {
            return "primitive";
        }

        // Anything else? Seems valid, then
        return null;
    }

    public static String isLocalType(Class<?> type, boolean allowNonStatic)
    {
        /* As per [JACKSON-187], GAE seems to throw SecurityExceptions
         * here and there... and GAE itself has a bug, too
         * Bah. So we need to catch some wayward exceptions on GAE
         */
        try {
            final boolean isStatic = Modifier.isStatic(type.getModifiers());

            // one more: method locals, anonymous, are not good:
            // 23-Jun-2020, tatu: [databind#2758] With JDK14+ should allow
            //    local Record types, however
            if (!isStatic && hasEnclosingMethod(type)) {
                return "local/anonymous";
            }
            /* But how about non-static inner classes? Can't construct
             * easily (theoretically, we could try to check if parent
             * happens to be enclosing... but that gets convoluted)
             */
            if (!allowNonStatic) {
                if (!isStatic && getEnclosingClass(type) != null) {
                    return "non-static member class";
                }
            }
        }
        catch (SecurityException e) { }
        catch (NullPointerException e) { }
        return null;
    }

    /**
     * Method for finding enclosing class for non-static inner classes
     */
    public static Class<?> getOuterClass(Class<?> type)
    {
        // as above, GAE has some issues...
        if (!Modifier.isStatic(type.getModifiers())) {
            try {
                // one more: method locals, anonymous, are not good:
                if (hasEnclosingMethod(type)) {
                    return null;
                }
                return getEnclosingClass(type);
            } catch (SecurityException e) { }
        }
        return null;
    }

    /**
     * Helper method used to weed out dynamic Proxy types; types that do
     * not expose concrete method API that we could use to figure out
     * automatic Bean (property) based serialization.
     */
    public static boolean isProxyType(Class<?> type)
    {
        // As per [databind#57], should NOT disqualify JDK proxy:
        /*
        // Then: well-known proxy (etc) classes
        if (Proxy.isProxyClass(type)) {
            return true;
        }
        */
        String name = type.getName();
        // Hibernate uses proxies heavily as well:
        if (name.startsWith("net.sf.cglib.proxy.")
            || name.startsWith("org.hibernate.proxy.")) {
            return true;
        }
        // Not one of known proxies, nope:
        return false;
    }

    /**
     * Helper method that checks if given class is a concrete one;
     * that is, not an interface or abstract class.
     */
    public static boolean isConcrete(Class<?> type)
    {
        int mod = type.getModifiers();
        return (mod & (Modifier.INTERFACE | Modifier.ABSTRACT)) == 0;
    }

    public static boolean isConcrete(Member member)
    {
        int mod = member.getModifiers();
        return (mod & (Modifier.INTERFACE | Modifier.ABSTRACT)) == 0;
    }

    public static boolean isCollectionMapOrArray(Class<?> type)
    {
        if (type.isArray()) return true;
        if (Collection.class.isAssignableFrom(type)) return true;
        if (Map.class.isAssignableFrom(type)) return true;
        return false;
    }

    public static boolean isBogusClass(Class<?> cls) {
        return (cls == Void.class || cls == Void.TYPE);
    }

    /**
     * Helper method for detecting Java14-added {@code Record} types
     *
     * @deprecated Since 3.1 Just call {@code Class.isRecord()}
     */
    @Deprecated
    public static boolean isRecordType(Class<?> cls) {
        return cls.isRecord();
    }

    public static boolean isObjectOrPrimitive(Class<?> cls) {
        return (cls == CLS_OBJECT) || cls.isPrimitive();
    }

    /**
     * Whether given type is one that all array types are assignable to:
     * {@code Object}, {@code Serializable} or {@code Cloneable}.
     *
     * @since 3.1.8
     */
    public static boolean isArraySuperType(Class<?> cls) {
        return (cls == CLS_OBJECT) || (cls == java.io.Serializable.class)
                || (cls == Cloneable.class);
    }

    public static boolean hasClass(Object inst, Class<?> raw) {
        // 10-Nov-2016, tatu: Could use `Class.isInstance()` if we didn't care
        //    about being exactly that type
        return (inst != null) && (inst.getClass() == raw);
    }

    public static void verifyMustOverride(Class<?> expType, Object instance,
            String method)
    {
        if (instance.getClass() != expType) {
            throw new IllegalStateException("Sub-class %s (of class %s) must override method '%s'".formatted(
                    instance.getClass().getName(), expType.getName(), method));
        }
    }

    /*
    /**********************************************************************
    /* Exception handling; simple re-throw
    /**********************************************************************
     */

    /**
     * Helper method that will check if argument is an {@link Error},
     * and if so, (re)throw it; otherwise just return
     */
    public static Throwable throwIfError(Throwable t) {
        if (t instanceof Error error) {
            throw error;
        }
        return t;
    }

    /**
     * Helper method that will check if argument is an {@link RuntimeException},
     * and if so, (re)throw it; otherwise just return
     */
    public static Throwable throwIfRTE(Throwable t) {
        if (t instanceof RuntimeException rte) {
            throw rte;
        }
        return t;
    }

    /**
     * Helper method that will check if argument is an {@link IOException},
     * and if so, (re)throw it; otherwise just return
     */
    public static Throwable throwIfJacksonE(Throwable t) throws JacksonException {
        if (t instanceof JacksonException jacksonException) {
            throw jacksonException;
        }
        return t;
    }

    /*
    /**********************************************************************
    /* Exception handling; other
    /**********************************************************************
     */

    /**
     * Method that can be used to find the "root cause", innermost
     * of chained (wrapped) exceptions.
     */
    public static Throwable getRootCause(Throwable t)
    {
        // [databind#6654]: cause chain may contain a cycle; detect it by
        // advancing a second reference at half the speed
        Throwable slow = t;
        boolean advanceSlow = false;
        while (t.getCause() != null) {
            t = t.getCause();
            if (t == slow) { // cycle: no root, return last distinct one seen
                break;
            }
            if (advanceSlow) {
                slow = slow.getCause();
            }
            advanceSlow = !advanceSlow;
        }
        return t;
    }

    /**
     * Method that works like by calling {@link #getRootCause} and then
     * either throwing it (if instanceof {@link IOException}), or return.
     */
    public static Throwable throwRootCauseIfJacksonE(Throwable t) throws JacksonException {
        return throwIfJacksonE(getRootCause(t));
    }

    /**
     * Method that will wrap 't' as an {@link IllegalArgumentException} if it
     * is a checked exception; otherwise (runtime exception or error) throw as is
     */
    public static void throwAsIAE(Throwable t) {
        throwAsIAE(t, exceptionMessage(t));
    }

    /**
     * Method that will wrap 't' as an {@link IllegalArgumentException} (and with
     * specified message) if it
     * is a checked exception; otherwise (runtime exception or error) throw as is
     */
    public static void throwAsIAE(Throwable t, String msg)
    {
        throwIfRTE(t);
        throwIfError(t);
        throw new IllegalArgumentException(msg, t);
    }

    /**
     * Method that will locate the innermost exception for given Throwable;
     * and then wrap it as an {@link IllegalArgumentException} if it
     * is a checked exception; otherwise (runtime exception or error) throw as is
     */
    public static void unwrapAndThrowAsIAE(Throwable t)
    {
        throwAsIAE(getRootCause(t));
    }

    /**
     * Method that will locate the innermost exception for given Throwable;
     * and then wrap it as an {@link IllegalArgumentException} if it
     * is a checked exception; otherwise (runtime exception or error) throw as is
     */
    public static void unwrapAndThrowAsIAE(Throwable t, String msg)
    {
        throwAsIAE(getRootCause(t), msg);
    }

    /**
     * Throw an exception even if it's checked and not declared.
     */
    @SuppressWarnings("unchecked")
    public static <E extends Throwable> RuntimeException sneakyThrow(Throwable throwable) throws E {
        throw (E) throwable;
    }

    /**
     * Helper method that encapsulate logic in trying to close output generator
     * in case of failure; useful mostly in forcing flush()ing as otherwise
     * error conditions tend to be hard to diagnose. However, it is often the
     * case that output state may be corrupt so we need to be prepared for
     * secondary exception without masking original one.
     *<p>
     * Note that exception is thrown as-is if unchecked (likely case); if it is
     * checked, however, {@link RuntimeException} is thrown (except for
     * {@link IOException} which will be wrapped as {@link JacksonIOException}.
     *
     * @since 3.0 (with this name)
     */
    public static void closeOnFailAndThrowAsJacksonE(JsonGenerator g, Exception fail)
        throws JacksonException
    {
        // 04-Mar-2014, tatu: Let's try to prevent auto-closing of
        //    structures, which typically causes more damage.
        g.configure(StreamWriteFeature.AUTO_CLOSE_CONTENT, false);
        try {
            g.close();
        } catch (Exception e) {
            fail.addSuppressed(e);
        }
        throwIfJacksonE(fail);
        throwIfRTE(fail);
        if (fail instanceof IOException ioException) {
            throw JacksonIOException.construct(ioException, g);
        }
        throw new RuntimeException(fail);
    }

    /**
     * Helper method that encapsulate logic in trying to close given {@link Closeable}
     * in case of failure; useful mostly in forcing flush()ing as otherwise
     * error conditions tend to be hard to diagnose. However, it is often the
     * case that output state may be corrupt so we need to be prepared for
     * secondary exception without masking original one.
     */
    public static void closeOnFailAndThrowAsJacksonE(JsonGenerator g,
            AutoCloseable toClose, Exception fail)
        throws JacksonException
    {
        if (g != null) {
            g.configure(StreamWriteFeature.AUTO_CLOSE_CONTENT, false);
            try {
                g.close();
            } catch (Exception e) {
                fail.addSuppressed(e);
            }
        }
        if (toClose != null) {
            try {
                toClose.close();
            } catch (Exception e) {
                fail.addSuppressed(e);
            }
        }
        throwIfJacksonE(fail);
        throwIfRTE(fail);
        if (fail instanceof IOException ioException) {
            throw JacksonIOException.construct(ioException, g);
        }
        throw new RuntimeException(fail);
    }

    /**
     * Helper method for converting an exception thrown by {@link AutoCloseable#close()}
     * into {@link JacksonException}: needed since {@code close()} may throw any checked
     * {@code Exception} (and not just {@link IOException} as {@link Closeable} does), and
     * such failure must not be leaked as plain {@link RuntimeException}.
     *
     * @since 3.3
     */
    public static JacksonException closeFailureAsJacksonE(JsonGenerator g,
            AutoCloseable value, Exception fail)
    {
        if (fail instanceof JacksonException jacksonException) { // pass through as-is
            return jacksonException;
        }
        if (fail instanceof IOException ioException) {
            return JacksonIOException.construct(ioException, g);
        }
        return DatabindException.from(g, String.format("Failed to close value of type %s: %s",
                classNameOf(value), exceptionMessage(fail)), fail);
    }

    /*
    /**********************************************************************
    /* Instantiation
    /**********************************************************************
     */

    /**
     * Method that can be called to try to create an instantiate of
     * specified type. Instantiation is done using default no-argument
     * constructor.
     *
     * @param canFixAccess Whether it is possible to try to change access
     *   rights of the default constructor (in case it is not publicly
     *   accessible) or not.
     *
     * @throws IllegalArgumentException If instantiation fails for any reason;
     *    except for cases where constructor throws an unchecked exception
     *    (which will be passed as is)
     */
    public static <T> T createInstance(Class<T> cls, boolean canFixAccess)
        throws IllegalArgumentException
    {
        Constructor<T> ctor = findConstructor(cls, canFixAccess);
        if (ctor == null) {
            throw new IllegalArgumentException("Class "+cls.getName()+" has no default (no arg) constructor");
        }
        try {
            return ctor.newInstance();
        } catch (Exception e) {
            ClassUtil.unwrapAndThrowAsIAE(e, "Failed to instantiate class "+cls.getName()+", problem: "
        +exceptionMessage(e));
            return null;
        }
    }

    public static <T> Constructor<T> findConstructor(Class<T> cls, boolean forceAccess)
        throws IllegalArgumentException
    {
        try {
            Constructor<T> ctor = cls.getDeclaredConstructor();
            if (forceAccess) {
                checkAndFixAccess(ctor, forceAccess);
            } else {
                // Has to be public...
                if (!Modifier.isPublic(ctor.getModifiers())) {
                    throw new IllegalArgumentException("Default constructor for "+cls.getName()+" is not accessible (non-public?): not allowed to try modify access via Reflection: cannot instantiate type");
                }
            }
            return ctor;
        } catch (NoSuchMethodException e) {
            return null;
        } catch (Exception e) {
            ClassUtil.unwrapAndThrowAsIAE(e, "Failed to find default constructor of class "+cls.getName()
                +", problem: "+exceptionMessage(e));
        }
        return null;
    }

    /*
    /**********************************************************************
    /* Class name, description access
    /**********************************************************************
     */

    public static Class<?> classOf(Object inst) {
        if (inst == null) {
            return null;
        }
        return inst.getClass();
    }

    public static Class<?> rawClass(JavaType t) {
        if (t == null) {
            return null;
        }
        return t.getRawClass();
    }

    public static <T> T nonNull(T valueOrNull, T defaultValue) {
        return (valueOrNull == null) ? defaultValue : valueOrNull;
    }

    public static String nullOrToString(Object value) {
        if (value == null) {
            return null;
        }
        return value.toString();
    }

    public static String nonNullString(String str) {
        if (str == null) {
            return "";
        }
        return str;
    }

    public static String quotedOr(Object str, String forNull) {
        if (str == null) {
            return forNull;
        }
        return "\"" + str + "\"";
    }

    /*
    /**********************************************************************
    /* Type name, name, desc handling methods
    /**********************************************************************
     */

    /**
     * Helper method used to construct appropriate description
     * when passed either type (Class) or an instance; in latter
     * case, class of instance is to be used.
     */
    public static String getClassDescription(Object classOrInstance)
    {
        if (classOrInstance == null) {
            return "unknown";
        }
        Class<?> cls = (classOrInstance instanceof Class<?> clsInstance) ?
            clsInstance : classOrInstance.getClass();
        return nameOf(cls);
    }

    /**
     * Helper method to create and return "backticked" description of given
     * resolved type (or, {@code "null"} if {@code null} passed), similar
     * to return vaue of {@link #getClassDescription(Object)}.
     *
     * @param fullType Fully resolved type or null
     * @return String description of type including generic type parameters, surrounded
     *   by backticks, if type passed; or string "null" if {code null} passed
     */
    public static String getTypeDescription(JavaType fullType)
    {
        if (fullType == null) {
            return "[null]";
        }
        // 07-Dec-2023, tatu: Instead of cryptic notation for array types
        //    (JLS-specified for JDK deserialization), let's use trailing "[]"s
        //    to indicate dimensions instead
        int arrays = 0;
        while (fullType.isArrayType()) {
            ++arrays;
            fullType = fullType.getContentType();
        }
        StringBuilder sb = new StringBuilder(80).append('`');
        sb.append(fullType.toCanonical());
        while (arrays-- > 0) {
            sb.append("[]");
        }
        return sb.append('`').toString();
    }

    /**
     * Helper method used to construct appropriate description
     * when passed either type (Class) or an instance; in latter
     * case, class of instance is to be used.
     */
    public static String classNameOf(Object inst) {
        if (inst == null) {
            return "[null]";
        }
        Class<?> raw = (inst instanceof Class<?> clsInstance) ? clsInstance : inst.getClass();
        return nameOf(raw);
    }

    /**
     * Returns either `cls.getName()` (if `cls` not null),
     * or "[null]" if `cls` is null.
     */
    public static String nameOf(Class<?> cls) {
        if (cls == null) {
            return "[null]";
        }
        int index = 0;
        while (cls.isArray()) {
            ++index;
            cls = cls.getComponentType();
        }
        String base = cls.isPrimitive() ? cls.getSimpleName() : cls.getName();
        if (index > 0) {
            StringBuilder sb = new StringBuilder(base);
            do {
                sb.append("[]");
            } while (--index > 0);
            base = sb.toString();
        }
        return backticked(base);
    }

    /**
     * Returns either single-quoted (apostrophe) {@code 'named.getName()'} (if {@code named} not null),
     * or "[null]" if {@code named} is null.
     */
    public static String nameOf(Named named) {
        if (named == null) {
            return "[null]";
        }
        return apostrophed(named.getName());
    }

    /**
     * Returns either single-quoted (apostrophe) {@code 'name'} (if {@code name} not null),
     * or "[null]" if {@code name} is null.
     */
    public static String name(String name) {
        if (name == null) {
            return "[null]";
        }
        return apostrophed(name);
    }

    /**
     * Returns either single-quoted (apostrophe) {@code 'name'} (if {@code name} not null),
     * or "[null]" if {@code name} is null.
     */
    public static String name(PropertyName name) {
        if (name == null) {
            return "[null]";
        }
        // 26-Aug-2020, tatu: Should we consider namespace somehow?
        return apostrophed(name.getSimpleName());
    }

    /*
    /**********************************************************************
    /* Other escaping, description access
    /**********************************************************************
     */

    /**
     * Returns either {@code `text`} (backtick-quoted) or {@code [null]}.
     */
    public static String backticked(String text) {
        if (text == null) {
            return "[null]";
        }
        return new StringBuilder(text.length()+2).append('`').append(text).append('`').toString();
    }

    /**
     * Returns either {@code 'text'} (single-quoted) or {@code [null]}.
     */
    public static String apostrophed(String text) {
        if (text == null) {
            return "[null]";
        }
        return new StringBuilder(text.length()+2).append('\'').append(text).append('\'').toString();
    }

    /**
     * Helper method that returns {@link Throwable#getMessage()} for all other exceptions
     * except for (a) {@link JacksonException}, for which {@code getOriginalMessage()} is
     * returned, and (b) {@link InvocationTargetException}, for which the cause's message
     * is returned, if available.
     * Method is used to avoid accidentally including trailing location information twice
     * in message when wrapping exceptions.
     */
    public static String exceptionMessage(Throwable t) {
        if (t instanceof JacksonException jacksonException) {
            return jacksonException.getOriginalMessage();
        }
        if (t instanceof InvocationTargetException && t.getCause() != null) {
            return t.getCause().getMessage();
        }
        return t.getMessage();
    }

    /*
    /**********************************************************************
    /* Primitive type support
    /**********************************************************************
     */

    /**
     * Helper method used to get default values for for primitive types
     * ({@code 0} for {@code int}, {@code false} for {@code boolean} etc);
     * or {@code null} for non-primitive types
     *
     * @param cls Raw type to check
     *
     * @return Default value, if {@code cls} Wrapper type; {@code null} otherwise
     */
    public static Object defaultValue(Class<?> cls)
    {
        if (cls == Integer.TYPE) {
            return Integer.valueOf(0);
        }
        if (cls == Long.TYPE) {
            return Long.valueOf(0L);
        }
        if (cls == Boolean.TYPE) {
            return Boolean.FALSE;
        }
        if (cls == Double.TYPE) {
            return Double.valueOf(0.0);
        }
        if (cls == Float.TYPE) {
            return Float.valueOf(0.0f);
        }
        if (cls == Byte.TYPE) {
            return Byte.valueOf((byte) 0);
        }
        if (cls == Short.TYPE) {
            return Short.valueOf((short) 0);
        }
        if (cls == Character.TYPE) {
            return '\0';
        }
        // NOTE: changed in 3.1 to return `null`, not throw exception
        return null;
    }

    /**
     * Helper method for finding wrapper type for given primitive type (why isn't
     * there one in JDK?).
     *<p>
     * NOTE: as of 3.1, no longer throws {@link IllegalArgumentException} if given type
     * is NOT primitive, but returns {@code null}.
     */
    public static Class<?> wrapperType(Class<?> primitiveType)
    {
        if (primitiveType == Integer.TYPE) {
            return Integer.class;
        }
        if (primitiveType == Long.TYPE) {
            return Long.class;
        }
        if (primitiveType == Boolean.TYPE) {
            return Boolean.class;
        }
        if (primitiveType == Double.TYPE) {
            return Double.class;
        }
        if (primitiveType == Float.TYPE) {
            return Float.class;
        }
        if (primitiveType == Byte.TYPE) {
            return Byte.class;
        }
        if (primitiveType == Short.TYPE) {
            return Short.class;
        }
        if (primitiveType == Character.TYPE) {
            return Character.class;
        }
        // NOTE: changed in 3.1 to return `null`, not throw exception
        return null;
    }

    /**
     * Method that can be used to find primitive type for given class if (but only if)
     * it is either wrapper type or primitive type; returns {@code null} if type is neither.
     *
     * @since 2.7
     */
    public static Class<?> primitiveType(Class<?> type)
    {
        if (type.isPrimitive()) {
            return type;
        }

        if (type == Integer.class) {
            return Integer.TYPE;
        }
        if (type == Long.class) {
            return Long.TYPE;
        }
        if (type == Boolean.class) {
            return Boolean.TYPE;
        }
        if (type == Double.class) {
            return Double.TYPE;
        }
        if (type == Float.class) {
            return Float.TYPE;
        }
        if (type == Byte.class) {
            return Byte.TYPE;
        }
        if (type == Short.class) {
            return Short.TYPE;
        }
        if (type == Character.class) {
            return Character.TYPE;
        }
        return null;
    }

    /*
    /**********************************************************************
    /* Access checking/handling methods
    /**********************************************************************
     */

    /**
     * Method that is called if a {@link Member} may need forced access,
     * to force a field, method or constructor to be accessible: this
     * is done by calling {@link AccessibleObject#setAccessible(boolean)}.
     *
     * @param member Accessor to call <code>setAccessible()</code> on.
     * @param evenIfAlreadyPublic Whether to always try to make accessor
     *   accessible, even if {@code public} (true),
     *   or only if needed to force by-pass of non-{@code public} access (false)
     */
    public static void checkAndFixAccess(Member member, boolean evenIfAlreadyPublic)
    {
        // We know all members are also accessible objects...
        AccessibleObject ao = (AccessibleObject) member;

        try {
            // 15-Apr-2021, tatu: With JDK 14+ we will be hitting access limitations
            //    esp. wrt JDK types so let's change a bit
            final Class<?> declaringClass = member.getDeclaringClass();
            boolean isPublic = Modifier.isPublic(member.getModifiers())
                    && Modifier.isPublic(declaringClass.getModifiers());
            if (!isJDKClass(declaringClass) && (!isPublic || evenIfAlreadyPublic)) {
                ao.setAccessible(true);
            }
        } catch (SecurityException ignore) {
        } catch (RuntimeException e) {
            // 2025-03-24, scs: Since Java module system, it is common to be unable to see
            // members of other modules. We can't assume we can crack open arbitrary types anymore.
            // We'd love to catch this more explicitly, but Android... >:(
            if ("InaccessibleObjectException".equals(e.getClass().getSimpleName())) {
                return;
            }
            throw new IllegalArgumentException("Failed to call `setAccess()` on %s '%s' (of class %s) due to `%s`, problem: %s".formatted(
                    member.getClass().getSimpleName(), member.getName(),
                    nameOf(member.getDeclaringClass()),
                    e.getClass().getName(), e.getMessage()), e);
        }
    }

    /*
    /**********************************************************************
    /* Enum type detection
    /**********************************************************************
     */

    /**
     * Helper method that encapsulates reliable check on whether
     * given raw type "is an Enum", that is, is or extends {@link java.lang.Enum}.
     */
    public static boolean isEnumType(Class<?> rawType) {
        return Enum.class.isAssignableFrom(rawType);
    }

    /**
     * Helper method that can be used to dynamically figure out
     * enumeration type of given {@link EnumSet}, without having
     * access to its declaration.
     * Code is needed to work around design flaw in JDK.
     */
    public static Class<? extends Enum<?>> findEnumType(EnumSet<?> s)
    {
        // First things first: if not empty, easy to determine
        if (!s.isEmpty()) {
            return findEnumType(s.iterator().next());
        }
        // Otherwise need to locate using an internal field
        return EnumTypeLocator.instance.enumTypeFor(s);
    }

    /**
     * Helper method that can be used to dynamically figure out
     * enumeration type of given {@link EnumSet}, without having
     * access to its declaration.
     * Code is needed to work around design flaw in JDK.
     */
    public static Class<? extends Enum<?>> findEnumType(EnumMap<?,?> m)
    {
        if (!m.isEmpty()) {
            return findEnumType(m.keySet().iterator().next());
        }
        // Otherwise need to locate using an internal field
        return EnumTypeLocator.instance.enumTypeFor(m);
    }

    /**
     * Helper method that can be used to dynamically figure out formal
     * enumeration type (class) for given enumeration. This is either
     * class of enum instance (for "simple" enumerations), or its
     * superclass (for enums with instance fields or methods)
     */
    public static Class<? extends Enum<?>> findEnumType(Enum<?> en)
    {
        // enums with "body" are sub-classes of the formal type
        return en.getDeclaringClass();
    }

    /**
     * Helper method that can be used to dynamically figure out formal
     * enumeration type (class) for given class of an enumeration value.
     * This is either class of enum instance (for "simple" enumerations),
     * or its superclass (for enums with instance fields or methods)
     */
    @SuppressWarnings("unchecked")
    public static Class<? extends Enum<?>> findEnumType(Class<?> cls)
    {
        // enums with "body" are sub-classes of the formal type
        if (cls.getSuperclass() != Enum.class) {
            cls = cls.getSuperclass();
        }
        return (Class<? extends Enum<?>>) cls;
    }

    /*
    /**********************************************************************
    /* Methods for detecting special class categories
    /**********************************************************************
     */

    /**
     * Method that can be called to determine if given Object is the default
     * implementation Jackson uses; as opposed to a custom serializer installed by
     * a module or calling application. Determination is done using
     * {@link JacksonStdImpl} annotation on handler (serializer, deserializer etc)
     * class.
     *<p>
     * NOTE: passing `null` is legal, and will result in <code>true</code>
     * being returned.
     */
    public static boolean isJacksonStdImpl(Object impl) {
        return (impl == null) || isJacksonStdImpl(impl.getClass());
    }

    public static boolean isJacksonStdImpl(Class<?> implClass) {
        return (implClass.getAnnotation(JacksonStdImpl.class) != null);
    }

    /**
     * Accessor for checking whether given {@code Class} is under Java package
     * of {@code java.*}, {@code javax.*} or {@code sun.*} (including all sub-packages),
     * excluding JDK proxy classes (usually the package name starts with jdk.proxy)
     *<p>
     * Added since some aspects of handling need to be changed for JDK types (and
     * possibly some extensions under {@code javax. and sun.}: for example, forcing of access
     * will not work well for future JDKs.
     */
    public static boolean isJDKClass(Class<?> rawType) {
        final String clsName = rawType.getName();
        for (String prefix : JDK_PREFIXES) {
            if (clsName.startsWith(prefix) &&
                    // As per [databind#5416], should NOT consider JDK proxy class as a JDK class:
                    !Proxy.isProxyClass(rawType)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Similar to {@link #isJDKClass(Class)}, but for JDK core classes: those in
     * packages under {@code java.*} but NOT under {@code javax.*} (or {@code sun.*}).
     *
     * @since 2.20
     */
    public static boolean isJDKCoreClass(Class<?> rawType) {
        final String clsName = rawType.getName();
        return clsName.startsWith("java.");
    }

    /**
     * Convenience method for:
     *<pre>
     *   return getJDKMajorVersion() &gt;= 17
     *</pre>
     * that also catches any possible exceptions so it is safe to call
     * from static contexts.
     *
     * @return {@code True} if we can determine that the code is running on
     *    JDK 17 or above; {@code false} otherwise.
     *
     * @since 2.15
     */
    public static boolean isJDK17OrAbove() {
        try {
            return getJDKMajorVersion() >= 17;
        } catch (Throwable t) {
            ExceptionUtil.rethrowIfFatal(t);
            System.err.println("Failed to determine JDK major version, assuming pre-JDK-17; problem: "+t);
            return false;
        }
    }

    /**
     * @return Major version of JDK we are running on
     *
     * @throws IllegalStateException If JDK version information cannot be determined
     *
     * @since 2.15
     */
    public static int getJDKMajorVersion() {
        String version;

        try {
            version = System.getProperty("java.version");
        } catch (SecurityException e) {
            throw new IllegalStateException("Could not access 'java.version': cannot determine JDK major version");
        }
        if (version.startsWith("1.")) {
            // 25-Nov-2022, tatu: We'll consider JDK 8 to be the baseline since
            //    Jackson 2.15+ only runs on 8 and above
            return 8;
        }
        int dotIndex = version.indexOf(".");
        String cleaned = (dotIndex < 0) ? version : version.substring(0, dotIndex);
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Invalid JDK version String '"+version+"' cannot determine JDK major version");
        }
    }

    /*
    /**********************************************************************
    /* Access to various Class definition aspects; leftover
    /* from some (failed) caching attempts
    /**********************************************************************
     */

    public static boolean isNonStaticInnerClass(Class<?> cls) {
        return !Modifier.isStatic(cls.getModifiers())
                && (getEnclosingClass(cls) != null);
    }

    public static boolean hasEnclosingMethod(Class<?> cls) {
        return !isObjectOrPrimitive(cls) && (cls.getEnclosingMethod() != null);
    }

    /**
     * Helper method that gets methods declared in given class; usually a simple thing,
     * but sometimes (as per [databind#785]) more complicated, depending on classloader
     * setup.
     *
     * @since 2.9
     */
    public static Method[] getClassMethods(Class<?> cls)
    {
        try {
            return cls.getDeclaredMethods();
        } catch (final NoClassDefFoundError ex) {
            // One of the methods had a class that was not found in the cls.getClassLoader.
            // Maybe the developer was nice and has a different class loader for this context.
            final ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null){
                // Nope... this is going to end poorly
                return _failGetClassMethods(cls, ex);
            }
            final Class<?> contextClass;
            try {
                contextClass = loader.loadClass(cls.getName());
            } catch (ClassNotFoundException e) {
                ex.addSuppressed(e);
                return _failGetClassMethods(cls, ex);
            }
            try {
                return contextClass.getDeclaredMethods(); // Cross fingers
            } catch (Exception t) {
                return _failGetClassMethods(cls, t);
            }
        } catch (Exception t) {
            return _failGetClassMethods(cls, t);
        }
    }

    // @since 2.11.4 (see [databind#2807])
    private static Method[] _failGetClassMethods(Class<?> cls, Throwable rootCause)
            throws IllegalArgumentException
    {
        throw new IllegalArgumentException("Failed on call to `getDeclaredMethods()` on class `%s`, problem: (%s) %s".formatted(
                cls.getName(), rootCause.getClass().getName(), rootCause.getMessage()),
                rootCause);
    }

    /**
     * @since 2.7
     */
    public static Ctor[] getConstructors(Class<?> cls) {
        // Note: CANNOT skip abstract classes as they may be used with mix-ins
        // and for regular use shouldn't really matter.
        if (cls.isInterface() || isObjectOrPrimitive(cls)) {
            return NO_CTORS;
        }
        Constructor<?>[] rawCtors = cls.getDeclaredConstructors();
        final int len = rawCtors.length;
        Ctor[] result = new Ctor[len];
        for (int i = 0; i < len; ++i) {
            result[i] = new Ctor(rawCtors[i]);
        }
        return result;
    }

    // // // Then methods that do NOT cache access but were considered
    // // // (and could be added to do caching if it was proven effective)

    public static Class<?> getDeclaringClass(Class<?> cls) {
        return isObjectOrPrimitive(cls) ? null : cls.getDeclaringClass();
    }

    public static Class<?> getEnclosingClass(Class<?> cls) {
        // Caching does not seem worthwhile, as per profiling
        return isObjectOrPrimitive(cls) ? null : cls.getEnclosingClass();
    }

    /*
    /**********************************************************************
    /* Helper classes
    /**********************************************************************
     */

    /**
     * Inner class used to contain gory details of how we can determine
     * details of instances of common JDK types like {@link EnumMap}s.
     */
    private static class EnumTypeLocator
    {
        final static EnumTypeLocator instance = new EnumTypeLocator();

        private final Field enumSetTypeField;
        private final Field enumMapTypeField;

        private final String failForEnumSet;
        private final String failForEnumMap;

        private EnumTypeLocator() {
            //JDK uses following fields to store information about actual Enumeration
            // type for EnumSets, EnumMaps...

            Field f = null;
            String msg = null;

            try {
                f = locateField(EnumSet.class, "elementType", Class.class);
            } catch (Exception e) {
                msg = e.toString();
            }
            enumSetTypeField = f;
            failForEnumSet = msg;

            f = null;
            msg = null;
            try {
                f = locateField(EnumMap.class, "keyType", Class.class);
            } catch (Exception e) {
                msg  = e.toString();
            }
            enumMapTypeField = f;
            failForEnumMap = msg;
        }

        @SuppressWarnings("unchecked")
        public Class<? extends Enum<?>> enumTypeFor(EnumSet<?> set)
        {
            if (enumSetTypeField != null) {
                return (Class<? extends Enum<?>>) get(set, enumSetTypeField);
            }
            throw new IllegalStateException(
"Cannot figure out type parameter for `EnumSet` (odd JDK platform?), problem: "+failForEnumSet);
        }

        @SuppressWarnings("unchecked")
        public Class<? extends Enum<?>> enumTypeFor(EnumMap<?,?> set)
        {
            if (enumMapTypeField != null) {
                return (Class<? extends Enum<?>>) get(set, enumMapTypeField);
            }
            throw new IllegalStateException(
"Cannot figure out type parameter for `EnumMap` (odd JDK platform?), problem: "+failForEnumMap);
        }

        private Object get(Object bean, Field field)
        {
            try {
                return field.get(bean);
            } catch (Exception e) {
                throw new IllegalArgumentException(e);
            }
        }

        private static Field locateField(Class<?> fromClass, String expectedName, Class<?> type)
            throws Exception
        {
    	        // First: let's see if we can find exact match:
            Field[] fields = fromClass.getDeclaredFields();
            for (Field f : fields) {
                if (!expectedName.equals(f.getName()) || f.getType() != type) {
                    continue;
                }
                f.setAccessible(true);
                return f;
            }
            // If not found, indicate with exception
            throw new IllegalStateException("No field named '%s' in class '%s'".formatted(expectedName, fromClass.getName()));
        }
    }

    /**
     * Value class used for containing information about discovered Constructors
     */
    public final static class Ctor
    {
        public final Constructor<?> _ctor;

        private transient Annotation[] _annotations;

        private transient Annotation[][] _paramAnnotations;

        private int _paramCount = -1;

        public Ctor(Constructor<?> ctor) {
            _ctor = ctor;
        }

        public Constructor<?> getConstructor() {
            return _ctor;
        }

        public int getParamCount() {
            int c = _paramCount;
            if (c < 0) {
                c = _ctor.getParameterCount();
                _paramCount = c;
            }
            return c;
        }

        public Class<?> getDeclaringClass() {
            return _ctor.getDeclaringClass();
        }

        public Annotation[] getDeclaredAnnotations() {
            Annotation[] result = _annotations;
            if (result == null) {
                result = _ctor.getDeclaredAnnotations();
                _annotations = result;
            }
            return result;
        }

        public  Annotation[][] getParameterAnnotations() {
            Annotation[][] result = _paramAnnotations;
            if (result == null) {
                result = _ctor.getParameterAnnotations();
                _paramAnnotations = result;
            }
            return result;
        }
    }
}
