package tools.jackson.databind.introspect;

import java.lang.annotation.Annotation;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.*;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.util.ClassUtil;

public class AnnotatedMethodCollector
    extends CollectorBase
{
    private final MixInResolver _mixInResolver;

    private final boolean _collectAnnotations;

    AnnotatedMethodCollector(MapperConfig<?> config,
            MixInResolver mixins, boolean collectAnnotations)
    {
        super(config);
        _mixInResolver = (_intr == null) ? null : mixins;
        _collectAnnotations = collectAnnotations;
    }

    public static AnnotatedMethodMap collectMethods(MapperConfig<?> config,
            TypeResolutionContext tc, MixInResolver mixins,
            JavaType type, List<JavaType> superTypes, Class<?> primaryMixIn,
            boolean collectAnnotations)
    {
        // Constructor also always members of resolved class, parent == resolution context
        return new AnnotatedMethodCollector(config, mixins, collectAnnotations)
                .collect(tc, type, superTypes, primaryMixIn);
    }

    AnnotatedMethodMap collect(TypeResolutionContext tc,
            JavaType mainType, List<JavaType> superTypes, Class<?> primaryMixIn)
    {
        Map<MemberKey,MethodBuilder> methods = new LinkedHashMap<>();

        // first: methods from the class itself
        _addMemberMethods(tc, mainType.getRawClass(), methods, primaryMixIn);

        // and then augment these with annotations from super-types:
        for (JavaType type : superTypes) {
            Class<?> mixin = (_mixInResolver == null) ? null : _mixInResolver.findMixInClassFor(type.getRawClass());
            _addMemberMethods(
                    new TypeResolutionContext.Basic(_config.getTypeFactory(), type.getBindings()),
                    type.getRawClass(), methods, mixin);
        }
        // Special case: mix-ins for Object.class? (to apply to ALL classes)
        boolean checkJavaLangObject = false;
        if (_mixInResolver != null) {
            Class<?> mixin = _mixInResolver.findMixInClassFor(Object.class);
            if (mixin != null) {
                _addMethodMixIns(tc, mainType.getRawClass(), methods, mixin); //, mixins);
                checkJavaLangObject = true;
            }
        }

        // Any unmatched mix-ins? Most likely error cases (not matching any method);
        // but there is one possible real use case: exposing Object#hashCode
        // (alas, Object#getClass CANNOT be exposed)
        // Since we only know of that ONE case, optimize for it
        if (checkJavaLangObject && (_intr != null) && !methods.isEmpty()) {
            // Could use lookup but probably as fast or faster to traverse
            for (Map.Entry<MemberKey,MethodBuilder> entry : methods.entrySet()) {
                MemberKey k = entry.getKey();
                if (!"hashCode".equals(k.getName()) || (0 != k.argCount())) {
                    continue;
                }
                try {
                    // And with that, we can generate it appropriately
                    Method m = Object.class.getDeclaredMethod(k.getName());
                    MethodBuilder b = entry.getValue();
                    b.annotations = collectDefaultAnnotations(b.annotations,
                            m.getDeclaredAnnotations());
                    b.method = m;
                } catch (Exception e) { }
            }
        }

        // And then let's create the lookup map
        if (methods.isEmpty()) {
            return new AnnotatedMethodMap();
        }
        Map<MemberKey,AnnotatedMethod> actual = new LinkedHashMap<>(methods.size());
        for (Map.Entry<MemberKey,MethodBuilder> entry : methods.entrySet()) {
            AnnotatedMethod am = entry.getValue().build();
            if (am != null) {
                actual.put(entry.getKey(), am);
            }
        }
        return new AnnotatedMethodMap(actual);
    }

    private void _addMemberMethods(TypeResolutionContext tc,
            Class<?> cls, Map<MemberKey,MethodBuilder> methods, Class<?> mixInCls)
    {
        // first, mixIns, since they have higher priority then class methods
        if (mixInCls != null) {
            _addMethodMixIns(tc, cls, methods, mixInCls);
        }
        if (cls == null) { // just so caller need not check when passing super-class
            return;
        }
        // then methods from the class itself
        for (Method m : ClassUtil.getClassMethods(cls)) {
            if (!_isIncludableMemberMethod(m)) {
                continue;
            }
            final MemberKey key = new MemberKey(m);
            MethodBuilder b = methods.get(key);
            if (b == null) {
                AnnotationCollector c = (_intr == null) ? AnnotationCollector.emptyCollector()
                        : collectAnnotations(m.getDeclaredAnnotations());
                methods.put(key, new MethodBuilder(tc, m, c));
            } else {
                if (_collectAnnotations) {
                    b.annotations = collectDefaultAnnotations(b.annotations, m.getDeclaredAnnotations());
                }
                Method old = b.method;
                if (old == null) { // had "mix-over", replace
                    b.method = m;
                    // 08-Dec-2026, tatu: [databind#6555] Need to change the type resolution
                    //    context here too: mix-in placeholder has context of the mixed-in
                    //    class, not of the class declaring the method
                    b.typeContext = tc;
                } else if (shouldReplace(old, b.typeContext, m, tc)) {
                    b.method = m;
                    // 23-Aug-2017, tatu: [databind#1705] Also need to change the type resolution context if so
                    b.typeContext = tc;
                }
            }
        }
    }

    // 06-Jan-2010, tatu: Except that if method we saw first is
    // from an interface, and we now find a non-interface definition, we should
    //   use this method, but with combination of annotations.
    //   This helps (or rather, is essential) with JAXB annotations and
    //   may also result in faster method calls (interface calls are slightly
    //   costlier than regular method calls)
    // 03-Jan-2021, scs: But we should probably prefer more public interface methods
    //   (and respect class visibility too!) rather than relying on setAccessible
    // 08-Dec-2026, tatu: [databind#6555] And if otherwise equal (same access level
    //   and abstractness), prefer method with more specific (resolved) return type,
    //   instead of relying on declaration order. Note: type resolution context is then
    //   also switched to that of the replacing method.
    private boolean shouldReplace(Method current, TypeResolutionContext currentTypeCtxt,
            Method replace, TypeResolutionContext replaceTypeCtxt) {
        int currentAccess = accessLevel(current);
        int replaceAccess = accessLevel(replace);
        if (replaceAccess > currentAccess) {
            return true;
        }
        if (Proxy.isProxyClass(current.getDeclaringClass())
                && !Proxy.isProxyClass(replace.getDeclaringClass())) {
            return true;
        }
        boolean currentAbstract = Modifier.isAbstract(current.getModifiers());
        boolean replaceAbstract = Modifier.isAbstract(replace.getModifiers());
        if (currentAbstract && !replaceAbstract) {
            return true;
        }
        if (replaceAccess == currentAccess && currentAbstract == replaceAbstract
                // But not if `replace` is declared in a supertype of `current`'s class:
                // such a method either is overridden (and cannot have a more specific
                // return type), or is not overridden (private, package-private) and
                // must not replace. Same-class methods (possible in bytecode, as with
                // Kotlin), unrelated types (sibling interfaces) and `replace` from
                // a subtype (if visited after its supertype) are all compared
                && !_isStrictSuperType(replace.getDeclaringClass(), current.getDeclaringClass())) {
            // [databind#6555]: prefer more specific return type
            Class<?> currRet = _rawReturnType(current, currentTypeCtxt);
            Class<?> replRet = _rawReturnType(replace, replaceTypeCtxt);
            return currRet != replRet && currRet.isAssignableFrom(replRet);
        }
        return false;
    }

    /**
     * @since 3.4
     */
    private static boolean _isStrictSuperType(Class<?> superType, Class<?> subType) {
        return (superType != subType) && superType.isAssignableFrom(subType);
    }

    /**
     * Helper method for finding raw class of resolved return type of given method:
     * must resolve type variables (and arrays thereof) since erased type may be less
     * specific ({@code T} erases to {@code Object} or its bound); for other types erased type
     * is same as resolved raw class, so we can avoid (more costly) resolution.
     *
     * @since 3.4
     */
    private static Class<?> _rawReturnType(Method m, TypeResolutionContext typeCtxt) {
        final Type genType = m.getGenericReturnType();
        if ((genType instanceof TypeVariable<?>) || (genType instanceof GenericArrayType)) {
            return typeCtxt.resolveType(genType).getRawClass();
        }
        return m.getReturnType();
    }

    private static int accessLevel(Method m) {
        return Math.min(
                accessLevel(m.getModifiers()),
                accessLevel(m.getDeclaringClass().getModifiers()));
    }

    private static int accessLevel(int modifiers) {
        if (Modifier.isPublic(modifiers)) {
            return 3;
        }
        if (Modifier.isProtected(modifiers)) {
            return 2;
        }
        if (Modifier.isPrivate(modifiers)) {
            return 0;
        }
        return 1;
    }

    protected void _addMethodMixIns(TypeResolutionContext tc, Class<?> targetClass,
            Map<MemberKey,MethodBuilder> methods, Class<?> mixInCls)
    {
        if (_intr == null) {
            return;
        }
        for (Class<?> mixin : ClassUtil.findRawSuperTypes(mixInCls, targetClass, true)) {
            for (Method m : mixin.getDeclaredMethods()) {
                if (!_isIncludableMemberMethod(m)) {
                    continue;
                }
                final MemberKey key = new MemberKey(m);
                MethodBuilder b = methods.get(key);
                Annotation[] anns = m.getDeclaredAnnotations();
                if (b == null) {
                    // nothing yet; add but do NOT specify method -- this marks it
                    // as "mix-over", floating mix-in
                    methods.put(key, new MethodBuilder(tc, null, collectAnnotations(anns)));
                } else {
                    b.annotations = collectDefaultAnnotations(b.annotations, anns);
                }
            }
        }
    }

    private static boolean _isIncludableMemberMethod(Method m)
    {
        if (Modifier.isStatic(m.getModifiers())
                // Looks like generics can introduce hidden bridge and/or synthetic methods.
                // I don't think we want to consider those...
                || m.isSynthetic() || m.isBridge()) {
            return false;
        }
        // also, for now we have no use for methods with more than 2 arguments:
        // (2 argument methods for "any setter", fwtw)
        return (m.getParameterCount() <= 2);
    }

    private final static class MethodBuilder {
        public TypeResolutionContext typeContext;

        // Method left empty for "floating" mix-in, filled in as need be
        public Method method;
        public AnnotationCollector annotations;

        public MethodBuilder(TypeResolutionContext tc, Method m,
                AnnotationCollector ann) {
            typeContext = tc;
            method = m;
            annotations = ann;
        }

        public AnnotatedMethod build() {
            if (method == null) {
                return null;
            }
            // 12-Apr-2017, tatu: Note that parameter annotations are NOT collected -- we could
            //   collect them if that'd make sense but...
            return new AnnotatedMethod(typeContext, method, annotations.asAnnotationMap(), null);
        }
    }
}
