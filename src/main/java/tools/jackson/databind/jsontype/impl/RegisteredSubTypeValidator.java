package tools.jackson.databind.jsontype.impl;

import java.io.Serial;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import tools.jackson.databind.DatabindContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.jsontype.DefaultBaseTypeLimitingValidator;
import tools.jackson.databind.jsontype.NamedType;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;

/**
 * {@link PolymorphicTypeValidator} used for polymorphic values with an unsafe base type
 * (like {@code java.lang.Object}) when
 * {@link MapperFeature#REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES} is enabled:
 * adds to the checks of the configured validator the requirement that a class named
 * by a type id is either
 *<ul>
 * <li>explicitly registered as a subtype, or</li>
 * <li>one of "safe" types (see {@link DatabindContext#isSafePolymorphicSubType})</li>
 *</ul>
 * Requirement applies to all classes type id names: also to type parameters of a
 * generic type id, and to element type of an array type id.
 *<p>
 * Use {@link #wrapIfEnabled} to construct: it is public so that format modules that
 * construct their own {@link tools.jackson.databind.jsontype.TypeIdResolver}s
 * can apply the same limits.
 *
 * @since 3.4
 */
public final class RegisteredSubTypeValidator
    extends PolymorphicTypeValidator.Base
{
    @Serial
    private static final long serialVersionUID = 1L;

    private final PolymorphicTypeValidator _delegate;

    private final Set<String> _registeredClassNames;

    private RegisteredSubTypeValidator(PolymorphicTypeValidator delegate,
            Set<String> registeredClassNames) {
        _delegate = Objects.requireNonNull(delegate);
        _registeredClassNames = registeredClassNames;
    }

    /**
     * Factory method that wraps given validator if (and only if)
     * {@link MapperFeature#REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES} is enabled
     * and given base type is an unsafe one (see
     * {@link DefaultBaseTypeLimitingValidator#isUnsafeBaseType(Class)}): otherwise
     * returns the validator as is.
     *
     * @param ctxt Context for resolution
     * @param baseType Polymorphic base type
     * @param ptv Validator to use for the base type (already verified to not deny
     *    the base type)
     * @param subtypes Registered subtypes of the base type, if any
     */
    public static PolymorphicTypeValidator wrapIfEnabled(DatabindContext ctxt,
            JavaType baseType, PolymorphicTypeValidator ptv,
            Collection<NamedType> subtypes)
    {
        if (!ctxt.isEnabled(MapperFeature.REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES)
                || !DefaultBaseTypeLimitingValidator.isUnsafeBaseType(baseType.getRawClass())) {
            return ptv;
        }
        // Approval of base type is (re)checked here, need the configured validator
        if (ptv instanceof ApprovedBaseTypeValidator approved) {
            ptv = approved.getTypeParameterValidator();
        }
        final Set<String> names = new HashSet<>();
        if (subtypes != null) {
            for (NamedType t : subtypes) {
                names.add(t.getType().getName());
            }
        }
        return new RegisteredSubTypeValidator(ptv, names);
    }

    /**
     * @return {@code true} if class with given name has been registered as a subtype
     */
    public boolean isRegisteredSubType(String className) {
        return _registeredClassNames.contains(className);
    }

    @Override
    public Validity validateBaseType(DatabindContext ctxt, JavaType baseType) {
        // Approval of all subtypes is what we are here to prevent
        final Validity vld = _delegate.validateBaseType(ctxt, baseType);
        return (vld == Validity.ALLOWED) ? Validity.INDETERMINATE : vld;
    }

    @Override
    public Validity validateSubClassName(DatabindContext ctxt, JavaType baseType,
            String subClassName)
    {
        final Validity vld = _isBaseTypeApproved(ctxt, baseType) ? Validity.ALLOWED
                : _delegate.validateSubClassName(ctxt, baseType, subClassName);
        // Not registered: need the actual type to see if it is a safe one
        if ((vld == Validity.ALLOWED) && !isRegisteredSubType(subClassName)) {
            return Validity.INDETERMINATE;
        }
        return vld;
    }

    @Override
    public Validity validateSubType(DatabindContext ctxt, JavaType baseType,
            JavaType subType)
    {
        final String subClassName = subType.getRawClass().getName();
        if (!isRegisteredSubType(subClassName) && !ctxt.isSafePolymorphicSubType(subType)) {
            return Validity.DENIED;
        }
        // Registered or safe: but also needs to be acceptable for configured validator
        if (_isBaseTypeApproved(ctxt, baseType)) {
            return Validity.ALLOWED;
        }
        final Validity vld = _delegate.validateSubClassName(ctxt, baseType, subClassName);
        return (vld == Validity.INDETERMINATE)
                ? _delegate.validateSubType(ctxt, baseType, subType) : vld;
    }

    // Explicit approval by configured validator only covers element type of an array
    // type if array type itself is registered (otherwise element type is validated,
    // and needs to be registered or safe)...
    @Override
    public boolean isArrayTypeAllowedExplicitly(DatabindContext ctxt, JavaType baseType,
            JavaType arrayType) {
        return isRegisteredSubType(arrayType.getRawClass().getName())
                && _delegate.isArrayTypeAllowedExplicitly(ctxt, baseType, arrayType);
    }

    // ... and same for key/content types that container type declares
    @Override
    public boolean isContainerTypeAllowedExplicitly(DatabindContext ctxt, JavaType baseType,
            JavaType containerType) {
        return isRegisteredSubType(containerType.getRawClass().getName())
                && _delegate.isContainerTypeAllowedExplicitly(ctxt, baseType, containerType);
    }

    private boolean _isBaseTypeApproved(DatabindContext ctxt, JavaType baseType) {
        try {
            return _delegate.validateBaseType(ctxt, baseType) == Validity.ALLOWED;
        } catch (InvalidDefinitionException e) {
            // `DefaultBaseTypeLimitingValidator` reports unsafe base types this way
            return false;
        }
    }
}
