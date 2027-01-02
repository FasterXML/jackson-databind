package tools.jackson.databind.ser.jdk;

import java.util.*;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.core.*;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.introspect.AnnotatedMember;
import tools.jackson.databind.jsonFormatVisitors.JsonFormatVisitorWrapper;
import tools.jackson.databind.jsonFormatVisitors.JsonMapFormatVisitor;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.PropertyFilter;
import tools.jackson.databind.ser.impl.ContentInclusion;
import tools.jackson.databind.ser.std.StdContainerSerializer;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.util.IgnorePropertiesUtil;
import tools.jackson.databind.util.TokenBuffer;

/**
 * Standard serializer implementation for serializing {link java.util.Map} types.
 *<p>
 * Note: about the only configurable setting currently is ability to filter out
 * entries with specified names.
 */
@JacksonStdImpl
public class MapSerializer
    extends StdContainerSerializer<Map<?,?>>
{
    protected final static JavaType UNSPECIFIED_TYPE = TypeFactory.unknownType();

    public final static Object MARKER_FOR_EMPTY = JsonInclude.Include.NON_EMPTY;

    /*
    /**********************************************************************
    /* Basic information about referring property, type
    /**********************************************************************
     */

    /**
     * Whether static types should be used for serialization of values
     * or not (if not, dynamic runtime type is used)
     */
    protected final boolean _valueTypeIsStatic;

    /**
     * Declared type of keys
     */
    protected final JavaType _keyType;

    /**
     * Declared type of contained values
     */
    protected final JavaType _valueType;

    /*
    /**********************************************************************
    /* Serializers used
    /**********************************************************************
     */

    /**
     * Key serializer to use, if it can be statically determined
     */
    protected ValueSerializer<Object> _keySerializer;

    /**
     * Value serializer to use, if it can be statically determined
     */
    protected ValueSerializer<Object> _valueSerializer;

    /**
     * Type identifier serializer used for values, if any.
     */
    protected final TypeSerializer _valueTypeSerializer;

    /*
    /**********************************************************************
    /* Config settings, filtering
    /**********************************************************************
     */

    /**
     * Set of entries to omit during serialization, if any
     */
    protected final Set<String> _ignoredEntries;

    /**
     * Set of entries to include during serialization, if null, it is ignored, empty will include nothing.
     *
     * @since 2.12
     */
    protected final Set<String> _includedEntries;

    /**
     * Id of the property filter to use, if any; null if none.
     */
    protected final Object _filterId;

    /**
     * Value that indicates suppression mechanism to use for <b>values contained</b>;
     * either "filter" (of which <code>equals()</code> is called), or marker
     * value of {@link #MARKER_FOR_EMPTY}, or null to indicate no filtering for
     * non-null values.
     * Note that inclusion value for Map instance itself is handled by caller (POJO
     * property that refers to the Map value).
     */
    protected final Object _suppressableValue;

    /**
     * Flag that indicates what to do with `null` values, distinct from
     * handling of {@link #_suppressableValue}
     */
    protected final boolean _suppressNulls;

    /**
     * Helper object used for name-based filtering
     *
     * @since 2.12
     */
    protected final IgnorePropertiesUtil.Checker _inclusionChecker;

    /*
    /**********************************************************************
    /* Config settings, other
    /**********************************************************************
     */

    /**
     * Flag set if output is forced to be sorted by keys (usually due
     * to annotation).
     */
    protected final boolean _sortKeys;

    /*
    /**********************************************************************
    /* Life-cycle
    /**********************************************************************
     */

    @SuppressWarnings("unchecked")
    protected MapSerializer(Set<String> ignoredEntries, Set<String> includedEntries,
            JavaType keyType, JavaType valueType, boolean valueTypeIsStatic,
            TypeSerializer vts,
            ValueSerializer<?> keySerializer, ValueSerializer<?> valueSerializer)
    {
        super(Map.class);
        _ignoredEntries = ((ignoredEntries == null) || ignoredEntries.isEmpty())
                ? null : ignoredEntries;
        _includedEntries = includedEntries;
        _keyType = keyType;
        _valueType = valueType;
        _valueTypeIsStatic = valueTypeIsStatic;
        _valueTypeSerializer = vts;
        _keySerializer = (ValueSerializer<Object>) keySerializer;
        _valueSerializer = (ValueSerializer<Object>) valueSerializer;
        _filterId = null;
        _sortKeys = false;
        _suppressableValue = null;
        _suppressNulls = false;

        _inclusionChecker = IgnorePropertiesUtil.buildCheckerIfNeeded(_ignoredEntries, _includedEntries);
    }

    @SuppressWarnings("unchecked")
    protected MapSerializer(MapSerializer src, BeanProperty property,
            ValueSerializer<?> keySerializer, ValueSerializer<?> valueSerializer,
            Set<String> ignoredEntries, Set<String> includedEntries)
    {
        super(src, property);
        _ignoredEntries = ((ignoredEntries == null) || ignoredEntries.isEmpty())
                ? null : ignoredEntries;
        _includedEntries = includedEntries;
        _keyType = src._keyType;
        _valueType = src._valueType;
        _valueTypeIsStatic = src._valueTypeIsStatic;
        _valueTypeSerializer = src._valueTypeSerializer;
        _keySerializer = (ValueSerializer<Object>) keySerializer;
        _valueSerializer = (ValueSerializer<Object>) valueSerializer;
        _filterId = src._filterId;
        _sortKeys = src._sortKeys;
        _suppressableValue = src._suppressableValue;
        _suppressNulls = src._suppressNulls;

        _inclusionChecker = IgnorePropertiesUtil.buildCheckerIfNeeded(_ignoredEntries, _includedEntries);
    }

    protected MapSerializer(MapSerializer src,
            TypeSerializer vts, Object suppressableValue, boolean suppressNulls)
    {
        super(src);
        _ignoredEntries = src._ignoredEntries;
        _includedEntries = src._includedEntries;
        _keyType = src._keyType;
        _valueType = src._valueType;
        _valueTypeIsStatic = src._valueTypeIsStatic;
        _valueTypeSerializer = vts;
        _keySerializer = src._keySerializer;
        _valueSerializer = src._valueSerializer;
        _filterId = src._filterId;
        _sortKeys = src._sortKeys;
        _suppressableValue = suppressableValue;
        _suppressNulls = suppressNulls;

        _inclusionChecker = src._inclusionChecker;
    }

    protected MapSerializer(MapSerializer src, Object filterId, boolean sortKeys)
    {
        super(src);
        _ignoredEntries = src._ignoredEntries;
        _includedEntries = src._includedEntries;
        _keyType = src._keyType;
        _valueType = src._valueType;
        _valueTypeIsStatic = src._valueTypeIsStatic;
        _valueTypeSerializer = src._valueTypeSerializer;
        _keySerializer = src._keySerializer;
        _valueSerializer = src._valueSerializer;
        _filterId = filterId;
        _sortKeys = sortKeys;
        _suppressableValue = src._suppressableValue;
        _suppressNulls = src._suppressNulls;

        _inclusionChecker = src._inclusionChecker;
    }

    @Override
    protected MapSerializer _withValueTypeSerializer(TypeSerializer vts) {
        if (_valueTypeSerializer == vts) {
            return this;
        }
        _ensureOverride("_withValueTypeSerializer");
        return new MapSerializer(this, vts, _suppressableValue, _suppressNulls);
    }

    protected MapSerializer withResolved(BeanProperty property,
             ValueSerializer<?> keySerializer, ValueSerializer<?> valueSerializer,
             Set<String> ignored, Set<String> included, boolean sortKeys)
    {
        _ensureOverride("withResolved");
        MapSerializer ser = new MapSerializer(this, property, keySerializer, valueSerializer, ignored, included);
        if (sortKeys != ser._sortKeys) {
            ser = new MapSerializer(ser, _filterId, sortKeys);
        }
        return ser;
    }

    @Override
    public MapSerializer withFilterId(Object filterId) {
        if (_filterId == filterId) {
            return this;
        }
        _ensureOverride("withFilterId");
        return new MapSerializer(this, filterId, _sortKeys);
    }

    /**
     * Mutant factory for constructing an instance with different inclusion strategy
     * for content (Map values).
     *<p>
     * NOTE: only {@code public} because it is called by {@code BasicSerializerFactory}.
     */
    public MapSerializer withContentInclusion(Object suppressableValue, boolean suppressNulls) {
        if ((suppressableValue == _suppressableValue) && (suppressNulls == _suppressNulls)) {
            return this;
        }
        _ensureOverride("withContentInclusion");
        return new MapSerializer(this, _valueTypeSerializer, suppressableValue, suppressNulls);
    }

    /**
     * Mutant factory for constructing an instance that uses specified serializer
     * for keys, but is otherwise the same.
     *<p>
     * NOTE: only {@code public} because it is called by {@code AnyGetterWriter}.
     *
     * @since 3.4
     */
    public MapSerializer withKeySerializer(ValueSerializer<?> keySerializer) {
        if (keySerializer == _keySerializer) {
            return this;
        }
        _ensureOverride("withKeySerializer");
        return new MapSerializer(this, _property, keySerializer, _valueSerializer,
                _ignoredEntries, _includedEntries);
    }

    // @since 3.0 (different argument order in 2.x)
    public static MapSerializer construct(JavaType mapType,
            boolean staticValueType, TypeSerializer vts,
            ValueSerializer<Object> keySerializer, ValueSerializer<Object> valueSerializer,
            Object filterId,
            Set<String> ignoredEntries, Set<String> includedEntries)
    {
        JavaType keyType, valueType;

        if (mapType == null) { // for tests?
            keyType = valueType = UNSPECIFIED_TYPE;
        } else {
            keyType = mapType.getKeyType();
            if (mapType.hasRawClass(java.util.Properties.class)) {
                // 25-Mar-2020, tatu: [databind#2657] Since non-standard Properties may actually
                //     contain non-Strings, demote value type to raw `Object`
                valueType = TypeFactory.unknownType();
            } else {
                valueType = mapType.getContentType();
            }
        }
        // If value type is final, it's same as forcing static value typing:
        if (!staticValueType) {
            staticValueType = (valueType != null && valueType.isFinal());
        } else {
            // also: Object.class cannot be handled as static, ever
            if (valueType.getRawClass() == Object.class) {
                staticValueType = false;
            }
        }
        MapSerializer ser = new MapSerializer(ignoredEntries, includedEntries, keyType, valueType, staticValueType, vts,
                keySerializer, valueSerializer);
        if (filterId != null) {
            ser = ser.withFilterId(filterId);
        }
        return ser;
    }

    protected void _ensureOverride(String method) {
        ClassUtil.verifyMustOverride(MapSerializer.class, this, method);
    }

    /*
    /**********************************************************************
    /* Post-processing (contextualization)
    /**********************************************************************
     */

    @Override
    public ValueSerializer<?> createContextual(SerializationContext ctxt,
            BeanProperty property)
    {
        ValueSerializer<?> keySer = null;
        final AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
        final SerializationConfig config = ctxt.getConfig();
        final AnnotatedMember propertyAcc = (property == null) ? null : property.getMember();

        // First: if we have a property, may have property-annotation overrides
        if (propertyAcc != null) {
            keySer = ctxt.serializerInstance(propertyAcc,
                    intr.findKeySerializer(config, propertyAcc));
        }
        ValueSerializer<?> ser = findAnnotatedContentSerializer(ctxt, property);
        if (ser == null) {
            ser = _valueSerializer;
        }
        // [databind#124]: May have a content converter
        ser = findContextualConvertingSerializer(ctxt, property, ser);
        if (ser == null) {
            // 30-Sep-2012, tatu: One more thing -- if explicit content type is annotated,
            //   we can consider it a static case as well.
            // 20-Aug-2013, tatu: Need to avoid trying to access serializer for java.lang.Object tho
            // [databind#1515]: but allow per-property DYNAMIC override
            if (_valueTypeIsStatic && !_valueType.isJavaLangObject()
                    && !_hasDynamicTypingOverride(ctxt, property)) {
                ser = ctxt.findContentValueSerializer(_valueType, property);
            }
        }
        if (keySer == null) {
            keySer = _keySerializer;
        }
        if (keySer == null) {
            keySer = ctxt.findKeySerializer(_keyType, property);
        } else {
            keySer = ctxt.handleSecondaryContextualization(keySer, property);
        }
        Set<String> ignored = _ignoredEntries;
        Set<String> included = _includedEntries;
        boolean sortKeys = false;
        // NOTE: any-getters apply same rules via `IgnorePropertiesUtil.buildCheckerFor()`
        if (propertyAcc != null) {
            Set<String> newIgnored = intr.findPropertyIgnoralByName(config, propertyAcc).findIgnoredForSerialization();
            if (_nonEmpty(newIgnored)) {
                ignored = (ignored == null) ? new HashSet<String>() : new HashSet<String>(ignored);
                for (String str : newIgnored) {
                    ignored.add(str);
                }
            }

            // inclusions
            Set<String> newIncluded = intr.findPropertyInclusionByName(config, propertyAcc).getIncluded();
            if (newIncluded != null) {
                included = (included == null) ? new HashSet<String>() : new HashSet<String>(included);
                for (String str : newIncluded) {
                    included.add(str);
                }
            }
            // sort key
            Boolean b = intr.findSerializationSortAlphabetically(config, propertyAcc);
            sortKeys = Boolean.TRUE.equals(b);
        }
        Boolean sortOverride = findFormatFeature(ctxt, property, Map.class,
                JsonFormat.Feature.WRITE_SORTED_MAP_ENTRIES);
        if (sortOverride != null) { // do NOT override if not defined
            sortKeys = sortOverride;
        }
        MapSerializer mser = withResolved(property, keySer, ser, ignored, included, sortKeys);

        // [databind#307]: allow filtering
        if (propertyAcc != null) {
            Object filterId = intr.findFilterId(config, propertyAcc);
            if (filterId != null) {
                mser = mser.withFilterId(filterId);
            }
        }

        ContentInclusion inclusion = ContentInclusion.construct(ctxt,
                findIncludeOverrides(ctxt, property, Map.class), _valueType);
        if (inclusion != null) {
            mser = mser.withContentInclusion(inclusion.suppressableValue(), inclusion.suppressNulls());
        }
        return mser;
    }

    /*
    /**********************************************************************
    /* Accessors
    /**********************************************************************
     */

    @Override
    public JavaType getContentType() {
        return _valueType;
    }

    @Override
    public ValueSerializer<?> getContentSerializer() {
        return _valueSerializer;
    }

    @Override
    public boolean isEmpty(SerializationContext prov, Map<?,?> value)
    {
        if (value.isEmpty()) {
            return true;
        }

        // 05-Nove-2015, tatu: Simple cases are cheap, but for recursive
        //   emptiness checking we actually need to see if values are empty as well.
        Object supp = _suppressableValue;
        if ((supp == null) && !_suppressNulls) {
            return false;
        }
        ValueSerializer<Object> valueSer = _valueSerializer;
        final boolean checkEmpty = (MARKER_FOR_EMPTY == supp);
        if (valueSer != null) {
            for (Object elemValue : value.values()) {
                if (elemValue == null) {
                    if (_suppressNulls) {
                        continue;
                    }
                    return false;
                }
                if (checkEmpty) {
                    if (!valueSer.isEmpty(prov, elemValue)) {
                        return false;
                    }
                } else if ((supp == null) || !supp.equals(elemValue)) {
                    return false;
                }
            }
            return true;
        }
        // But if not statically known, try this:
        for (Object elemValue : value.values()) {
            if (elemValue == null) {
                if (_suppressNulls) {
                    continue;
                }
                return false;
            }
            valueSer = _findSerializer(prov, elemValue);
            if (checkEmpty) {
                if (!valueSer.isEmpty(prov, elemValue)) {
                    return false;
                }
            } else if ((supp == null) || !supp.equals(elemValue)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean hasSingleElement(Map<?,?> value) {
        return (value.size() == 1);
    }

    /*
    /**********************************************************************
    /* Extended API
    /**********************************************************************
     */

    /**
     * Accessor for currently assigned key serializer. Note that
     * this may return null during construction of <code>MapSerializer</code>:
     * depedencies are resolved during {@link #createContextual} method
     * (which can be overridden by custom implementations), but for some
     * dynamic types, it is possible that serializer is only resolved
     * during actual serialization.
     */
    public ValueSerializer<?> getKeySerializer() {
        return _keySerializer;
    }

    /*
    /**********************************************************************
    /* ValueSerializer implementation
    /**********************************************************************
     */

    @Override
    public void serialize(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt)
        throws JacksonException
    {
        // Preserve the call to the overridable method for custom serializers.
        if (getClass() != MapSerializer.class) {
            gen.writeStartObject(value);
            serializeWithoutTypeInfo(value, gen, ctxt);
            gen.writeEndObject();
            return;
        }
        if (value.isEmpty()) {
            gen.writeStartObject(value, 0);
            gen.writeEndObject();
            return;
        }
        // Order first: may fail, and may change the number of entries
        final Map<?,?> ordered = _orderEntriesIfEnabled(value, gen, ctxt);
        // Only specify the size when every entry of the (possibly sorted) Map is written;
        // and never for concurrent Maps (unless copied for sorting) as number of entries
        // may change between `size()` and iteration.
        if (_writesAllEntries() && !(ordered instanceof ConcurrentMap<?,?>)) {
            gen.writeStartObject(value, ordered.size());
        } else {
            gen.writeStartObject(value);
        }
        _serializeOrderedEntries(ordered, gen, ctxt);
        gen.writeEndObject();
    }

    @Override
    public void serializeWithType(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt,
            TypeSerializer typeSer)
        throws JacksonException
    {
        WritableTypeId typeIdDef = typeSer.writeTypePrefix(gen, ctxt,
                typeSer.typeId(value, JsonToken.START_OBJECT));
        // [databind#631]: Assign current value, to be accessible by custom serializers
        // (but only after type prefix, to avoid overwriting that of parent context)
        gen.assignCurrentValue(value);
        serializeWithoutTypeInfo(value, gen, ctxt);
        typeSer.writeTypeSuffix(gen, ctxt, typeIdDef);
    }

    /*
    /**********************************************************************
    /* Secondary serialization methods
    /**********************************************************************
     */

    /**
     * General-purpose serialization for contents without writing object type. Will suppress, filter and
     * use custom serializers.
     *<p>
     * NOTE: Public only since it also is called by {@code AnyGetterWriter}.
     */
    public void serializeWithoutTypeInfo(Map<?, ?> value, JsonGenerator gen, SerializationContext ctxt)
        throws JacksonException
    {
        if (!value.isEmpty()) {
            _serializeOrderedEntries(_orderEntriesIfEnabled(value, gen, ctxt), gen, ctxt);
        }
    }

    private Map<?,?> _orderEntriesIfEnabled(Map<?,?> value, JsonGenerator gen,
            SerializationContext ctxt)
        throws JacksonException
    {
        if (_sortKeys || ctxt.isEnabled(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)) {
            return _orderEntries(value, gen, ctxt);
        }
        return value;
    }

    // Whether no entry can get dropped by filtering, inclusion or suppression
    private boolean _writesAllEntries() {
        return (_filterId == null) && (_inclusionChecker == null)
                && (_suppressableValue == null) && !_suppressNulls;
    }

    // NOTE: must only be called after start marker has been written: property filter
    // lookup may access `gen.currentValue()`
    private void _serializeOrderedEntries(Map<?,?> value, JsonGenerator gen,
            SerializationContext ctxt)
        throws JacksonException
    {
        PropertyFilter pf;
        if ((_filterId != null) && (pf = findPropertyFilter(ctxt, _filterId, value)) != null) {
            serializeFilteredEntries(value, gen, ctxt, pf, _suppressableValue);
        } else if ((_suppressableValue != null) || _suppressNulls) {
            serializeOptionalFields(value, gen, ctxt, _suppressableValue);
        } else if (_valueSerializer != null) {
            serializeEntriesUsing(value, gen, ctxt, _valueSerializer);
        } else {
            serializeEntries(value, gen, ctxt);
        }
    }

    /*
    /**********************************************************************
    /* Secondary serialization methods: note -- most public due to legacy
    /* reasons (access from different packages)
    /**********************************************************************
     */

    /**
     * General-purpose serialization for contents, where we do not necessarily know
     * the value serialization, but
     * we do know that no value suppression is needed (which simplifies processing a bit)
     *<p>
     * NOTE: {@code public} only because it is called by code from {@code Guava}
     *  {@code TableSerializer}
     */
    public void serializeEntries(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt)
        throws JacksonException
    {
        // If value type needs polymorphic type handling, some more work needed:
        if (_valueTypeSerializer != null) {
            serializeTypedEntries(value, gen, ctxt, null);
            return;
        }
        Object keyElem = null;

        try {
            for (Map.Entry<?,?> entry : value.entrySet()) {
                Object valueElem = entry.getValue();
                // First, serialize key
                keyElem = entry.getKey();
                ValueSerializer<Object> keySerializer = _selectKeySerializer(keyElem, gen, ctxt, false);
                if (keySerializer == null) {
                    continue;
                }
                keySerializer.serialize(keyElem, gen, ctxt);
                // And then value
                if (valueElem == null) {
                    ctxt.defaultSerializeNullValue(gen);
                    continue;
                }
                ValueSerializer<Object> serializer = _valueSerializer;
                if (serializer == null) {
                    serializer = _findSerializer(ctxt, valueElem);
                }
                serializer.serialize(valueElem, gen, ctxt);
            }
        } catch (Exception e) { // Add reference information
            wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
        }
    }

    /**
     * Serialization method called when exclusion filtering needs to be applied.
     *<p>
     * NOTE: {@code public} because other similar methods are (no current known
     * external usage).
     */
    public void serializeOptionalFields(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt,
            Object suppressableValue)
        throws JacksonException
    {
        // If value type needs polymorphic type handling, some more work needed:
        if (_valueTypeSerializer != null) {
            serializeTypedEntries(value, gen, ctxt, suppressableValue);
            return;
        }
        final boolean checkEmpty = (MARKER_FOR_EMPTY == suppressableValue);

        for (Map.Entry<?,?> entry : value.entrySet()) {
            // First find key serializer
            final Object keyElem = entry.getKey();
            ValueSerializer<Object> keySerializer = _selectKeySerializerWithPath(value, keyElem, gen, ctxt, false);
            if (keySerializer == null) {
                continue;
            }

            // Then value serializer
            final Object valueElem = entry.getValue();
            ValueSerializer<Object> valueSer;
            if (valueElem == null) {
                if (_suppressNulls) { // all suppressions include null-suppression
                    continue;
                }
                valueSer = ctxt.getDefaultNullValueSerializer();
            } else {
                valueSer = _valueSerializer;
                if (valueSer == null) {
                    valueSer = _findSerializer(ctxt, valueElem);
                }
                // also may need to skip non-empty values:
                if (checkEmpty) {
                    if (valueSer.isEmpty(ctxt, valueElem)) {
                        continue;
                    }
                } else if (suppressableValue != null) {
                    if (suppressableValue.equals(valueElem)) {
                        continue;
                    }
                }
            }
            // and then serialize, if all went well
            try {
                keySerializer.serialize(keyElem, gen, ctxt);
                valueSer.serialize(valueElem, gen, ctxt);
            } catch (Exception e) {
                wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
            }
        }
    }

    /**
     * Method called to serialize fields, when the value type is statically known,
     * so that value serializer is passed and does not need to be fetched from
     * ctxt.
     *<p>
     * NOTE: {@code public} because other similar methods are (no current known
     * external usage).
     */
    public void serializeEntriesUsing(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt,
            ValueSerializer<Object> ser)
        throws JacksonException
    {
        final TypeSerializer typeSer = _valueTypeSerializer;

        for (Map.Entry<?,?> entry : value.entrySet()) {
            Object keyElem = entry.getKey();
            ValueSerializer<Object> keySerializer = _selectKeySerializerWithPath(value, keyElem, gen, ctxt, true);
            if (keySerializer == null) {
                continue;
            }
            keySerializer.serialize(keyElem, gen, ctxt);
            final Object valueElem = entry.getValue();
            if (valueElem == null) {
                ctxt.defaultSerializeNullValue(gen);
            } else {
                try {
                    if (typeSer == null) {
                        ser.serialize(valueElem, gen, ctxt);
                    } else {
                        ser.serializeWithType(valueElem, gen, ctxt, typeSer);
                    }
                } catch (Exception e) {
                    wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
                }
            }
        }
    }

    /**
     * Helper method used when we have a JSON Filter to use for potentially
     * filtering out Map entries.
     *<p>
     * NOTE: {@code public} because other similar methods are (no current known
     * external usage).
     */
    public void serializeFilteredEntries(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt,
            PropertyFilter filter,
            Object suppressableValue)
        throws JacksonException
    {
        final MapProperty prop = _constructMapProperty(false);
        final boolean checkEmpty = (MARKER_FOR_EMPTY == suppressableValue);

        for (Map.Entry<?,?> entry : value.entrySet()) {
            // First, serialize key; unless ignorable by key
            final Object keyElem = entry.getKey();
            ValueSerializer<Object> keySerializer = _selectKeySerializerWithPath(value, keyElem, gen, ctxt, true);
            if (keySerializer == null) {
                continue;
            }
            // or by value; nulls often suppressed
            final Object valueElem = entry.getValue();

            ValueSerializer<Object> valueSer;
            // And then value
            if (valueElem == null) {
                if (_suppressNulls) {
                    continue;
                }
                valueSer = ctxt.getDefaultNullValueSerializer();
            } else {
                valueSer = _valueSerializer;
                if (valueSer == null) {
                    valueSer = _findSerializer(ctxt, valueElem);
                }
                // also may need to skip non-empty values:
                if (checkEmpty) {
                    if (valueSer.isEmpty(ctxt, valueElem)) {
                        continue;
                    }
                } else if (suppressableValue != null) {
                    if (suppressableValue.equals(valueElem)) {
                        continue;
                    }
                }
            }
            // and with that, ask filter to handle it
            prop.reset(keyElem, valueElem, keySerializer, valueSer);
            try {
                filter.serializeAsProperty(value, gen, ctxt, prop);
            } catch (Exception e) {
                wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
            }
        }
    }

    /**
     *<p>
     * NOTE: {@code public} because other similar methods are (no current known
     * external usage).
     */
    public void serializeTypedEntries(Map<?,?> value, JsonGenerator gen, SerializationContext ctxt,
            Object suppressableValue)
        throws JacksonException
    {
        final boolean checkEmpty = (MARKER_FOR_EMPTY == suppressableValue);

        for (Map.Entry<?,?> entry : value.entrySet()) {
            Object keyElem = entry.getKey();
            ValueSerializer<Object> keySerializer = _selectKeySerializerWithPath(value, keyElem, gen, ctxt, false);
            if (keySerializer == null) {
                continue;
            }
            final Object valueElem = entry.getValue();

            // And then value
            ValueSerializer<Object> valueSer;
            if (valueElem == null) {
                if (_suppressNulls) { // all suppression include null suppression
                    continue;
                }
                valueSer = ctxt.getDefaultNullValueSerializer();
            } else {
                valueSer = _valueSerializer;
                if (valueSer == null) {
                    valueSer = _findSerializer(ctxt, valueElem);
                }
                // also may need to skip non-empty values:
                if (checkEmpty) {
                    if (valueSer.isEmpty(ctxt, valueElem)) {
                        continue;
                    }
                } else if (suppressableValue != null) {
                    if (suppressableValue.equals(valueElem)) {
                        continue;
                    }
                }
            }
            keySerializer.serialize(keyElem, gen, ctxt);
            try {
                valueSer.serializeWithType(valueElem, gen, ctxt, _valueTypeSerializer);
            } catch (Exception e) {
                wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
            }
        }
    }

    /**
     * Variant of {@link #serializeFilteredAnyProperties(SerializationContext, JsonGenerator,
     * Object, Map, PropertyFilter, Object)} that applies the inclusion criteria configured
     * for this serializer, so that a filtered any-getter suppresses the same entries an
     * unfiltered one does (see {@link #serializeWithoutTypeInfo}).
     *<p>
     * NOTE: {@code public} only because it is called by {@code AnyGetterWriter}
     *
     * @param bean Enclosing POJO that has any-getter used to obtain "any properties"
     *
     * @since 3.3
     */
    public void serializeFilteredAnyProperties(SerializationContext ctxt, JsonGenerator gen,
            Object bean, Map<?,?> value, PropertyFilter filter)
        throws JacksonException
    {
        serializeFilteredAnyProperties(ctxt, gen, bean, value, filter, _suppressableValue);
    }

    /**
     * Helper method used when we have a JSON Filter to use AND contents are
     * "any properties" of a POJO. Entries are ordered, and filtered by this
     * serializer's own filter (if any), same as by {@link #serializeWithoutTypeInfo}.
     *<p>
     * NOTE: {@code public} only because it is called by {@code AnyGetterWriter}
     *
     * @param bean Enclosing POJO that has any-getter used to obtain "any properties"
     */
    public void serializeFilteredAnyProperties(SerializationContext ctxt, JsonGenerator gen,
            Object bean, Map<?,?> value, PropertyFilter filter,
            Object suppressableValue)
        throws JacksonException
    {
        // [databind#6136]: same ordering as with unfiltered "any properties"
        value = _orderEntriesIfEnabled(value, gen, ctxt);
        // [databind#6136]: any-getter may have its own filter; if so, entries must pass both
        final PropertyFilter mapFilter = (_filterId == null) ? null
                : findPropertyFilter(ctxt, _filterId, value);
        final MapProperty prop = _constructMapProperty(true);
        final ChainedMapProperty chainedProp = (mapFilter == null) ? null
                : new ChainedMapProperty(_valueTypeSerializer, _property, prop, filter, bean);
        final boolean checkEmpty = (MARKER_FOR_EMPTY == suppressableValue);

        for (Map.Entry<?,?> entry : value.entrySet()) {
            // First, serialize key; unless ignorable by key
            final Object keyElem = entry.getKey();
            ValueSerializer<Object> keySerializer = _selectKeySerializerWithPath(value, keyElem, gen, ctxt, true);
            if (keySerializer == null) {
                continue;
            }
            // or by value; nulls often suppressed
            final Object valueElem = entry.getValue();

            ValueSerializer<Object> valueSer;
            // And then value
            if (valueElem == null) {
                if (_suppressNulls) {
                    continue;
                }
                valueSer = ctxt.getDefaultNullValueSerializer();
            } else {
                valueSer = _valueSerializer;
                if (valueSer == null) {
                    valueSer = _findSerializer(ctxt, valueElem);
                }
                // also may need to skip non-empty values:
                if (checkEmpty) {
                    if (valueSer.isEmpty(ctxt, valueElem)) {
                        continue;
                    }
                } else if (suppressableValue != null) {
                    if (suppressableValue.equals(valueElem)) {
                        continue;
                    }
                }
            }
            // and with that, ask filter(s) to handle it
            prop.reset(keyElem, valueElem, keySerializer, valueSer);
            try {
                if (chainedProp == null) {
                    filter.serializeAsProperty(bean, gen, ctxt, prop);
                } else {
                    chainedProp.reset(keyElem, valueElem, keySerializer, valueSer);
                    mapFilter.serializeAsProperty(value, gen, ctxt, chainedProp);
                }
            } catch (Exception e) {
                wrapAndThrow(ctxt, e, value, String.valueOf(keyElem));
            }
        }
    }

    private ValueSerializer<Object> _selectKeySerializerWithPath(Map<?,?> map, Object key,
            JsonGenerator gen, SerializationContext ctxt, boolean filterNull)
    {
        try {
            return _selectKeySerializer(key, gen, ctxt, filterNull);
        } catch (Exception e) {
            throw _wrapException(ctxt, e, new JacksonException.Reference(map, String.valueOf(key)));
        }
    }

    private ValueSerializer<Object> _selectKeySerializer(Object key, JsonGenerator gen,
            SerializationContext ctxt, boolean filterNull)
    {
        if (_inclusionChecker == null) {
            return (key == null) ? _findNullKeySerializer(ctxt) : _keySerializer;
        }
        if (key == null) {
            return (filterNull && _inclusionChecker.shouldIgnore(null))
                    ? null : _findNullKeySerializer(ctxt);
        }
        if (key instanceof String) {
            return _inclusionChecker.shouldIgnore(key) ? null : _keySerializer;
        }

        // Stage the key in a separate generator so it cannot write to the real output
        // before deciding whether the entry belongs in the result.
        KeyNameCapture capture = new KeyNameCapture(ctxt);
        capture.writeStartObject(gen.currentValue());
        _keySerializer.serialize(key, capture, ctxt);
        JsonParser parser = capture.asParser();
        parser.nextToken(); // The object context written above.
        String name = parser.nextName();
        boolean singleName = name != null && parser.nextToken() == null;
        parser.close();
        if (!singleName) {
            throw InvalidDefinitionException.from(gen,
                    "Map key serializer must write exactly one property name", _keyType);
        }
        if (_inclusionChecker.shouldIgnore(name)) {
            return null;
        }
        Consumer<JsonGenerator> writeName = capture.writeName;
        return new CapturedKeySerializer((writeName == null) ? g -> g.writeName(name) : writeName);
    }

    private static final class KeyNameCapture extends TokenBuffer
    {
        Consumer<JsonGenerator> writeName;

        KeyNameCapture(SerializationContext ctxt) {
            super(ctxt, false);
        }

        @Override
        public JsonGenerator writeName(SerializableString value) {
            writeName = gen -> gen.writeName(value);
            return super.writeName(value);
        }

        @Override
        public JsonGenerator writePropertyId(long value) {
            writeName = gen -> gen.writePropertyId(value);
            return super.writePropertyId(value);
        }
    }

    private static final class CapturedKeySerializer extends ValueSerializer<Object>
    {
        private final Consumer<JsonGenerator> _writeName;

        CapturedKeySerializer(Consumer<JsonGenerator> writeName) {
            _writeName = writeName;
        }

        @Override
        public void serialize(Object key, JsonGenerator gen, SerializationContext ctxt) {
            _writeName.accept(gen);
        }
    }

    // [databind#6689]: names written for `null` keys need to be transformed too
    private ValueSerializer<Object> _findNullKeySerializer(SerializationContext ctxt)
    {
        final ValueSerializer<Object> ser = ctxt.findNullKeySerializer(_keyType, _property);
        return (_keySerializer instanceof RenamingKeySerializer renaming)
                ? renaming.withDelegate(ser) : ser;
    }

    // [databind#6689]: filter of the enclosing POJO sees entries by names written, same as
    // regular properties; but filter of the `Map` itself by actual keys
    private MapProperty _constructMapProperty(boolean forBeanFilter)
    {
        return (_keySerializer instanceof RenamingKeySerializer renaming)
                ? new RenamedMapProperty(_valueTypeSerializer, _property, renaming, forBeanFilter)
                : new MapProperty(_valueTypeSerializer, _property);
    }

    /**
     * {@link MapProperty} for any-getter entries of a POJO unwrapped with prefix/suffix.
     */
    private static final class RenamedMapProperty extends MapProperty
    {
        private final RenamingKeySerializer _renaming;
        private final boolean _exposeRenamed;

        RenamedMapProperty(TypeSerializer typeSer, BeanProperty prop,
                RenamingKeySerializer renaming, boolean exposeRenamed)
        {
            super(typeSer, prop);
            _renaming = renaming;
            _exposeRenamed = exposeRenamed;
        }

        @Override
        public String getName() {
            final String name = super.getName();
            return _exposeRenamed ? _renaming.transform(name) : name;
        }

        // Name to report is always the one that would have been written
        @Override
        public void serializeAsOmittedProperty(Object map, JsonGenerator gen,
                SerializationContext ctxt)
        {
            if (!gen.canOmitProperties()) {
                gen.writeOmittedProperty(_renaming.transform(super.getName()));
            }
        }
    }

    /**
     * {@link MapProperty} that, when included by the filter of the {@code Map} itself,
     * hands the entry to the filter of the enclosing POJO (instead of writing it
     * directly), so that an entry of "any properties" must pass both filters.
     */
    private static final class ChainedMapProperty extends MapProperty
    {
        private final MapProperty _delegate;
        private final PropertyFilter _beanFilter;
        private final Object _bean;

        ChainedMapProperty(TypeSerializer typeSer, BeanProperty prop,
                MapProperty delegate, PropertyFilter beanFilter, Object bean)
        {
            super(typeSer, prop);
            _delegate = delegate;
            _beanFilter = beanFilter;
            _bean = bean;
        }

        @Override
        public void serializeAsProperty(Object map, JsonGenerator gen,
                SerializationContext ctxt)
        {
            try {
                _beanFilter.serializeAsProperty(_bean, gen, ctxt, _delegate);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                // Cannot throw checked exceptions from here; caller
                // (`serializeFilteredAnyProperties()`) will add path reference
                throw DatabindException.from(ctxt, ClassUtil.exceptionMessage(e), e);
            }
        }

        // Name to report is the one that would have been written
        @Override
        public void serializeAsOmittedProperty(Object map, JsonGenerator gen,
                SerializationContext ctxt)
        {
            _delegate.serializeAsOmittedProperty(_bean, gen, ctxt);
        }
    }

    /*
    /**********************************************************************
    /* Schema related functionality
    /**********************************************************************
     */

    @Override
    public void acceptJsonFormatVisitor(JsonFormatVisitorWrapper visitor, JavaType typeHint)
    {
        JsonMapFormatVisitor v2 = visitor.expectMapFormat(typeHint);
        if (v2 != null) {
            v2.keyFormat(_keySerializer, _keyType);
            ValueSerializer<?> valueSer = _valueSerializer;
            if (valueSer == null) {
                valueSer = _findCachedOrAddDynamic(visitor.getContext(), _valueType, _valueType.getRawClass());
            }
            v2.valueFormat(valueSer, _valueType);
        }
    }

    /*
    /**********************************************************************
    /* Internal helper methods
    /**********************************************************************
     */

    protected Map<?,?> _orderEntries(Map<?,?> input, JsonGenerator gen,
            SerializationContext ctxt) throws JacksonException
    {
        // minor optimization: may already be sorted?
        if (input instanceof SortedMap<?,?>) {
            return input;
        }
        // or is it empty? then no need to sort either
        if (input.isEmpty()) {
            return input;
        }
        // [databind#4773] Since 2.19: We should not try sorting Maps with uncomparable keys
        // And first key is a good enough sample for now.
        Object firstKey = input.keySet().iterator().next();
        if (!Comparable.class.isInstance(firstKey)) {
            // We cannot sort incomparable keys, should we fail or just skip sorting?
            if (!ctxt.isEnabled(SerializationFeature.FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY)) {
                return input;
            } else {
                Class<?> clazz = firstKey == null ? Object.class : firstKey.getClass();
                ctxt.reportBadDefinition(clazz,
                    String.format("Cannot order Map entries by key of incomparable type %s, consider disabling " +
                                "`SerializationFeature.FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY` to simply skip sorting",
                                ClassUtil.classNameOf(firstKey)));
            }
        }

        // [databind#1411]: TreeMap does not like null key... (although note that
        //   check above should prevent this code from being called in that case)
        // [databind#153]: but, apparently, some custom Maps do manage hit this
        //   problem.
        // [databind#6653]: look for `null` key while copying entries, for all Map types
        TreeMap<Object, Object> sorted = new TreeMap<>();
        boolean hasNullKey = false;
        Object nullKeyedValue = null;
        for (Map.Entry<?,?> entry : input.entrySet()) {
            Object key = entry.getKey();
            if (key == null) {
                hasNullKey = true;
                nullKeyedValue = entry.getValue();
            } else {
                sorted.put(key, entry.getValue());
            }
        }
        if (!hasNullKey) {
            return sorted;
        }
        // [databind#6682]: Must not write `null`-keyed entry from here: needs to go through
        //   regular handling (filtering, inclusion, type ids). So retain it, as the first entry
        Map<Object, Object> result = new LinkedHashMap<>();
        result.put(null, nullKeyedValue);
        result.putAll(sorted);
        return result;
    }

    private final ValueSerializer<Object> _findSerializer(SerializationContext ctxt,
            Object value)
    {
        return _findCachedOrAddDynamic(ctxt, _valueType, value.getClass());
    }
}
