package tools.jackson.databind.jsontype;

import java.io.File;
import java.io.Serial;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.nio.file.Path;
import java.time.*;
import java.util.Calendar;
import java.util.Currency;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import tools.jackson.databind.*;
import tools.jackson.databind.util.ClassUtil;

/**
 * Interface for classes that handle validation of class-name - based subtypes used
 * with Polymorphic Deserialization: both via "default typing" and explicit
 * {@code @JsonTypeInfo} when using Java Class name as Type Identifier.
 * The main purpose, initially, is to allow pluggable allow lists to avoid
 * security problems that occur with unlimited class names
 * (See <a href="https://medium.com/@cowtowncoder/on-jackson-cves-dont-panic-here-is-what-you-need-to-know-54cd0d6e8062">
 * this article</a> for full explanation).
 *<p>
 * Calls to methods are done as follows:
 * <ol>
 *  <li>When a deserializer is needed for a polymorphic property (including root values) -- either
 *     for explicitly annotated polymorphic type, or "default typing" -- {@link #validateBaseType}
 *     is called to see if validity can be determined for all possible types: if
 *     {@link Validity#ALLOWED} is returned no futher checks are made for any subtypes; of
 *     {@link Validity#DENIED} is returned, an exception will be thrown to indicate invalid polymorphic
 *     property
 *   </li>
 *  <li>If neither deny nor allowed was returned for property with specific base type, first time
 *     specific Type Id (Class Name) is encountered, method {@link #validateSubClassName} is called
 *     with resolved class name: it may indicate allowed/denied, resulting in either allowed use or
 *     denial with exception
 *   </li>
 *  <li>If no denial/allowance indicated, class name is resolved to actual {@link Class}, and
 *  {@link #validateSubType} is called: if
 *  {@link Validity#ALLOWED} is returned, usage is accepted; otherwise (denied or indeterminate)
 *  usage is not allowed and exception is thrown
 *   </li>
 * </ol>
 *<p>
 * Notes on implementations: implementations must be thread-safe and shareable (usually meaning they
 * are stateless). Determinations for validity are usually effectively cached on per-property
 * basis (by virtue of subtype deserializers being cached by polymorphic deserializers) so
 * caching at validator level is usually not needed. If caching is used, however, it must be done
 * in thread-safe manner as validators are shared within {@link ObjectMapper} as well as possible
 * across mappers (in case of default/standard validator).
 *<p>
 * Also note that it is strongly recommended that all implementations are based on provided
 * abstract base class, {@link PolymorphicTypeValidator.Base} which contains helper methods
 * and default implementations for returning {@link Validity#INDETERMINATE} for validation
 * methods (to allow only overriding relevant methods implementation cares about).
 *<p>
 * NOTE: Most users should use {@link BasicPolymorphicTypeValidator} as the implementation,
 * rather than implementing a custom validator (by extending this class or
 * {@link PolymorphicTypeValidator.Base}).
 *
 * @see BasicPolymorphicTypeValidator
 *
 * @since 2.10
 */
public abstract class PolymorphicTypeValidator
    implements java.io.Serializable
{
    @Serial
    private static final long serialVersionUID = 3L;

    /**
     * Definition of return values to indicate determination regarding validity.
     */
    public enum Validity {
        /**
         * Value that indicates that Class name or Class is allowed for use without further checks.
         */
        ALLOWED,

        /**
         * Value that indicates that Class name or Class is NOT allowed and no further checks
         * are needed or allowed.
         */
        DENIED,

        /**
         * Value that indicates that Class name or Class validity cannot be confirmed
         * by the validator and further checks are needed.
         *<p>
         * Typically if the validator cannot establish validity from Type Id or Class (name),
         * eventual determination will be {@code DENIED} for safety reasons.
         */
        INDETERMINATE
    }

    /**
     * Method called when a property with polymorphic value is encountered, and a
     * {@code TypeResolverBuilder} is needed. Intent is to allow early determination
     * of cases where subtyping is completely denied (for example for security reasons),
     * or, conversely, allowed for all subtypes (when base type guarantees that all subtypes
     * are known to be safe). Check can be thought of as both optimization (for latter case)
     * and eager-fail (for former case) to give better feedback.
     *
     * @param ctxt Context for resolution: typically will be {@code DeserializationContext}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be
     *   instances of this type and assignment compatibility is verified by Jackson core
     *
     * @return Determination of general validity of all subtypes of given base type; if
     *    {@link Validity#ALLOWED} returned, all subtypes will automatically be accepted without
     *    further checks; is {@link Validity#DENIED} returned no subtyping allowed at all
     *    (caller will usually throw an exception); otherwise (return {@link Validity#INDETERMINATE})
     *    per sub-type validation calls are made for each new subclass encountered.
     */
    public abstract Validity validateBaseType(DatabindContext ctxt, JavaType baseType);

    /**
     * Method called after intended class name for subtype has been read (and in case of minimal
     * class name, expanded to fully-qualified class name) but before attempt is made to
     * look up actual {@link java.lang.Class} or {@link JavaType}.
     * Validator may be able to
     * determine validity of eventual type (and return {@link Validity#ALLOWED} or
     * {@link Validity#DENIED}) or, if not able to, can defer validation to actual
     * resolved type by returning {@link Validity#INDETERMINATE}.
     *<p>
     * Validator may also choose to indicate denial by throwing a {@link DatabindException}
     * (such as {@link tools.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param ctxt Context for resolution: typically will be {@code DeserializationContext}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be instances
     *   of this type and assignment compatibility is verified by Jackson core
     * @param subClassName Name of class that will be resolved to {@link java.lang.Class} if
     *   (and only if) validity check is not denied.
     *
     * @return Determination of validity of given class name, as a subtype of given base type:
     *   should NOT return {@code null}
     */
    public abstract Validity validateSubClassName(DatabindContext ctxt, JavaType baseType,
            String subClassName);

    /**
     * Method called after class name has been resolved to actual type, in cases where previous
     * call to {@link #validateSubClassName} returned {@link Validity#INDETERMINATE}.
     * Validator should be able to determine validity and return appropriate {@link Validity}
     * value, although it may also
     *<p>
     * Validator may also choose to indicate denial by throwing a {@link DatabindException}
     * (such as {@link tools.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param ctxt Context for resolution: typically will be {@code DeserializationContext}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be instances
     *   of this type and assignment compatibility has been verified by Jackson core
     * @param subType Resolved subtype to validate
     *
     * @return Determination of validity of given class name, as a subtype of given base type:
     *   should NOT return {@code null}
     */
    public abstract Validity validateSubType(DatabindContext ctxt, JavaType baseType,
            JavaType subType);

    /**
     * Method called for an array type named directly by a type id (like
     * {@code [Lcom.foo.Bar;}), once approved as a subtype of the base type, to
     * check whether this validator allows that array type explicitly, so that the
     * approval covers its element type ({@code Bar}) as well. If not, the element
     * type is validated on its own: approval by a rule that matches other arrays
     * too (every {@code Serializable}, every array of some depth or package) says
     * nothing about the element type. Not called for inner dimensions of arrays
     * nor for array type parameters: their element types are always validated.
     *<p>
     * Default implementation returns {@code false}. {@link BasicPolymorphicTypeValidator}
     * returns {@code true} for array types passed to
     * {@link BasicPolymorphicTypeValidator.Builder#allowIfSubType(Class)}, and for arrays
     * of the same depth with subtypes of their element type (unless that is
     * {@code Object}, {@code Serializable} or {@code Cloneable}).
     *<p>
     * Validator may also choose to indicate denial by throwing a {@link DatabindException}
     * (such as {@link tools.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param ctxt Context for resolution: typically will be {@code DeserializationContext}
     * @param baseType Nominal base type the array type was resolved for
     * @param arrayType Array type named by the type id, already approved as subtype
     *
     * @return {@code true} if the approval of the array type covers its element type
     *
     * @since 3.1.8
     */
    public boolean isArrayTypeAllowedExplicitly(DatabindContext ctxt, JavaType baseType,
            JavaType arrayType) {
        return false;
    }

    /**
     * Method called for a Collection, Map or reference type named by a type id
     * (directly or as type parameter), once approved, to check whether this validator
     * allows that type explicitly, so that the approval covers key and content types
     * its class declares (like {@code Bar} for {@code class BarList extends ArrayList<Bar>}).
     * If not, those are validated on their own: approval by a rule that matches other
     * types too (every {@code Collection}, every class in some package) says nothing
     * about them. Type parameters named in the type id are validated regardless.
     *<p>
     * Default implementation returns {@code false}. {@link BasicPolymorphicTypeValidator}
     * returns {@code true} for (non-array) types passed to
     * {@link BasicPolymorphicTypeValidator.Builder#allowIfSubType(Class)}: exactly those
     * classes, not their subclasses.
     *
     * @param ctxt Context for resolution: typically will be {@code DeserializationContext}
     * @param baseType Nominal base type the container type was resolved for
     * @param containerType Container type named by the type id, already approved
     *
     * @return {@code true} if the approval of the container type covers key and
     *   content types its class declares
     *
     * @since 3.1.10
     */
    public boolean isContainerTypeAllowedExplicitly(DatabindContext ctxt, JavaType baseType,
            JavaType containerType) {
        return false;
    }

    /**
     * Helper method for checking whether given type is known to be safe to resolve
     * from a type id without further validation: one that cannot be used as a
     * "gadget" type, since no attacker-controlled constructor or setter can be invoked.
     * Used by {@link DatabindContext#resolveAndValidateSubType} for classes named
     * as type parameters (and array element types) of type ids, other than array
     * and {@code java.util} container types (which it accepts as such, validating
     * their contained types separately); may also be used by validators, see
     * {@link BasicPolymorphicTypeValidator.Builder#allowIfSubTypeIsKnownSafe()}.
     *<p>
     * Array types are known safe if their element type is; and {@code java.util}
     * container (Collection, Map, reference) types -- including ones in sub-packages
     * (like {@code java.util.concurrent}) and JDK-internal implementation types
     * (like ones {@code List.of()} and {@code Collections.unmodifiableList()} return)
     * -- if their key and content types are. Type parameters of "raw" types resolve
     * to their bounds (usually {@code Object}), so for example {@code ArrayList} and
     * {@code ArrayList<String>} are known safe, but {@code ArrayList<Gadget>} is not.
     *<p>
     * NOTE: subtype passed to {@link #validateSubType} has type parameters from
     * polymorphic base type as well ({@code ArrayList<Foo>} for type id
     * {@code java.util.ArrayList} of property declared as {@code Collection<Foo>}),
     * not just ones from type id: validators that only want to check the class named
     * by type id (leaving contained types for caller to validate) should pass
     * type-erased type ({@code ctxt.constructType(subType.getRawClass())}) instead.
     *<p>
     * NOTE: being known safe does not mean type can be deserialized: for example
     * "raw" {@code EnumSet} and {@code EnumMap} are known safe (as {@code Enum} is
     * as their content, key type) but fail on deserialization as they do not
     * specify actual enum type.
     *<p>
     * {@code Object} is the canonical resolution of wildcards and unbound parameters
     * (values are read as "untyped" ones, or have type ids of their own);
     * enum types (all of them, not just JDK ones) are JVM-managed singletons resolved
     * by name lookup (or by {@code @JsonCreator} factory method the enum declares:
     * {@code java.lang.Enum} itself is included as bound of type parameters of
     * {@code EnumSet} and {@code EnumMap}, although it cannot be deserialized;
     * classes of enum constants with body are not);
     * {@code String}, primitive types (including wrappers), {@code Number},
     * {@code BigDecimal}, {@code BigInteger} and {@code UUID} are handled by Jackson
     * as scalars (subtypes of {@code Number} other than these need type ids), as are
     * {@code AtomicBoolean}, {@code AtomicInteger}, {@code AtomicLong},
     * {@code StringBuilder} and {@code StringBuffer}.
     *<p>
     * [databind#6496]: also value types read from scalars by standard deserializers:
     * {@code java.time} date/time value types ({@code Duration}, {@code Instant},
     * {@code LocalDate}, {@code LocalDateTime}, {@code LocalTime}, {@code MonthDay},
     * {@code OffsetDateTime}, {@code OffsetTime}, {@code Period}, {@code Year},
     * {@code YearMonth}, {@code ZonedDateTime}, {@code ZoneId} and {@code ZoneOffset};
     * not other types of the package, like {@code Clock}, or ones in sub-packages),
     * {@code Date}, {@code Calendar}, {@code GregorianCalendar}, {@code Locale},
     * {@code Currency} and {@code TimeZone} (but not all of {@code java.util}:
     * some types there have side effects on construction, like {@code Timer});
     * {@code java.net.URI}, {@code java.io.File} and {@code java.nio.file.Path} (no file
     * access); {@code java.sql.Date}, {@code java.sql.Time} and {@code java.sql.Timestamp}
     * (matched by name: {@code java.sql} is an optional module); {@code CharSequence}
     * (read as {@code String}); and {@link JsonNode} (and its standard subtypes), read by
     * tree model deserializers. NOTE: not {@code Serializable}, although read as
     * {@code Object} (untyped values only) by default.
     * NOTE: not {@code java.net.URL} or {@code java.net.InetAddress}, use of which may
     * cause DNS lookups.
     *
     * @param type Type to check
     *
     * @return {@code true} if type is known to be safe (as explained above);
     *    {@code false} otherwise
     *
     * @since 3.4
     */
    public static boolean isKnownSafeType(JavaType type)
    {
        // Arrays are as safe as their element types
        while (type.isArrayType()) {
            type = type.getContentType();
        }
        if (type.isJavaLangObject()) {
            return true;
        }
        final Class<?> raw = type.getRawClass();
        if (type.isEnumType()) {
            // Only actual enum types (not classes of enum constants with body); and
            // `Enum` itself (not deserializable) as bound of key/content type of
            // `EnumSet`, `EnumMap`
            return raw.isEnum() || (raw == Enum.class);
        }
        if ((type.isContainerType() || type.isReferenceType())
                && raw.getName().startsWith("java.util.")) {
            // ... and containers as safe as their key, content types
            final JavaType keyType = type.getKeyType();
            final JavaType contentType = type.getContentType();
            return ((keyType == null) || isKnownSafeType(keyType))
                    && ((contentType == null) || isKnownSafeType(contentType));
        }
        if ((raw == String.class) || (ClassUtil.primitiveType(raw) != null)
                || (raw == Number.class) || (raw == BigDecimal.class) || (raw == BigInteger.class) || (raw == UUID.class)
                || (raw == AtomicBoolean.class) || (raw == AtomicInteger.class) || (raw == AtomicLong.class)
                || (raw == StringBuilder.class) || (raw == StringBuffer.class)) {
            return true;
        }
        // [databind#6496]: well-known value types
        if ((raw == Date.class) || (raw == Calendar.class) || (raw == GregorianCalendar.class)
                || (raw == Locale.class) || (raw == Currency.class) || (raw == TimeZone.class)
                || (raw == URI.class) || (raw == File.class) || (raw == Path.class)
                || (raw == CharSequence.class) || (raw == JsonNode.class)
                // only standard node types: others may have custom deserializers
                || (JsonNode.class.isAssignableFrom(raw)
                        && raw.getName().startsWith("tools.jackson.databind.node."))) {
            return true;
        }
        final String name = raw.getName();
        if (name.startsWith("java.sql.")) {
            return name.equals("java.sql.Date") || name.equals("java.sql.Time")
                    || name.equals("java.sql.Timestamp");
        }
        return SAFE_JAVA_TIME_TYPES.contains(raw);
    }

    // Value types of `java.time` (enums of it are safe as enums): not all types
    // of the package, like `Clock` or (non-public) `Ser`
    private final static Set<Class<?>> SAFE_JAVA_TIME_TYPES = Set.of(
            Duration.class, Instant.class, LocalDate.class, LocalDateTime.class,
            LocalTime.class, MonthDay.class, OffsetDateTime.class, OffsetTime.class,
            Period.class, Year.class, YearMonth.class, ZonedDateTime.class,
            ZoneId.class, ZoneOffset.class);

    /**
     * Shared base class with partial implementation (with all validation calls returning
     * {@link Validity#INDETERMINATE}) and convenience methods for indicating failure reasons.
     * Use of this base class is strongly recommended over directly implement
     */
    public abstract static class Base
        extends PolymorphicTypeValidator
        implements java.io.Serializable
    {
        @Serial
        private static final long serialVersionUID = 1L;

        @Override
        public Validity validateBaseType(DatabindContext ctxt, JavaType baseType)
        {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubClassName(DatabindContext ctxt, JavaType baseType, String subClassName)
        {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubType(DatabindContext ctxt, JavaType baseType, JavaType subType)
        {
            return Validity.INDETERMINATE;
        }
    }
}
