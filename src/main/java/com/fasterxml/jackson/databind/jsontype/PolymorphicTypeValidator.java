package com.fasterxml.jackson.databind.jsontype;

import java.io.File;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Currency;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.cfg.MapperConfig;
import com.fasterxml.jackson.databind.util.ClassUtil;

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
 *  {@link #validateSubType(MapperConfig, JavaType, JavaType)} is called: if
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
 * methods (to allow only overriding relevant methods implementation cares about)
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
    private static final long serialVersionUID = 1L;

    /**
     * Definition of return values to indicate determination regarding validity.
     */
    public enum Validity {
        /**
         * Value that indicates that Class name or Class is allowed for use without further checking
         */
        ALLOWED,
        /**
         * Value that indicates that Class name or Class is NOT allowed and no further checks are
         * needed or allowed
         */
        DENIED,

        /**
         * Value that indicates that Class name or Class validity can not be confirmed by validator
         * and further checks are needed.
         *<p>
         * Typically if validator can not establish validity from Type Id or Class (name), eventual
         * determination will be {@code DENIED}, for safety reasons.
         */
        INDETERMINATE
    }

    /**
     * Method called when a property with polymorphic value is encountered, and a
     * {@code TypeResolverBuilder} is needed. Intent is to allow early determination
     * of cases where subtyping is completely denied (for example for security reasons),
     * or, conversely, allowed for allow subtypes (when base type guarantees that all subtypes
     * are known to be safe). Check can be thought of as both optimization (for latter case)
     * and eager-fail (for former case) to give better feedback.
     *
     * @param config Configuration for resolution: typically will be {@code DeserializationConfig}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be instances
     *   of this type and assignment compatibility is verified by Jackson core
     *
     * @return Determination of general validity of all subtypes of given base type; if
     *    {@link Validity#ALLOWED} returned, all subtypes will automatically be accepted without
     *    further checks; is {@link Validity#DENIED} returned no subtyping allowed at all
     *    (caller will usually throw an exception); otherwise (return {@link Validity#INDETERMINATE})
     *    per sub-type validation calls are made for each new subclass encountered.
     */
    public abstract Validity validateBaseType(MapperConfig<?> config, JavaType baseType);

    /**
     * Method called after intended class name for subtype has been read (and in case of minimal
     * class name, expanded to fully-qualified class name) but before attempt is made to
     * look up actual {@link java.lang.Class} or {@link JavaType}.
     * Validator may be able to
     * determine validity of eventual type (and return {@link Validity#ALLOWED} or
     * {@link Validity#DENIED}) or, if not able to, can defer validation to actual
     * resolved type by returning {@link Validity#INDETERMINATE}.
     *<p>
     * Validator may also choose to indicate denial by throwing a {@link JsonMappingException}
     * (such as {@link com.fasterxml.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param config Configuration for resolution: typically will be {@code DeserializationConfig}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be instances
     *   of this type and assignment compatibility is verified by Jackson core
     * @param subClassName Name of class that will be resolved to {@link java.lang.Class} if
     *   (and only if) validity check is not denied.
     *
     * @return Determination of validity of given class name, as a subtype of given base type:
     *   should NOT return {@code null}
     */
    public abstract Validity validateSubClassName(MapperConfig<?> config, JavaType baseType,
            String subClassName) throws JsonMappingException;

    /**
     * Method called after class name has been resolved to actual type, in cases where previous
     * call to {@link #validateSubClassName} returned {@link Validity#INDETERMINATE}.
     * Validator should be able to determine validity and return appropriate {@link Validity}
     * value, although it may also
     *<p>
     * Validator may also choose to indicate denial by throwing a {@link JsonMappingException}
     * (such as {@link com.fasterxml.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param config Configuration for resolution: typically will be {@code DeserializationConfig}
     * @param baseType Nominal base type used for polymorphic handling: subtypes MUST be instances
     *   of this type and assignment compatibility has been verified by Jackson core
     * @param subType Resolved subtype to validate
     *
     * @return Determination of validity of given class name, as a subtype of given base type:
     *   should NOT return {@code null}
     */
    public abstract Validity validateSubType(MapperConfig<?> config, JavaType baseType,
            JavaType subType) throws JsonMappingException;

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
     * Validator may also choose to indicate denial by throwing a {@link JsonMappingException}
     * (such as {@link com.fasterxml.jackson.databind.exc.InvalidTypeIdException})
     *
     * @param config Configuration for resolution: typically either {@code DeserializationConfig}
     *   or {@code SerializationConfig}
     * @param baseType Nominal base type the array type was resolved for
     * @param arrayType Array type named by the type id, already approved as subtype
     *
     * @return {@code true} if the approval of the array type covers its element type
     *
     * @since 2.18.12
     */
    public boolean isArrayTypeAllowedExplicitly(MapperConfig<?> config, JavaType baseType,
            JavaType arrayType) throws JsonMappingException {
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
     * @param config Configuration for resolution: typically either {@code DeserializationConfig}
     *   or {@code SerializationConfig}
     * @param baseType Nominal base type the container type was resolved for
     * @param containerType Container type named by the type id, already approved
     *
     * @return {@code true} if the approval of the container type covers key and
     *   content types its class declares
     *
     * @since 2.18.13
     */
    public boolean isContainerTypeAllowedExplicitly(MapperConfig<?> config, JavaType baseType,
            JavaType containerType) throws JsonMappingException {
        return false;
    }

    /**
     * Helper method for checking whether given type is known to be safe to resolve
     * from a type id without further validation: one that cannot be used as a
     * "gadget" type, since no attacker-controlled constructor or setter can be invoked.
     * May be used by validators, see
     * {@link BasicPolymorphicTypeValidator.Builder#allowIfSubTypeIsKnownSafe()}.
     *<p>
     * Known safe types are:
     *<ul>
     * <li>{@code Object} (values are read as "untyped", or have type ids of their own)
     *  </li>
     * <li>Enum types (all of them, not just JDK ones: note that an enum type may
     *   declare {@code @JsonCreator} factory method), and {@code java.lang.Enum}
     *   itself (as bound of type parameters of {@code EnumSet} and {@code EnumMap});
     *   but not classes of enum constants with body
     *  </li>
     * <li>Scalar types: {@code String}, {@code CharSequence}, {@code StringBuilder},
     *   {@code StringBuffer}, primitive types (and wrappers), {@code Number},
     *   {@code BigDecimal}, {@code BigInteger}, {@code AtomicBoolean},
     *   {@code AtomicInteger}, {@code AtomicLong} and {@code UUID}
     *  </li>
     * <li>Date/time value types: {@code Date}, {@code Calendar},
     *   {@code GregorianCalendar}, {@code TimeZone}; {@code java.sql.Date},
     *   {@code java.sql.Time}, {@code java.sql.Timestamp}; and from {@code java.time}
     *   {@code Duration}, {@code Instant}, {@code LocalDate}, {@code LocalDateTime},
     *   {@code LocalTime}, {@code MonthDay}, {@code OffsetDateTime}, {@code OffsetTime},
     *   {@code Period}, {@code Year}, {@code YearMonth}, {@code ZonedDateTime},
     *   {@code ZoneId} and {@code ZoneOffset} (but not others, like {@code Clock})
     *  </li>
     * <li>Other value types: {@code Locale}, {@code Currency}, {@code java.net.URI},
     *   {@code java.io.File} and {@code java.nio.file.Path} (no file access)
     *  </li>
     * <li>{@link JsonNode} and its standard subtypes
     *  </li>
     * <li>{@code java.util} container (Collection, Map, reference) types -- including
     *   ones in sub-packages and JDK-internal implementation types -- if their
     *   key and content types are known safe ({@code ArrayList} and
     *   {@code ArrayList<String>} are, {@code ArrayList<Gadget>} is not)
     *  </li>
     * <li>Array types, if their element type is known safe
     *  </li>
     *</ul>
     * Notably NOT included are {@code Serializable}, other types of {@code java.util}
     * (some have side effects on construction, like {@code Timer}), and
     * {@code java.net.URL} and {@code java.net.InetAddress} (may cause DNS lookups).
     *<p>
     * NOTE: subtype passed to {@link #validateSubType} also has type parameters from
     * polymorphic base type ({@code ArrayList<Foo>} for type id {@code java.util.ArrayList}
     * of property declared as {@code Collection<Foo>}): validators that only want to
     * check the class named by type id should pass type-erased type
     * ({@code config.constructType(subType.getRawClass())}) instead.
     *<p>
     * NOTE: known safe does not mean deserializable: for example "raw" {@code EnumSet}
     * is known safe but does not specify enum type to use.
     *
     * @param type Type to check
     *
     * @return {@code true} if type is known to be safe (as explained above);
     *    {@code false} otherwise
     *
     * @since 2.24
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
                        && raw.getName().startsWith("com.fasterxml.jackson.databind.node."))) {
            return true;
        }
        final String name = raw.getName();
        if (name.startsWith("java.sql.")) {
            return name.equals("java.sql.Date") || name.equals("java.sql.Time")
                    || name.equals("java.sql.Timestamp");
        }
        return name.startsWith("java.time.") && SAFE_JAVA_TIME_TYPES.contains(name);
    }

    // Names of value types of `java.time` (enums of it are safe as enums): not all
    // types of the package, like `Clock` or (non-public) `Ser`. Names, not classes,
    // to avoid loading these classes when this class is loaded
    private final static Set<String> SAFE_JAVA_TIME_TYPES = new HashSet<>(Arrays.asList(
            "java.time.Duration", "java.time.Instant", "java.time.LocalDate",
            "java.time.LocalDateTime", "java.time.LocalTime", "java.time.MonthDay",
            "java.time.OffsetDateTime", "java.time.OffsetTime", "java.time.Period",
            "java.time.Year", "java.time.YearMonth", "java.time.ZonedDateTime",
            "java.time.ZoneId", "java.time.ZoneOffset"));


    /**
     * Shared base class with partial implementation (with all validation calls returning
     * {@link Validity#INDETERMINATE}) and convenience methods for indicating failure reasons.
     * Use of this base class is strongly recommended over directly implement
     */
    public abstract static class Base
        extends PolymorphicTypeValidator
        implements java.io.Serializable
    {
        private static final long serialVersionUID = 1L;

        @Override
        public Validity validateBaseType(MapperConfig<?> config, JavaType baseType) {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubClassName(MapperConfig<?> config, JavaType baseType, String subClassName)
                throws JsonMappingException {
            return Validity.INDETERMINATE;
        }

        @Override
        public Validity validateSubType(MapperConfig<?> config, JavaType baseType, JavaType subType)
                throws JsonMappingException {
            return Validity.INDETERMINATE;
        }
    }
}
