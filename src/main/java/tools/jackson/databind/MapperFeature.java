package tools.jackson.databind;

import tools.jackson.databind.annotation.JsonSerialize;

/**
 * Enumeration that defines simple on/off features to set
 * for {@link ObjectMapper}, and accessible (but not changeable)
 * via {@link ObjectReader} and {@link ObjectWriter} (as well as
 * through various convenience methods through context objects).
 */
public enum MapperFeature
{
    /*
    /**********************************************************************
    /* General introspection features
    /**********************************************************************
     */

    /**
     * Feature that determines whether annotation introspection
     * is used for configuration; if enabled, configured
     * {@link AnnotationIntrospector} will be used: if disabled,
     * no annotations are considered.
     *<p>
     * Feature is enabled by default.
     */
    USE_ANNOTATIONS(true),

    /**
     * Feature that determines whether otherwise regular "getter"
     * methods (but only ones that handle {@link java.util.Collection}s
     * and {@link java.util.Map}s, not getters of other types)
     * can be used for purpose of getting a reference to
     * {@code Collection} / {@code Map} valued properties,
     * without requiring a setter method.
     * This is similar to how JAXB framework sets {@code Collection}s
     * and {@code Map}s: no setter is involved, just getter.
     *<p>
     * Note that such getters-as-setters methods have lower
     * precedence than setters, so they are only used if no
     * setter is found for the Map/Collection property.
     *<p>
     * Feature is disabled by default since 3.0 (in 2.x was enabled)
     */
    USE_GETTERS_AS_SETTERS(false),

    /**
     * Feature that determines how <code>transient</code> modifier for fields
     * is handled: if disabled, it is only taken to mean exclusion of the field
     * as an accessor; if true, it is taken to imply removal of the whole property.
     *<p>
     * Feature is disabled by default, meaning that existence of `transient`
     * for a field does not necessarily lead to ignoral of getters or setters
     * but just ignoring the use of field for access.
     *<p>
     * NOTE! This should have no effect on <b>explicit</b> ignoral annotation
     * possibly added to {@code transient} fields: those should always have expected
     * semantics (same as if field was not {@code transient}).
     */
    PROPAGATE_TRANSIENT_MARKER(false),

    /**
     * Feature that determines whether getters (getter methods)
     * can be auto-detected if there is no matching mutator (setter,
     * constructor parameter or field) or not: if set to true,
     * only getters that match a mutator are auto-discovered; if
     * false, all auto-detectable getters can be discovered.
     *<p>
     * Feature is disabled by default.
     */
    REQUIRE_SETTERS_FOR_GETTERS(false),

    /**
     * Feature that determines whether member fields declared as 'final' may
     * be auto-detected to be used mutators (used to change value of the logical
     * property) or not. If enabled, 'final' access modifier has no effect, and
     * such fields may be detected according to usual visibility and inference
     * rules; if disabled, such fields are NOT used as mutators except if
     * explicitly annotated for such use.
     *<p>
     * Feature is disabled by default in Jackson 3.x, in 2.x it was enabled by default.
     */
    ALLOW_FINAL_FIELDS_AS_MUTATORS(false),

    /**
     * Feature that determines whether member mutators (fields and
     * setters) may be "pulled in" even if they are not visible,
     * as long as there is a visible accessor (getter or field) with same name.
     * For example: field "value" may be inferred as mutator,
     * if there is visible or explicitly marked getter "getValue()".
     * If enabled, inferring is enabled; otherwise (disabled) only visible and
     * explicitly annotated accessors are ever used.
     *<p>
     * Note that 'getters' are never inferred and need to be either visible (including
     * bean-style naming) or explicitly annotated.
     *<p>
     * Feature is enabled by default.
     */
    INFER_PROPERTY_MUTATORS(true),

    /**
     * Feature that determines handling of {@code java.beans.ConstructorProperties}
     * annotation: when enabled, it is considered as alias of
     * {@link com.fasterxml.jackson.annotation.JsonCreator}, to mean that constructor
     * should be considered a property-based Creator; when disabled, only constructor
     * parameter name information is used, but constructor is NOT considered an explicit
     * Creator (although may be discovered as one using other annotations or heuristics).
     *<p>
     * Feature is mostly used to help interoperability with frameworks like Lombok
     * that may automatically generate {@code ConstructorProperties} annotation
     * but without necessarily meaning that constructor should be used as Creator
     * for deserialization.
     *<p>
     * Feature is enabled by default.
     */
    INFER_CREATOR_FROM_CONSTRUCTOR_PROPERTIES(true),

    /**
     * Feature that when enabled will allow getters with is-Prefix also for
     * non-boolean return types; if disabled only methods that return
     * {@code boolean} or {@code Boolean} qualify as "is getters".
     * <p>
     * Feature is disabled by default for backwards compatibility.
     *
     * @since 2.14
     */
    ALLOW_IS_GETTERS_FOR_NON_BOOLEAN(false),

    /**
     * Feature that determines whether, for Java {@code Record} types, Jackson should
     * only infer getter methods from actual Record components, or whether
     * getter methods should be auto-detected based on name (and within limits
     * of Jackson visibility as per {@code @JsonAutoDetect} and defaults).
     * <p>
     * When enabled (true), only getter methods matching Record component names will ever
     * be auto-detected for serialization; helper methods like {@code getDisplayName()} on a
     * Record with component {@code name} will NOT be serialized unless explicitly
     * annotated with {@code @JsonProperty}.
     * <p>
     * When disabled (false, the default), public getter methods following JavaBean
     * conventions may be auto-detected, which may include helper methods that are not
     * Record components.
     * <p>
     * Note that:
     * <ul>
     *  <li>Explicit annotations ({@code @JsonProperty}, {@code @JsonGetter}, etc.)
     *      always take precedence and will work regardless of this setting</li>
     *  <li>This setting only affects getter detection for Records; it does NOT affect
     *      setter or field detection, and has no effect on regular POJOs</li>
     * </ul>
     * <p>
     * Feature is disabled by default for backward compatibility.
     *
     * @since 3.1
     */
    INFER_RECORD_GETTERS_FROM_COMPONENTS_ONLY(false),

    /**
     * Feature that determines whether nominal property type of {@link Void} is
     * allowed for Getter methods to indicate {@code null} valued pseudo-property
     * or not. If enabled, such properties are recognized (see [databind#2675] for
     * reasons -- mostly things related to frameworks, code generation); if disabled,
     * such property accessors (or at least getters) are ignored.
     *<p>
     * Feature is enabled by default.
     */
    ALLOW_VOID_VALUED_PROPERTIES(true),

    /**
     * Feature that controls whether Jackson should detect Constructor and
     * (factory) method parameter names (as "Implicit Names") -- similar to how
     * {@code java.lang.reflect.Field} names are detected.
     * This can avoid need to add explicit annotations
     * like {@code @JsonProperty} for parameter names and allow for Creator
     * (constructor / factory method) auto-detection (without explicit
     * {@code @JsonCreator} annotation) as well.
     * <p>
     * In Jackson 2.x this functionality was provided by the separate
     * {@code jackson-parameter-names} module; starting with Jackson 3.x functionality
     * has been merged into core databind and is enabled by default.
     * <p>
     * Disabling this feature restores the older Jackson 2.x behavior where
     * parameter names were not available as Implicit Names unless the external module
     * was explicitly registered (NOTE: there is no 3.x version of
     * {@code jackson-parameter-names} module).
     * <p>
     * Note that for constructor and factory method parameter names to be
     * available at runtime, classes must be compiled with the Java compiler
     * {@code -parameters} option.
     *<p>
     * Feature is enabled by default.
     *
     * @since 3.0
     */
    DETECT_PARAMETER_NAMES(true),

    /*
    /**********************************************************************
    /* Access modifier handling
    /**********************************************************************
     */

    /**
     * Feature that determines whether method and field access
     * modifier settings can be overridden when accessing
     * properties. If enabled, method
     * {@link java.lang.reflect.AccessibleObject#setAccessible}
     * may be called to enable access to otherwise unaccessible objects.
     *<p>
     * Note that this setting may have significant performance implications,
     * since access override helps remove costly access checks on each
     * and every Reflection access. If you are considering disabling
     * this feature, be sure to verify performance consequences if usage
     * is performance sensitive.
     * Also note that performance effects vary between Java platforms
     * (JavaSE vs Android, for example), as well as JDK versions: older
     * versions seemed to have more significant performance difference.
     *<p>
     * Conversely, on some platforms, it may be necessary to disable this feature
     * as platform does not allow such calls. For example, when developing
     * Applets (or other Java code that runs on tightly restricted sandbox),
     * it may be necessary to disable the feature regardless of performance effects.
     *<p>
     * Feature is enabled by default.
     */
    CAN_OVERRIDE_ACCESS_MODIFIERS(true),

    /**
     * Feature that determines that forces call to
     * {@link java.lang.reflect.AccessibleObject#setAccessible} even for
     * <code>public</code> accessors -- that is, even if no such call is
     * needed from functionality perspective -- if call is allowed
     * (that is, {@link #CAN_OVERRIDE_ACCESS_MODIFIERS} is set to true).
     * The main reason to enable this feature is possible performance
     * improvement as JDK does not have to perform access checks; these
     * checks are otherwise made for all accessors, including public ones,
     * and may result in slower Reflection calls. Exact impact (if any)
     * depends on Java platform (Java SE, Android) as well as JDK version.
     *<p>
     * Feature is enabled by default, for legacy reasons (it was the behavior
     * until 2.6)
     */
    OVERRIDE_PUBLIC_ACCESS_MODIFIERS(true),

    /**
     * Feature that inverse logic in {@link com.fasterxml.jackson.annotation.JsonProperty#access}
     * for <code>READ_ONLY</code> and <code>WRITE_ONLY</code>.
     *<p>
     * Feature is disabled by default.
     *
     * @since 2.19
     */
    INVERSE_READ_WRITE_ACCESS(false),

    /*
    /**********************************************************************
    /* Type-handling features
    /**********************************************************************
     */

    /**
     * Feature that determines whether the type detection for
     * serialization should be using actual dynamic runtime type,
     * or declared static type.
     * Note that deserialization always uses declared static types
     * since no runtime types are available (as we are creating
     * instances after using type information).
     *<p>
     * This global default value can be overridden at class, method
     * or field level by using {@link JsonSerialize#typing} annotation
     * property.
     *<p>
     * Feature is disabled by default which means that dynamic runtime types
     * are used (instead of declared static types) for serialization.
     */
    USE_STATIC_TYPING(false),

    /**
     * Feature that specifies whether the declared base type of a polymorphic value
     * is to be used as the "default" implementation, if no explicit default class
     * is specified via {@code @JsonTypeInfo.defaultImpl} annotation.
     *<p>
     * Note that feature only has effect on deserialization of regular polymorphic properties:
     * it does NOT affect non-polymorphic cases, and is unlikely to work with Default Typing.
     *<p>
     * Feature is disabled by default for backwards compatibility.
     */
    USE_BASE_TYPE_AS_DEFAULT_IMPL(false),

    /**
     * Feature that enables inferring builder type bindings from the value type
     * being deserialized. This requires that the generic type declaration on
     * the value type match that on the builder exactly: mismatched type declarations
     * are not necessarily detected by databind.
     *<p>
     * Feature is enabled by default which means that deserialization does
     * support deserializing types via builders with type parameters (generic types).
     *<p>
     * See: <a href="https://github.com/FasterXML/jackson-databind/issues/921">databind#921</a>
     */
    INFER_BUILDER_TYPE_BINDINGS(true),

    /**
     * Feature that determines what happens when deserializing to a registered sub-type
     * (polymorphic deserialization), but no type information has been provided.
     * If enabled, then an {@code InvalidTypeIdException} will be thrown;
     * if disabled then the deserialization may proceed without the type information
     * if sub-type is legit target (non-abstract).
     *<p>
     * Feature is enabled by default.
     */
    REQUIRE_TYPE_ID_FOR_SUBTYPES(true),

    /*
    /**********************************************************************
    /* View-related features
    /**********************************************************************
     */

    /**
     * Feature that determines whether properties that have no view
     * annotations are included in JSON serialization views (see
     * {@link com.fasterxml.jackson.annotation.JsonView} for more
     * details on JSON Views).
     * If enabled, non-annotated properties will be included;
     * when disabled, they will be excluded. So this feature
     * changes between "opt-in" (feature disabled) and
     * "opt-out" (feature enabled) modes.
     *<p>
     * Feature is disabled by default as of Jackson 3.0 (in 2.x it was enabled),
     * meaning that non-annotated
     * properties are not included views if there is no
     * {@link com.fasterxml.jackson.annotation.JsonView} annotation.
     *<p>
     * Note: enabled by
     * {@link tools.jackson.databind.cfg.MapperBuilder#configureForJackson2()}
     * (and so by {@code builderWithJackson2Defaults()}) to match 2.x behavior.
     */
    DEFAULT_VIEW_INCLUSION(false),

    /*
    /**********************************************************************
    /* Generic output features
    /**********************************************************************
     */

    /**
     * Feature that defines default property serialization order used
     * for POJO properties.
     * If enabled, default ordering is alphabetic (similar to
     * how {@link com.fasterxml.jackson.annotation.JsonPropertyOrder#alphabetic()}
     * works); if disabled, order is unspecified (based on what JDK gives
     * us, which may be declaration order, but is not guaranteed).
     *<p>
     * Note that this is just the default behavior and can be overridden by
     * explicit overrides in classes (for example with
     * {@link com.fasterxml.jackson.annotation.JsonPropertyOrder} annotation)
     *<p>
     * Note: does <b>not</b> apply to {@link java.util.Map} serialization (since
     * entries are not considered Bean/POJO properties.
     *<p>
     * Feature is enabled by default since 3.0 (in 2.x was disabled)
     */
    SORT_PROPERTIES_ALPHABETICALLY(true),

    /**
     * Feature that defines whether Creator properties (ones passed through
     * constructor or static factory method) should be sorted before other properties
     * for which no explicit order is specified, in case where alphabetic
     * ordering is to be used for such properties.
     * Note that in either case explicit order (whether by name or by index)
     * will have precedence over this setting.
     *<p>
     * Note: does <b>not</b> apply to {@link java.util.Map} serialization (since
     * entries are not considered Bean/POJO properties.
     * <p>
     * WARNING: Disabling it may have a negative impact on deserialization performance.
     * When disabled, all properties before the last creator property in the input need to be buffered,
     * since all creator properties are required to create the instance.
     * Enabling this feature ensures that there is as little buffering as possible. 
     *<p>
     * Feature is enabled by default.
     */
    SORT_CREATOR_PROPERTIES_FIRST(true),

    /**
     * Feature that determines whether explicit
     * {@link com.fasterxml.jackson.annotation.JsonProperty#index()} values
     * participate in POJO property ordering.
     * When enabled (default), properties with an explicit index are sorted by
     * that index and placed before non-indexed properties.
     * When disabled, index values are ignored for ordering purposes and no longer
     * take precedence over other applicable ordering rules (such as alphabetic
     * ordering via {@link #SORT_PROPERTIES_ALPHABETICALLY} or
     * {@link com.fasterxml.jackson.annotation.JsonPropertyOrder#alphabetic()}).
     *<p>
     * Note that this feature affects POJO property ordering logic used by
     * shared property introspection paths.
     *<p>
     * Note that disabling this feature does NOT affect
     * {@link com.fasterxml.jackson.annotation.JsonPropertyOrder#value()} explicit
     * name-based ordering, which always takes precedence.
     *<p>
     * Feature is enabled by default.
     *
     * @since 3.2 (and 2.22 for 2.x)
     */
    SORT_PROPERTIES_BY_INDEX(true),

    /*
    /**********************************************************************
    /* Name-related features
    /**********************************************************************
     */

    /**
     * Feature that will allow for more forgiving deserialization of incoming JSON.
     * If enabled, the bean properties will be matched using their lower-case equivalents,
     * meaning that any case-combination (incoming and matching names are canonicalized
     * by lower-casing) should work.
     *<p>
     * Note that there is additional performance overhead since incoming property
     * names need to be lower-cased before comparison, for cases where there are upper-case
     * letters. Overhead for names that are already lower-case should be negligible.
     *<p>
     * Feature is disabled by default.
     */
    ACCEPT_CASE_INSENSITIVE_PROPERTIES(false),

    /**
     * Feature that determines if Enum deserialization should be case sensitive or not.
     * If enabled, Enum deserialization will ignore case, that is, case of incoming String
     * value and enum id (depending on other settings, either `name()`, `toString()`, or
     * explicit override) do not need to match.
     *<p>
     * This allows both Enum-as-value deserialization and Enum-as-Map-key, unlike some
     * other settings that are separate for value/key handling.
     *<p>
     * Feature is disabled by default.
     */
    ACCEPT_CASE_INSENSITIVE_ENUMS(false),

    /**
     * Feature that permits parsing some enumerated text-based value types but ignoring the case
     * of the values on deserialization: for example, date/time type deserializers.
     * Support for this feature depends on deserializer implementations using it.
     *<p>
     * Note, however, that regular {@code Enum} types follow {@link #ACCEPT_CASE_INSENSITIVE_ENUMS}
     * setting instead.
     *<p>
     * Feature is disabled by default.
     */
    ACCEPT_CASE_INSENSITIVE_VALUES(false),

    /**
     * Feature that can be enabled to make property names be
     * overridden by wrapper name (usually detected with annotations
     * as defined by {@link AnnotationIntrospector#findWrapperName}.
     * If enabled, all properties that have associated non-empty Wrapper
     * name will use that wrapper name instead of property name.
     * If disabled, wrapper name is only used for wrapping (if anything).
     *<p>
     * Feature is disabled by default.
     */
    USE_WRAPPER_NAME_AS_PROPERTY_NAME(false),

    /**
     * Feature that when enabled will allow explicitly named properties (i.e., fields or methods
     * annotated with {@link com.fasterxml.jackson.annotation.JsonProperty}("explicitName")) to
     * be re-named by a {@link PropertyNamingStrategy}, if one is configured.
     * <p>
     * Feature is disabled by default.
     */
    ALLOW_EXPLICIT_PROPERTY_RENAMING(false),

    /**
     * Feature that can be enabled to solve problem where an upper-case letter in
     * the first 2 characters of Java field name (like {@code "IPhone"} or {@code "iPhone"})
     * prevents match with property name derived from accessors (getter like
     * {@code getIPhone()} becomes {@code "iphone"}).
     * If enabled, additional checking is done with case-insensitive comparison (for
     * cases of the first or second letter of Field name being upper-case) to merge
     * accessors. If disabled, no special processing is done.
     * <p>
     * Feature is enabled by default since 3.0 (in 2.x was disabled)
     */
    FIX_FIELD_NAME_UPPER_CASE_PREFIX(true),

    /*
    /**********************************************************************
    /* Coercion features
    /**********************************************************************
     */

    /**
     * Feature that determines whether coercions from secondary representations are allowed
     * for simple non-textual scalar types: numbers and booleans. This includes `primitive`
     * types and their wrappers, but excludes `java.lang.String` and date/time types.
     *<p>
     * When feature is disabled, only strictly compatible input may be bound: numbers for
     * numbers, boolean values for booleans. When feature is enabled, conversions from
     * JSON String are allowed, as long as textual value matches (for example, String
     * "true" is allowed as equivalent of JSON boolean token `true`; or String "1.0"
     * for `double`).
     *<p>
     * Note that it is possible that other configurability options can override this
     * in closer scope (like on per-type or per-property basis); this is just the global
     * default.
     *<p>
     * Feature is enabled by default (for backwards compatibility since this was the
     * default behavior)
     */
    ALLOW_COERCION_OF_SCALARS(true),

    /*
    /**********************************************************************
    /* Other features
    /**********************************************************************
     */

    /**
     * Setting that determines whether wrapper types for primitives (like
     * {@link java.lang.Boolean}) have default value of {@code null} (feature
     * {@code true} / enabled) or the default matching primitive default
     * (for {@code java.lang.Boolean} would be {@code Boolean.FALSE}) (when
     * feature {@code false} / disabled).
     *<p>
     * Default value is mostly relevant for serialization inclusion checks
     * using {@code @JsonInclude} annotation.
     *<p>
     * Feature is disabled by default, {@code false}, for backwards-compatibility.
     *
     * @since 3.1
     */
    WRAPPERS_DEFAULT_TO_NULL(false),

    /**
     * Setting that determines what happens if an attempt is made to explicitly
     * "merge" value of a property, where value does not support merging; either
     * merging is skipped and new value is created ({@code true}) or
     * an exception is thrown ({@code false}).
     *<p>
     * Feature is enabled by default, to allow use of merge defaults even in presence
     * of some unmergeable properties.
     */
    IGNORE_MERGE_FOR_UNMERGEABLE(true),

    /**
     * Feature that determines whether {@link ObjectReader} applies default values
     * defined in class definitions in cases where the input data omits the relevant values.
     *<p>
     * Not all modules will respect this feature. Initially, only {@code jackson-module-scala}
     * will respect this feature but other modules may add support over time.
     *<p>
     * Feature is enabled by default.
     *
     * @since 2.13
     */
    APPLY_DEFAULT_VALUES(true),

    /**
     * Setting that determines how {@link com.fasterxml.jackson.annotation.JsonInclude.Include#NON_DEFAULT}
     * works when set as the global default property inclusion (via
     * {@code MapperBuilder.changeDefaultPropertyInclusion()}).
     *<p>
     * When disabled ({@code false}), global {@code NON_DEFAULT} uses static type-based
     * defaults ({@code null} for objects, {@code 0} for primitives, {@code ""} for Strings).
     * This can break round-trip consistency when bean fields have non-trivial default values
     * (e.g. {@code String field = "a default"}).
     *<p>
     * When enabled ({@code true}), global {@code NON_DEFAULT} behaves the same as
     * per-class {@code @JsonInclude(NON_DEFAULT)}: it instantiates the bean using
     * the no-arg constructor and compares property values against that default instance.
     * This ensures round-trip consistency: values that match the constructor defaults
     * are suppressed during serialization and restored by the constructor during
     * deserialization.
     * As with per-class setting, a {@code null} value is written explicitly
     * if the real default value is non-null (so that it round-trips); if the real
     * default is {@code null}, nulls are suppressed.
     * Note that if class-level inclusion overrides global {@code NON_DEFAULT} (for example,
     * {@code @JsonInclude(NON_NULL)} on the class), per-property {@code NON_DEFAULT} for
     * properties of that class uses static type-based defaults, and nulls are suppressed.
     *<p>
     * If the bean cannot be instantiated (for example, no default constructor is
     * available), real defaults cannot be determined and handling falls back to that of
     * the disabled case: static type-based defaults, plus suppression of
     * values deemed "empty" by the serializer (for non-{@code Record} types).
     * This applies to per-class {@code NON_DEFAULT} as well.
     *<p>
     * Feature is disabled by default for backwards-compatibility.
     *
     * @since 3.2 (null handling changed in 3.3, no-default-bean handling in 3.3)
     */
    USE_REAL_INCLUDE_NON_DEFAULT(false),

    /**
     * Feature that, when enabled, forces external type id properties
     * (see {@link com.fasterxml.jackson.annotation.JsonTypeInfo.As#EXTERNAL_PROPERTY})
     * to always be visible to the containing bean, regardless of the
     * {@code visible} setting in {@link com.fasterxml.jackson.annotation.JsonTypeInfo}.
     * This restores pre-3.2 behavior where external type id properties were
     * always deserialized into bean properties even when {@code visible=false}
     * (the default) (see https://github.com/FasterXML/jackson-databind/issues/1329 for
     * details)
     *<p>
     * When disabled (default), {@code visible=false} is respected and external
     * type id properties are only used for type resolution, not set on the bean.
     *<p>
     * Feature is disabled by default.
     *
     * @since 3.2
     */
    EXTERNAL_TYPE_ID_ALWAYS_VISIBLE(false),

    /**
     * Feature that determines whether polymorphic deserialization that uses
     * Class-based Type Id mechanism ({@code JsonTypeInfo.Id.CLASS} or
     * {@code JsonTypeInfo.Id.MINIMAL_CLASS}; via annotations or Default Typing)
     * with an unsafe base type -- such as {@code java.lang.Object} ("untyped" values),
     * {@code java.io.Serializable} or {@code java.lang.Comparable} (see
     * {@link tools.jackson.databind.jsontype.DefaultBaseTypeLimitingValidator#isUnsafeBaseType(Class)}
     * for full list) -- only accepts classes that are either explicitly registered as
     * subtypes (by calling {@link tools.jackson.databind.cfg.MapperBuilder#registerSubtypes}
     * or using annotation {@link com.fasterxml.jackson.annotation.JsonSubTypes}), or
     * are "safe" types (see {@link DatabindContext#isSafePolymorphicSubType}).
     * This applies to all classes a Type Id names: also to type parameters of
     * generic Type Ids and to element types of array Type Ids.
     * Type Ids that name other classes are rejected (with
     * {@link tools.jackson.databind.exc.InvalidTypeIdException}).
     *<p>
     * Limitation is in addition to checks by configured
     * {@link tools.jackson.databind.jsontype.PolymorphicTypeValidator}: that still
     * needs to allow the base type, as well as the subtype. Unlike
     * {@link DeserializationFeature#FAIL_ON_SUBTYPE_CLASS_NOT_REGISTERED}, feature
     * has no effect on polymorphic values with other base types.
     *<p>
     * Feature is disabled by default.
     *
     * @since 3.4
     */
    REQUIRE_REGISTERED_SUBTYPES_FOR_UNSAFE_BASE_TYPES(false)
    ;

    private final boolean _defaultState;
    private final long _mask;

    public static long collectLongDefaults() {
        long flags = 0;
        for (MapperFeature value : MapperFeature.values()) {
            if (value.enabledByDefault()) {
                flags |= value.getLongMask();
            }
        }
        return flags;
    }

    private MapperFeature(boolean defaultState) {
        _defaultState = defaultState;
        _mask = (1L << ordinal());
    }

    public boolean enabledByDefault() { return _defaultState; }

    public long getLongMask() {
        return _mask;
    }

    public boolean enabledIn(long flags) {
        return (flags & _mask) != 0;
    }
}
