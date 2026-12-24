package tools.jackson.databind.ser.jackson;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;

import tools.jackson.core.*;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.cfg.ConfigOverride;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.introspect.AnnotatedField;
import tools.jackson.databind.introspect.AnnotatedMember;
import tools.jackson.databind.introspect.AnnotatedMethod;
import tools.jackson.databind.introspect.AnnotationMap;
import tools.jackson.databind.jsonFormatVisitors.JsonFormatVisitorWrapper;
import tools.jackson.databind.jsonFormatVisitors.JsonStringFormatVisitor;
import tools.jackson.databind.jsontype.TypeIdResolver;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.BeanSerializer;
import tools.jackson.databind.ser.std.StdDynamicSerializer;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.util.Converter;

/**
 * Serializer class that can serialize Object that have a
 * {@link com.fasterxml.jackson.annotation.JsonValue} annotation to
 * indicate that serialization should be done by calling the method
 * annotated, and serializing result it returns.
 *<p>
 * Implementation note: we will post-process resulting serializer
 * (much like what is done with {@link BeanSerializer})
 * to figure out actual serializers for final types.
 *  This must be done from {@link #createContextual} method, and NOT from constructor;
 * otherwise we could end up with an infinite loop.
 */
@JacksonStdImpl
public class JsonValueSerializer
    extends StdDynamicSerializer<Object>
{
    /**
     * Accessor (field, getter) used to access value to serialize.
     */
    protected final AnnotatedMember _accessor;

    /**
     * Value for annotated accessor.
     */
    protected final JavaType _valueType;

    protected final boolean _staticTyping;

    /**
     * This is a flag that is set in rare (?) cases where this serializer
     * is used for "natural" types (boolean, int, String, double); and where
     * we actually must force type information wrapping, even though
     * one would not normally be added.
     */
    protected final boolean _forceTypeInformation;

    protected final Set<String> _ignoredProperties;

    /**
     * Flag set when the value inclusion configured for the {@code @JsonValue} type
     * (via config override "include as property") does not exclude "empty" values,
     * and nothing more specific has been configured for the enclosing property: if so,
     * {@link #isEmpty} must not report the value as empty.
     * See [databind#5380].
     *
     * @since 3.3
     */
    protected final boolean _emptyCheckDisabled;

    /**
     * Flag set when this serializer is used as key serializer (for {@code Map} keys,
     * {@link #_valueSerializer} being key serializer for the {@code @JsonValue} value):
     * if so, the delegate is contextualized with the enclosing property as is, not with
     * a {@link JsonValueProperty} (see [databind#6517]).
     *
     * @since 3.4
     */
    protected final boolean _keySerializer;

    /**
     * Flag set when the value serializer must be resolved lazily (during serialization),
     * even if {@link #_valueType} is final or static typing is enabled, because the
     * value type forms a type-level cycle back to this serializer: see [databind#6537].
     * Serializer is still located using declared value type, same as when resolved eagerly.
     *
     * @since 3.4
     */
    protected final boolean _cyclicValueType;

    /**
     * Transformer applied to dynamically resolved value serializers (to apply
     * {@link #_ignoredProperties}); held to avoid allocation on every lookup.
     */
    private final UnaryOperator<ValueSerializer<Object>> _ignoredPropertiesTransformer =
            this::_applyIgnoredProperties;

    /*
    /**********************************************************************
    /* Life-cycle
    /**********************************************************************
     */

    /**
     * @param ser Explicit serializer to use, if caller knows it (which
     *    occurs if and only if the "value method" was annotated with
     *    {@link tools.jackson.databind.annotation.JsonSerialize#using}), otherwise
     *    null
     */
    protected JsonValueSerializer(JavaType nominalType,
            JavaType valueType, boolean staticTyping,
            TypeSerializer vts, ValueSerializer<?> ser,
            AnnotatedMember accessor,
            Set<String> ignoredProperties)
    {
        super(nominalType, null, vts, ser);
        _valueType = valueType;
        _staticTyping = staticTyping;
        _accessor = accessor;
        _forceTypeInformation = true; // gets reconsidered when we are contextualized
        _ignoredProperties = ignoredProperties;
        _emptyCheckDisabled = false;
        _keySerializer = false;
        _cyclicValueType = false;
    }

    protected JsonValueSerializer(JsonValueSerializer src, BeanProperty property,
            TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo)
    {
        this(src, property, vts, ser, forceTypeInfo, src._emptyCheckDisabled);
    }

    /**
     * @since 3.3
     */
    protected JsonValueSerializer(JsonValueSerializer src, BeanProperty property,
            TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo,
            boolean emptyCheckDisabled)
    {
        super(src, property, vts, ser);
        _valueType = src._valueType;
        _accessor = src._accessor;
        _staticTyping = src._staticTyping;
        _forceTypeInformation = forceTypeInfo;
        _ignoredProperties = src._ignoredProperties;
        _emptyCheckDisabled = emptyCheckDisabled;
        _keySerializer = src._keySerializer;
        _cyclicValueType = src._cyclicValueType;
    }

    /**
     * @since 3.4
     */
    protected JsonValueSerializer(JsonValueSerializer src, boolean keySerializer,
            boolean cyclicValueType)
    {
        super(src, src._property, src._valueTypeSerializer, src._valueSerializer);
        _valueType = src._valueType;
        _accessor = src._accessor;
        _staticTyping = src._staticTyping;
        _forceTypeInformation = src._forceTypeInformation;
        _ignoredProperties = src._ignoredProperties;
        _emptyCheckDisabled = src._emptyCheckDisabled;
        _keySerializer = keySerializer;
        _cyclicValueType = cyclicValueType;
    }

    public static JsonValueSerializer construct(SerializationConfig config,
            JavaType nominalType,
            JavaType valueType, boolean staticTyping,
            TypeSerializer vts, ValueSerializer<?> ser,
            AnnotatedMember accessor)
    {
        JsonIgnoreProperties.Value ignorals = config.getAnnotationIntrospector()
            .findPropertyIgnoralByName(config, accessor);
        final Set<String> ignoredProperties = ignorals.findIgnoredForSerialization();
        ser = _withIgnoreProperties(ser, ignoredProperties);
        return new JsonValueSerializer(nominalType, valueType, staticTyping,
                vts, ser, accessor, ignoredProperties);
    }

    /**
     * Factory method for constructing key serializer: {@code keySer} being key
     * serializer for the {@code @JsonValue} value type.
     *
     * @since 3.4
     */
    public static JsonValueSerializer constructForKey(SerializationConfig config,
            JavaType nominalType, JavaType valueType,
            ValueSerializer<?> keySer, AnnotatedMember accessor)
    {
        return new JsonValueSerializer(construct(config, nominalType, valueType,
                false, null, keySer, accessor), true, false);
    }

    public JsonValueSerializer withResolved(BeanProperty property,
            TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo)
    {
        if ((_property == property)
                && (_valueTypeSerializer == vts) && (_valueSerializer == ser)
                && (forceTypeInfo == _forceTypeInformation)) {
            return this;
        }
        return new JsonValueSerializer(this, property, vts, ser, forceTypeInfo);
    }

    /**
     * Mutant factory method for constructing instance with given setting for
     * {@link #_emptyCheckDisabled}.
     *
     * @since 3.3
     */
    public JsonValueSerializer withEmptyCheckDisabled(boolean state)
    {
        if (state == _emptyCheckDisabled) {
            return this;
        }
        return new JsonValueSerializer(this, _property, _valueTypeSerializer,
                _valueSerializer, _forceTypeInformation, state);
    }

    /**
     * Mutant factory method for constructing instance marked as having cyclic
     * value type (see {@link #_cyclicValueType}).
     * Called by {@link #createContextual} when the value type is found to lead
     * back to this serializer, before {@link #withResolved} and
     * {@link #withEmptyCheckDisabled}.
     *<p>
     * NOTE: sub-classes MUST override this method (in addition to
     * {@link #withResolved} and {@link #withEmptyCheckDisabled}) to retain their
     * type: default implementation constructs plain {@link JsonValueSerializer}.
     * {@link #createContextual} reports instance of any other class than that
     * of the serializer itself as bad definition (failing with
     * {@link tools.jackson.databind.exc.InvalidDefinitionException}).
     * This includes cases where cycle goes through a regular POJO property
     * (handled without this method before 3.4).
     *
     * @since 3.4
     */
    public JsonValueSerializer withCyclicValueType()
    {
        if (_cyclicValueType) {
            return this;
        }
        return new JsonValueSerializer(this, _keySerializer, true);
    }

    /*
    /**********************************************************
    /* Overrides
    /**********************************************************
     */

    @Override // since 2.12
    public boolean isEmpty(SerializationContext ctxt, Object bean)
    {
        // 31-Oct-2020, tatu: Should perhaps catch access issue here... ?
        Object referenced = _accessor.getValue(bean);
        if (referenced == null) {
            return true;
        }
        // [databind#5380]: inclusion configured for value type does not exclude empty values
        if (_emptyCheckDisabled) {
            return false;
        }
        ValueSerializer<Object> ser = _valueSerializer;
        if (ser == null) {
            ser = _findSerializer(ctxt, referenced);
        }
        return ser.isEmpty(ctxt, referenced);
    }

    /*
    /**********************************************************************
    /* Post-processing
    /**********************************************************************
     */

    /**
     * We can try to find the actual serializer for value, if we can
     * statically figure out what the result type must be.
     */
    @Override
    public ValueSerializer<?> createContextual(SerializationContext ctxt,
            BeanProperty property)
    {
        TypeSerializer vts = _valueTypeSerializer;
        if (vts != null) {
            vts = vts.forProperty(ctxt, property);
        }
        // [databind#5380]: may need to honor inclusion configured for value type
        final boolean emptyCheckDisabled = _isEmptyCheckDisabled(ctxt, property);
        // [databind#4762]: contextualize the value serializer with a property that
        //   wraps the enclosing one ([databind#6519]) but adds configuration of the
        //   `@JsonValue` accessor (notably `@JsonInclude`/`@JsonFormat`) underneath it,
        //   so enclosing property still takes precedence ([databind#2822]).
        //   See `JsonValueProperty` for details.
        // [databind#6517]: applies to explicitly configured value serializer as well;
        //   but not to key serializers, which get the enclosing property as is
        final BeanProperty valueProp = _keySerializer ? property : _accessorProperty(property);
        ValueSerializer<?> ser = _valueSerializer;
        if (ser == null) {
            // Can only assign serializer statically if the declared type is final:
            // if not, we don't really know the actual type until we get the instance.

            // 10-Mar-2010, tatu: Except if static typing is to be used
            // [databind#6537]: ... unless value type is known to be cyclic
            if (!_cyclicValueType
                    && (_staticTyping || ctxt.isEnabled(MapperFeature.USE_STATIC_TYPING)
                            || _valueType.isFinal())) {
                // false -> no need to cache
                /* 10-Mar-2010, tatu: Ideally we would actually separate out type
                 *   serializer from value serializer; but, alas, there's no access
                 *   to serializer factory at this point...
                 */
                // [databind#6537]: type-level cycle (via final or statically typed
                //   value type): leave for dynamic resolution at serialization time
                //   (marked so that re-contextualization will not try again)
                // I _think_ this can be considered a primary property...
                ser = ctxt.resolveEagerly(_valueType,
                        () -> ctxt.findPrimaryPropertySerializer(_valueType, valueProp));
                if (ser == null) {
                    // (no forcing of type information: only for "natural" types
                    // which cannot be cyclic)
                    final JsonValueSerializer cyclic = withCyclicValueType();
                    // must not silently replace sub-class with (one of) its base class(es)
                    if (cyclic.getClass() != getClass()) {
                        return ctxt.reportBadDefinition(handledType(),
                                "Sub-class %s (of class %s) must override method 'withCyclicValueType' (to support cyclic value type %s)"
                                .formatted(getClass().getName(), JsonValueSerializer.class.getName(),
                                        ClassUtil.getTypeDescription(_valueType)));
                    }
                    return cyclic
                            .withResolved(valueProp, vts, null, false)
                            .withEmptyCheckDisabled(emptyCheckDisabled);
                }
                ser = _withIgnoreProperties(ser, _ignoredProperties);
                /* 09-Dec-2010, tatu: Turns out we must add special handling for
                 *   cases where "native" (aka "natural") type is being serialized,
                 *   using standard serializer
                 */
                boolean forceTypeInformation = isNaturalTypeWithStdHandling(_valueType.getRawClass(), ser);
                return withResolved(valueProp, vts, ser, forceTypeInformation)
                        .withEmptyCheckDisabled(emptyCheckDisabled);
            }
            // [databind#2822]: better hold on to "property", regardless. For the non-final
            //   value type the serializer is resolved dynamically at write time via
            //   `_property` in `StdDynamicSerializer#_findAndAddDynamic`.
            return withResolved(valueProp, vts, ser, _forceTypeInformation)
                    .withEmptyCheckDisabled(emptyCheckDisabled);
        }
        // 05-Sep-2013, tatu: I _think_ this can be considered a primary property...
        ser = ctxt.handlePrimaryContextualization(ser, valueProp);
        return withResolved(valueProp, vts, ser, _forceTypeInformation)
                .withEmptyCheckDisabled(emptyCheckDisabled);
    }

    /**
     * Helper method for determining whether "empty" values must not be suppressed
     * because value inclusion configured for the {@code @JsonValue} value (via
     * annotation on accessor, or {@code ConfigOverride.getIncludeAsProperty()} of
     * value type) does not exclude them, and nothing more specific is configured
     * for the property: that is, neither an annotation on property, nor override for
     * declared property type.
     * See [databind#5380].
     *
     * @since 3.3
     */
    protected boolean _isEmptyCheckDisabled(SerializationContext ctxt, BeanProperty property)
    {
        // Only for actual bean properties declared with exactly this type: not root
        // values, nested `@JsonValue` values (see `JsonValueProperty`) nor content
        // of container (or `Object`-typed) properties
        if (!(property instanceof BeanPropertyWriter)
                || !property.getType().hasRawClass(handledType())) {
            return false;
        }
        final SerializationConfig config = ctxt.getConfig();
        // Value inclusion from annotation on `@JsonValue` accessor ([databind#4762]),
        // if any; otherwise from config override for the value type
        JsonInclude.Value v = _findInclusion(config, _accessor);
        if (!_hasValueInclusion(v)) {
            v = config.getConfigOverride(_valueType.getRawClass()).getIncludeAsProperty();
        }
        final JsonInclude.Include incl = (v == null) ? null : v.getValueInclusion();
        if ((incl != JsonInclude.Include.ALWAYS) && (incl != JsonInclude.Include.NON_NULL)
                // "absent" means "empty" for reference types
                && ((incl != JsonInclude.Include.NON_ABSENT) || _valueType.isReferenceType())) {
            return false;
        }
        // Note: both "include as property" and "include" overrides of declared type
        // are used for property inclusion (see `PropertyBuilder.buildWriter()`)
        final ConfigOverride declOverride = config.getConfigOverride(property.getType().getRawClass());
        return !_hasValueInclusion(_findInclusion(config, property.getMember()))
                && !_hasValueInclusion(declOverride.getIncludeAsProperty())
                && !_hasValueInclusion(declOverride.getInclude());
    }

    private static JsonInclude.Value _findInclusion(SerializationConfig config,
            AnnotatedMember member) {
        return (member == null) ? null
                : config.getAnnotationIntrospector().findPropertyInclusion(config, member);
    }

    private static boolean _hasValueInclusion(JsonInclude.Value v) {
        return (v != null) && (v.getValueInclusion() != JsonInclude.Include.USE_DEFAULTS);
    }

    /**
     * Constructs a {@link BeanProperty} used to contextualize the value serializer:
     * a {@link JsonValueProperty} that wraps the enclosing property ([databind#6519]),
     * if any, with configuration declared on the {@code @JsonValue} accessor itself
     * (e.g. {@code @JsonInclude}) layered underneath ([databind#4762]), so that
     * configuration of the enclosing property (e.g. {@code @JsonFormat}) continues
     * to take precedence ([databind#2822]).
     */
    protected BeanProperty _accessorProperty(BeanProperty property)
    {
        // Defensive: `_accessor` is always non-null in practice (set by constructors).
        // If it somehow were null we cannot build an accessor-backed property, so fall
        // back to the enclosing `property` unchanged (i.e. pre-[databind#4762] behavior).
        if (_accessor == null) {
            return property;
        }
        // [databind#6537]: with cyclic types may get property that already wraps
        //   this accessor: if so, must not wrap again (nothing to add; and nesting
        //   would grow along with nesting of values)
        for (BeanProperty p = property; p instanceof JsonValueProperty jvp; p = jvp._enclosing) {
            if (_accessor.equals(jvp._accessorProp.getMember())) {
                return property;
            }
        }
        PropertyName name = (property == null)
                ? PropertyName.construct(_accessor.getName()) : property.getFullName();
        PropertyName wrapperName = (property == null) ? null : property.getWrapperName();
        PropertyMetadata metadata = (property == null)
                ? PropertyMetadata.STD_REQUIRED_OR_OPTIONAL : property.getMetadata();
        return new JsonValueProperty(property, name, _valueType, wrapperName, _accessor, metadata);
    }

    /**
     * {@link BeanProperty} used when contextualizing the value serializer for a
     * {@code @JsonValue} accessor. It wraps the enclosing property, if any, so that
     * name, type and metadata come from the enclosing property, as they did before
     * [databind#4762] (see [databind#6519]). Format, inclusion and annotations
     * declared on the accessor are added underneath those of the enclosing property,
     * so that the accessor's annotations are honored ([databind#4762], [databind#3119])
     * but the enclosing property's configuration still wins ([databind#2822]).
     * For this, {@link #getMember()} returns the enclosing member with annotations
     * of the accessor added: precedence is per annotation type, except for
     * {@code @JsonSerialize} which is merged attribute by attribute.
     * At root level (no enclosing property) it is backed by the accessor.
     */
    protected static class JsonValueProperty extends BeanProperty.Delegating
    {
        /**
         * Enclosing property, if any; {@code null} for root values.
         */
        protected final BeanProperty _enclosing;

        /**
         * Property backed by the {@code @JsonValue} accessor, used for finding
         * format and inclusion declared on the accessor.
         *
         * @since 3.4
         */
        protected final BeanProperty _accessorProp;

        /**
         * Member returned by {@link #getMember()}: enclosing member with annotations
         * of the accessor merged in (enclosing ones having precedence), or just one
         * of them if the other is missing.
         *
         * @since 3.4
         */
        protected final AnnotatedMember _member;

        public JsonValueProperty(BeanProperty enclosing, PropertyName name,
                JavaType type, PropertyName wrapperName,
                AnnotatedMember accessor, PropertyMetadata metadata) {
            this(enclosing, new BeanProperty.Std(name, type, wrapperName, accessor, metadata));
        }

        /**
         * @since 3.4
         */
        public JsonValueProperty(BeanProperty enclosing, BeanProperty accessorProp) {
            super((enclosing == null) ? accessorProp : enclosing);
            _enclosing = enclosing;
            _accessorProp = accessorProp;
            _member = _mergeMembers((enclosing == null) ? null : enclosing.getMember(),
                    accessorProp.getMember());
        }

        private static AnnotatedMember _mergeMembers(AnnotatedMember enclosing,
                AnnotatedMember accessor)
        {
            if (enclosing == null) {
                return accessor;
            } else if (accessor == null) {
                return enclosing;
            }
            // Only merge into fields and methods: `withAnnotations()` of these creates
            // a new instance; for others it either modifies shared state (parameters)
            // or ignores annotations (virtual members). For those, use the accessor
            // (same as before [databind#6519])
            if (!(enclosing instanceof AnnotatedField)
                    && !(enclosing instanceof AnnotatedMethod)) {
                return accessor;
            }
            AnnotationMap merged = AnnotationMap.merge(
                    AnnotationMap.of(enclosing.annotations().toList()),
                    AnnotationMap.of(accessor.annotations().toList()));
            // `@JsonSerialize` needs merging by attribute: otherwise, for example,
            // `typing` on enclosing property would hide `contentUsing` of accessor
            final JsonSerialize enclSer = enclosing.getAnnotation(JsonSerialize.class);
            final JsonSerialize accSer = accessor.getAnnotation(JsonSerialize.class);
            if ((enclSer != null) && (accSer != null)) {
                merged = AnnotationMap.merge(AnnotationMap.of(JsonSerialize.class,
                        new MergedJsonSerialize(enclSer, accSer)), merged);
            }
            return (AnnotatedMember) enclosing.withAnnotations(merged);
        }

        @Override
        public AnnotatedMember getMember() {
            return _member;
        }

        @Override
        public JsonFormat.Value findPropertyFormat(MapperConfig<?> config, Class<?> baseType) {
            JsonFormat.Value v = _accessorProp.findPropertyFormat(config, baseType);
            if (_enclosing != null) {
                v = v.withOverrides(_enclosing.findPropertyFormat(config, baseType));
            }
            return v;
        }

        @Override
        public JsonInclude.Value findPropertyInclusion(MapperConfig<?> config, Class<?> baseType) {
            JsonInclude.Value v = _accessorProp.findPropertyInclusion(config, baseType);
            if (_enclosing != null) {
                v = v.withOverrides(_enclosing.findPropertyInclusion(config, baseType));
            }
            return v;
        }

        @Override
        public <A extends Annotation> A getAnnotation(Class<A> acls) {
            A a = (_enclosing == null) ? null : _enclosing.getAnnotation(acls);
            return (a != null) ? a : _accessorProp.getAnnotation(acls);
        }
    }

    /**
     * {@link JsonSerialize} that combines one on enclosing property ("primary")
     * with one on {@code @JsonValue} accessor ("secondary"): each attribute comes
     * from primary unless it has the default value, in which case it comes from
     * secondary. See [databind#6519].
     */
    @SuppressWarnings("rawtypes")
    private static final class MergedJsonSerialize implements JsonSerialize
    {
        private final JsonSerialize _primary, _secondary;

        MergedJsonSerialize(JsonSerialize primary, JsonSerialize secondary) {
            _primary = primary;
            _secondary = secondary;
        }

        @Override
        public Class<? extends Annotation> annotationType() { return JsonSerialize.class; }

        @Override
        public Class<? extends ValueSerializer> using() {
            return _pick(_primary.using(), _secondary.using(), ValueSerializer.None.class);
        }

        @Override
        public Class<? extends ValueSerializer> contentUsing() {
            return _pick(_primary.contentUsing(), _secondary.contentUsing(), ValueSerializer.None.class);
        }

        @Override
        public Class<? extends ValueSerializer> keyUsing() {
            return _pick(_primary.keyUsing(), _secondary.keyUsing(), ValueSerializer.None.class);
        }

        @Override
        public Class<? extends ValueSerializer> nullsUsing() {
            return _pick(_primary.nullsUsing(), _secondary.nullsUsing(), ValueSerializer.None.class);
        }

        @Override
        public Class<?> as() {
            return _pick(_primary.as(), _secondary.as(), Void.class);
        }

        @Override
        public Class<?> keyAs() {
            return _pick(_primary.keyAs(), _secondary.keyAs(), Void.class);
        }

        @Override
        public Class<?> contentAs() {
            return _pick(_primary.contentAs(), _secondary.contentAs(), Void.class);
        }

        @Override
        public Typing typing() {
            return _pick(_primary.typing(), _secondary.typing(), Typing.DEFAULT_TYPING);
        }

        @Override
        public Class<? extends Converter> converter() {
            return _pick(_primary.converter(), _secondary.converter(), Converter.None.class);
        }

        @Override
        public Class<? extends Converter> contentConverter() {
            return _pick(_primary.contentConverter(), _secondary.contentConverter(),
                    Converter.None.class);
        }

        private static <T> T _pick(T primary, T secondary, Object defaultValue) {
            return (primary == defaultValue) ? secondary : primary;
        }

        // Not used for real, ever, so:
        @Override
        public boolean equals(Object o) {
            return (o == this);
        }

        // Not used for real, ever, so:
        @Override
        public int hashCode() {
            return Objects.hash(_primary, _secondary);
        }
    }

    /*
    /**********************************************************************
    /* Actual serialization
    /**********************************************************************
     */

    @Override
    public void serialize(final Object bean, final JsonGenerator gen,
            final SerializationContext ctxt)
        throws JacksonException
    {
        Object value;
        try {
            value = _accessor.getValue(bean);
        } catch (Exception e) {
            wrapAndThrow(ctxt, e, bean, _accessor.getName() + "()");
            return; // never gets here
        }
        if (value == null) {
            ctxt.defaultSerializeNullValue(gen);
            return;
        }
        ValueSerializer<Object> ser = _valueSerializer;
        if (ser == null) {
            ser = _findSerializer(ctxt, value);
        }
        // [databind#6206]: simple check for direct cycle through accessor
        if ((value == bean) && _checkSelfReference(ctxt, bean, ser)) {
            ctxt.defaultSerializeNullValue(gen);
            return;
        }
        try {
            if (_valueTypeSerializer != null) {
                ser.serializeWithType(value, gen, ctxt, _valueTypeSerializer);
            } else {
                ser.serialize(value, gen, ctxt);
            }
        } catch (StackOverflowError e) {
            // 09-Sep-2026, pjfanning: [databind#6206] Accessor value may lead back to
            //   a value serialized the same way, and such a cycle writes no structural
            //   tokens -- so `StreamWriteConstraints` nesting limit never trips.
            throw DatabindException.from(gen, "Infinite recursion (StackOverflowError)", e)
                .prependPath(bean, _accessor.getName() + "()");
        }
    }

    protected ValueSerializer<Object> _findSerializer(SerializationContext ctxt, Object value) {
        // [databind#6537]: with cyclic value type, serializer for declared type could
        //   not be resolved during contextualization: do the same lookup here, lazily
        if (_cyclicValueType) {
            final Class<?> rawType = _valueType.getRawClass();
            ValueSerializer<Object> ser = _dynamicValueSerializers.serializerFor(rawType);
            if (ser == null) {
                ser = _applyIgnoredProperties(
                        ctxt.findPrimaryPropertySerializer(_valueType, _property));
                _dynamicValueSerializers = _dynamicValueSerializers.newWith(rawType, ser);
            }
            return ser;
        }
        // [databind#6392]: must check for already resolved serializer first
        return _findCachedOrAddDynamic(ctxt, _valueType, value.getClass(), _ignoredPropertiesTransformer);
    }

    /**
     * Internal helper that configures the provided {@code ser} to ignore properties specified by {@link JsonIgnoreProperties}.
     *
     * @param ser  Serializer to be configured
     * @param ignoredProperties Properties to ignore, if any
     *
     * @return Configured serializer with specified properties ignored
     */
    @SuppressWarnings("unchecked")
    protected static ValueSerializer<Object> _withIgnoreProperties(ValueSerializer<?> ser,
            Set<String> ignoredProperties)
    {
        if (ser != null) {
            if (!ignoredProperties.isEmpty()) {
                ser = ser.withIgnoredProperties(ignoredProperties);
            }
        }
        return (ValueSerializer<Object>) ser;
    }

    private ValueSerializer<Object> _applyIgnoredProperties(ValueSerializer<Object> ser) {
        return _withIgnoreProperties(ser, _ignoredProperties);
    }

    @Override
    public void serializeWithType(Object bean, JsonGenerator gen, SerializationContext ctxt,
            TypeSerializer typeSer0) throws JacksonException
    {
        // Regardless of other parts, first need to find value to serialize:
        Object value;
        try {
            value = _accessor.getValue(bean);
        } catch (Exception e) {
            wrapAndThrow(ctxt, e, bean, _accessor.getName() + "()");
            return; // never gets here
        }
        // and if we got null, can also just write it directly
        if (value == null) {
            // [databind#3547]: With `EXTERNAL_PROPERTY` inclusion the type id lives on
            // the parent object, so even if the `@JsonValue` accessor returns null we
            // must still emit the type id (derived from the non-null bean) so the parent
            // writes its external "type" property.
            //
            // Scoped to EXTERNAL_PROPERTY only: the parent has already committed to a
            // sibling "type" field, so dropping it leaves the container in a
            // schema-inconsistent state. Wrapper modes (WRAPPER_ARRAY / WRAPPER_OBJECT)
            // have the same roundtrip gap in principle, but changing those would alter
            // the JSON wire format for null values (bare `null` vs. `["id",null]`) and
            // risk regressing callers relying on the current output.
            if (typeSer0.getTypeInclusion() == As.EXTERNAL_PROPERTY) {
                WritableTypeId typeIdDef = typeSer0.writeTypePrefix(gen, ctxt,
                        typeSer0.typeId(bean, JsonToken.VALUE_NULL));
                ctxt.defaultSerializeNullValue(gen);
                typeSer0.writeTypeSuffix(gen, ctxt, typeIdDef);
                return;
            }
            ctxt.defaultSerializeNullValue(gen);
            return;
        }
        ValueSerializer<Object> ser = _valueSerializer;
        if (ser == null) {
            // [databind#6392]: same lookup as `serialize()`, as cache is shared
            ser = _findSerializer(ctxt, value);
        }
        // [databind#6206]: simple check for direct cycle through accessor
        //   (if written as null, no type id, same as with actual null value above)
        if ((value == bean) && _checkSelfReference(ctxt, bean, ser)) {
            ctxt.defaultSerializeNullValue(gen);
            return;
        }

        // 16-Apr-2018, tatu: This is interesting piece of vestigal code but...
        //    I guess it is still needed, too.

        // 09-Dec-2010, tatu: To work around natural type's refusal to add type info, we do
        //    this (note: type is for the wrapper type, not enclosed value!)
        // [databind#6535]: Let dynamic delegates write the type property for
        // object-shaped values.
        if (_forceTypeInformation && (_valueSerializer != null
                || isNaturalTypeWithStdHandling(value.getClass(), ser))) {
            // Confusing? Type id is for POJO and NOT for value returned by JsonValue accessor...
            WritableTypeId typeIdDef = typeSer0.writeTypePrefix(gen, ctxt,
                    typeSer0.typeId(bean, JsonToken.VALUE_STRING));
            try {
                ser.serialize(value, gen, ctxt);
            } catch (StackOverflowError e) {
                // [databind#6206]: see `serialize()`
                throw DatabindException.from(gen, "Infinite recursion (StackOverflowError)", e)
                    .prependPath(bean, _accessor.getName() + "()");
            }
            typeSer0.writeTypeSuffix(gen, ctxt, typeIdDef);
            return;
        }

        // 28-Sep-2016, tatu: As per [databind#1385], we do need to do some juggling
        //    to use different Object for type id (logical type) and actual serialization
        //    (delegate type).

        // 16-Apr-2018, tatu: What seems suspicious is that we do not use `_valueTypeSerializer`
        //    for anything but... it appears to work wrt existing tests, and alternative
        //    is not very clear. So most likely it'll fail at some point and require
        //    full investigation. But not today.
        TypeSerializerRerouter rr = new TypeSerializerRerouter(typeSer0, bean);
        try {
            ser.serializeWithType(value, gen, ctxt, rr);
        } catch (StackOverflowError e) {
            // [databind#6206]: see `serialize()`
            throw DatabindException.from(gen, "Infinite recursion (StackOverflowError)", e)
                .prependPath(bean, _accessor.getName() + "()");
        }
    }

    /**
     * Method called when {@code @JsonValue} accessor returned the POJO itself:
     * that is a direct (immediate) cycle, and unlike deeper cycles it can be
     * detected before recursing (and running out of stack).
     *<p>
     * Only reported as a problem if the value would be serialized by another
     * {@code @JsonValue} based serializer that uses the same accessor: custom
     * serializers (and Object Id handling) may well handle self-reference just fine,
     * and a different accessor (as with static typing, for a supertype) may not
     * lead back here at all -- and if it does, recursion is caught as
     * {@link StackOverflowError} as with longer cycles.
     *<p>
     * If {@link SerializationFeature#FAIL_ON_SELF_REFERENCES} is disabled but
     * {@link SerializationFeature#WRITE_SELF_REFERENCES_AS_NULL} enabled,
     * self-reference is to be written as {@code null} instead.
     *
     * @return {@code true} if self-reference is to be written as {@code null};
     *    {@code false} if value is to be serialized normally
     *
     * @since 3.1.8
     */
    protected boolean _checkSelfReference(SerializationContext ctxt, Object bean,
            ValueSerializer<?> ser)
    {
        if ((ser instanceof JsonValueSerializer)
                && _accessor.getMember().equals(((JsonValueSerializer) ser)._accessor.getMember())
                && !ser.usesObjectId()) {
            if (ctxt.isEnabled(SerializationFeature.FAIL_ON_SELF_REFERENCES)) {
                ctxt.reportBadDefinition(bean.getClass(), String.format(
                        "Direct self-reference leading to cycle (through `@JsonValue` accessor `%s()`)",
                        _accessor.getName()));
            }
            return ctxt.isEnabled(SerializationFeature.WRITE_SELF_REFERENCES_AS_NULL);
        }
        return false;
    }

    @Override
    public void acceptJsonFormatVisitor(JsonFormatVisitorWrapper visitor, JavaType typeHint)
    {
        /* 27-Apr-2015, tatu: First things first; for JSON Schema introspection,
         *    Enum types that use `@JsonValue` are special (but NOT necessarily
         *    anything else that RETURNS an enum!)
         *    So we will need to add special
         *    handling here (see https://github.com/FasterXML/jackson-module-jsonSchema/issues/57
         *    for details).
         *
         *    Note that meaning of JsonValue, then, is very different for Enums. Sigh.
         */
        final JavaType type = _accessor.getType();
        Class<?> declaring = _accessor.getDeclaringClass();
        if ((declaring != null) && ClassUtil.isEnumType(declaring)) {
            if (_acceptJsonFormatVisitorForEnum(visitor, typeHint, declaring)) {
                return;
            }
        }
        ValueSerializer<Object> ser = _valueSerializer;
        if (ser == null) {
            ser = visitor.getContext().findPrimaryPropertySerializer(type, _property);
            if (ser == null) { // can this ever occur?
                visitor.expectAnyFormat(typeHint);
                return;
            }
        }
        ser.acceptJsonFormatVisitor(visitor, type);
    }

    /**
     * Overridable helper method used for special case handling of schema information for
     * Enums.
     *
     * @return True if method handled callbacks; false if not; in latter case caller will
     *   send default callbacks
     */
    protected boolean _acceptJsonFormatVisitorForEnum(JsonFormatVisitorWrapper visitor,
            JavaType typeHint, Class<?> enumType)
    {
        // Copied from EnumSerializer#acceptJsonFormatVisitor
        JsonStringFormatVisitor stringVisitor = visitor.expectStringFormat(typeHint);
        if (stringVisitor != null) {
            Set<String> enums = new LinkedHashSet<String>();
            for (Object en : enumType.getEnumConstants()) {
                try {
                    // 21-Apr-2016, tatu: This is convoluted to the max, but essentially we
                    //   call `@JsonValue`-annotated accessor method on all Enum members,
                    //   so it all "works out". To some degree.
                    enums.add(String.valueOf(_accessor.getValue(en)));
                } catch (Exception e) {
                    Throwable t = e;
                    while (t instanceof InvocationTargetException && t.getCause() != null) {
                        t = t.getCause();
                    }
                    ClassUtil.throwIfError(t);
                    throw DatabindException.wrapWithPath(visitor.getContext(), t,
                            new JacksonException.Reference(en, _accessor.getName() + "()"));
                }
            }
            stringVisitor.enumTypes(enums);
        }
        return true;
    }

    protected boolean isNaturalTypeWithStdHandling(Class<?> rawType, ValueSerializer<?> ser)
    {
        // First: do we have a natural type being handled?
        if (rawType.isPrimitive()) {
            if (rawType != Integer.TYPE && rawType != Boolean.TYPE && rawType != Double.TYPE) {
                return false;
            }
        } else {
            if (rawType != String.class &&
                    rawType != Integer.class && rawType != Boolean.class && rawType != Double.class) {
                return false;
            }
        }
        return isDefaultSerializer(ser);
    }

    /*
    /**********************************************************************
    /* Helper class(es)
    /**********************************************************************
     */

    /**
     * Silly little wrapper class we need to re-route type serialization so that we can
     * override Object to use for type id (logical type) even when asking serialization
     * of something else (delegate type)
     */
    static class TypeSerializerRerouter
        extends TypeSerializer
    {
        protected final TypeSerializer _typeSerializer;
        protected final Object _forObject;

        public TypeSerializerRerouter(TypeSerializer ts, Object ob) {
            _typeSerializer = ts;
            _forObject = ob;
        }

        @Override
        public TypeSerializer forProperty(SerializationContext ctxt,
                BeanProperty prop) { // should never get called
            throw new UnsupportedOperationException();
        }

        @Override
        public As getTypeInclusion() {
            return _typeSerializer.getTypeInclusion();
        }

        @Override
        public String getPropertyName() {
            return _typeSerializer.getPropertyName();
        }

        @Override
        public TypeIdResolver getTypeIdResolver() {
            return _typeSerializer.getTypeIdResolver();
        }

        @Override
        public boolean requiresTypeIdForNaturalScalars() {
            return true;
        }

        @Override
        public WritableTypeId writeTypePrefix(JsonGenerator g, SerializationContext ctxt,
                WritableTypeId typeId) throws JacksonException
        {
            // 28-Jun-2017, tatu: Important! Need to "override" value
            typeId.forValue = _forObject;
            // [databind#6535]: and also remove explicit type some serializers specify
            // (like `ZoneId` for its sub-types), as that is for delegate, not for POJO
            typeId.forValueType = null;
            return _typeSerializer.writeTypePrefix(g, ctxt, typeId);
        }

        @Override
        public WritableTypeId writeTypeSuffix(JsonGenerator g, SerializationContext ctxt,
                WritableTypeId typeId) throws JacksonException
        {
            // NOTE: already overwrote value object so:
            return _typeSerializer.writeTypeSuffix(g, ctxt, typeId);
        }
    }
}
