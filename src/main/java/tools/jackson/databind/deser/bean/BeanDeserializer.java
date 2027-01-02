package tools.jackson.databind.deser.bean;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.*;

import tools.jackson.core.*;
import tools.jackson.core.sym.PropertyNameMatcher;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.deser.BeanDeserializerBuilder;
import tools.jackson.databind.deser.ReadableObjectId.Referring;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.UnresolvedForwardReference;
import tools.jackson.databind.deser.impl.*;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.util.NameTransformer;
import tools.jackson.databind.util.TokenBuffer;

/**
 * Deserializer class that can deserialize instances of
 * arbitrary bean objects, usually from JSON Object structs,
 */
public class BeanDeserializer
    extends BeanDeserializerBase
{
    // @since 3.0
    protected PropertyNameMatcher _propNameMatcher;

    // @since 3.0
    protected SettableBeanProperty[] _propsByIndex;

    /**
     * State marker we need in order to avoid infinite recursion for some cases
     * (not very clean, alas, but has to do for now)
     */
    protected volatile transient NameTransformer _currentlyTransforming;

    /**
     * Record component accessors (indexed by component index), with access
     * fixed as necessary: lazily resolved on first Record "update"
     * (once per deserializer instance; not passed to copies).
     *
     * @since 3.3
     */
    private volatile transient Method[] _recordAccessors;

    /*
    /**********************************************************************
    /* Life-cycle, constructors
    /**********************************************************************
     */

    /**
     * Constructor used by {@link BeanDeserializerBuilder}.
     */
    public BeanDeserializer(BeanDeserializerBuilder builder, BeanDescription.Supplier beanDescRef,
            BeanPropertyMap properties, Map<String, SettableBeanProperty> backRefs,
            HashSet<String> ignorableProps, boolean ignoreAllUnknown, Set<String> includableProps,
            boolean hasViews)
    {
        super(builder, beanDescRef, properties, backRefs,
                ignorableProps, ignoreAllUnknown, includableProps, hasViews);
    }

    /**
     * Copy-constructor that can be used by sub-classes to allow
     * copy-on-write style copying of settings of an existing instance.
     */
    protected BeanDeserializer(BeanDeserializer src) {
        super(src, src._ignoreAllUnknown);
        _propNameMatcher = src._propNameMatcher;
        _propsByIndex = src._propsByIndex;
    }

    protected BeanDeserializer(BeanDeserializer src, boolean ignoreAllUnknown) {
        super(src, ignoreAllUnknown);
        _propNameMatcher = src._propNameMatcher;
        _propsByIndex = src._propsByIndex;
    }

    protected BeanDeserializer(BeanDeserializer src,
            UnwrappedPropertyHandler unwrapHandler, PropertyBasedCreator propertyBasedCreator,
            BeanPropertyMap renamedProperties, boolean ignoreAllUnknown) {
        this(src, unwrapHandler, propertyBasedCreator, renamedProperties, ignoreAllUnknown,
                NameTransformer.NOP);
    }

    /**
     * @since 3.4
     */
    protected BeanDeserializer(BeanDeserializer src,
            UnwrappedPropertyHandler unwrapHandler, PropertyBasedCreator propertyBasedCreator,
            BeanPropertyMap renamedProperties, boolean ignoreAllUnknown,
            NameTransformer transformer) {
        super(src, unwrapHandler, propertyBasedCreator, renamedProperties, ignoreAllUnknown,
                transformer);
        _propNameMatcher = _beanProperties.getNameMatcher();
        _propsByIndex = _beanProperties.getNameMatcherProperties();
    }

    protected BeanDeserializer(BeanDeserializer src, ObjectIdReader oir) {
        super(src, oir);
        _propNameMatcher = src._propNameMatcher;
        _propsByIndex = src._propsByIndex;
    }

    protected BeanDeserializer(BeanDeserializer src,
            Set<String> ignorableProps, Set<String> includableProps) {
        super(src, ignorableProps, includableProps);
        _propNameMatcher = src._propNameMatcher;
        _propsByIndex = src._propsByIndex;
    }

    protected BeanDeserializer(BeanDeserializer src, BeanPropertyMap props) {
        super(src, props);
        _propNameMatcher = _beanProperties.getNameMatcher();
        _propsByIndex = _beanProperties.getNameMatcherProperties();
    }

    /*
    /**********************************************************************
    /* Life-cycle, mutant factories
    /**********************************************************************
     */

    @Override
    public ValueDeserializer<Object> unwrappingDeserializer(DeserializationContext ctxt,
            NameTransformer transformer)
    {
        // bit kludgy but we don't want to accidentally change type; sub-classes
        // MUST override this method to support unwrapped properties...
        if (getClass() != BeanDeserializer.class) {
            return this;
        }
        // 25-Mar-2017, tatu: Not clean at all, but for [databind#383] we do need
        //   to keep track of accidental recursion...
        if (_currentlyTransforming == transformer) {
            return this;
        }
        _currentlyTransforming = transformer;
        try {
            UnwrappedPropertyHandler uwHandler = _unwrappedPropertyHandler;
            if (uwHandler != null) { // delegate further unwraps, if any
                uwHandler = uwHandler.renameAll(ctxt, transformer);
            }
            PropertyBasedCreator pbCreator = _propertyBasedCreator;
            if (pbCreator != null) {
                pbCreator = pbCreator.renameAll(ctxt, transformer);
            }
            // and handle direct unwrapping as well:
            return new BeanDeserializer(this, uwHandler, pbCreator,
                    _beanProperties.renameAll(ctxt, transformer), true, transformer);
        } finally { _currentlyTransforming = null; }
    }

    @Override
    public BeanDeserializer withObjectIdReader(ObjectIdReader oir) {
        return new BeanDeserializer(this, oir);
    }

    @Override
    public BeanDeserializer withByNameInclusion(Set<String> ignorableProps,
            Set<String> includableProps) {
        return new BeanDeserializer(this, ignorableProps, includableProps);
    }

    @Override
    public BeanDeserializerBase withIgnoreAllUnknown(boolean ignoreUnknown) {
        return new BeanDeserializer(this, ignoreUnknown);
    }

    @Override
    public BeanDeserializerBase withBeanProperties(BeanPropertyMap props) {
        return new BeanDeserializer(this, props);
    }

    @Override
    protected BeanDeserializerBase asArrayDeserializer() {
        return new BeanAsArrayDeserializer(this, _beanProperties.getPrimaryProperties());
    }

    /*
    /**********************************************************************
    /* Life-cycle, initialization
    /**********************************************************************
     */

    @Override
    protected void initNameMatcher(DeserializationContext ctxt) {
        _beanProperties.initMatcher(ctxt.tokenStreamFactory());
        _propNameMatcher = _beanProperties.getNameMatcher();
        _propsByIndex = _beanProperties.getNameMatcherProperties();
    }

    /*
    /**********************************************************************
    /* ValueDeserializer implementation
    /**********************************************************************
     */

    /**
     * Main deserialization method for bean-based objects (POJOs).
     */
    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        // common case first
        if (p.isExpectedStartObjectToken()) {
            if (_useVanillaProcessing(ctxt)) {
                return _vanillaDeserialize(p, ctxt);
            }
            // 23-Sep-2015, tatu: This is wrong at some many levels, but for now... it is
            //    what it is, including "expected behavior".
            p.nextToken();
            if (_objectIdReader != null) {
                return deserializeWithObjectId(p, ctxt);
            }
            return deserializeFromObject(p, ctxt);
        }
        // Polymorphic handling (like `As.PROPERTY`) hands over at PROPERTY_NAME (or END_OBJECT):
        // dispatch directly instead of via `_deserializeOther()`, to use one stack frame
        // less per nesting level
        final JsonToken t = p.currentToken();
        if (t == JsonToken.PROPERTY_NAME || t == JsonToken.END_OBJECT) {
            if (_useVanillaProcessing(ctxt)) {
                return _vanillaDeserialize(p, ctxt, t);
            }
            if (_objectIdReader != null) {
                return deserializeWithObjectId(p, ctxt);
            }
            // Properties-based Creator with nothing else needing special handling:
            // `deserializeFromObject()` and `deserializeFromObjectUsingNonDefault()`
            // would end up here, so call directly, to use two stack frames less
            // per nesting level
            if (_nonStandardCreation && (_propertyBasedCreator != null)
                    && (_unwrappedPropertyHandler == null) && (_externalTypeIdHandler == null)
                    && (_delegateDeserializer(p) == null)) {
                return _deserializeUsingPropertyBased(p, ctxt);
            }
            return deserializeFromObject(p, ctxt);
        }
        return _deserializeOther(p, ctxt, t);
    }

    protected final Object _deserializeOther(JsonParser p, DeserializationContext ctxt,
            JsonToken t) throws JacksonException
    {
        // and then others, generally requiring use of @JsonCreator
        if (t != null) {
            switch (t) {
            case VALUE_STRING:
                return deserializeFromString(p, ctxt);
            case VALUE_NUMBER_INT:
                return deserializeFromNumber(p, ctxt);
            case VALUE_NUMBER_FLOAT:
                return deserializeFromDouble(p, ctxt);
            case VALUE_EMBEDDED_OBJECT:
                return deserializeFromEmbedded(p, ctxt);
            case VALUE_TRUE:
            case VALUE_FALSE:
                return deserializeFromBoolean(p, ctxt);
            case VALUE_NULL:
                return deserializeFromNull(p, ctxt);
            case START_ARRAY:
                // these only work if there's a (delegating) creator, or UNWRAP_SINGLE_ARRAY
                return _deserializeFromArray(p, ctxt);
            case PROPERTY_NAME:
            case END_OBJECT: // added to resolve [JACKSON-319], possible related issues
                if (_useVanillaProcessing(ctxt)) {
                    return _vanillaDeserialize(p, ctxt, t);
                }
                if (_objectIdReader != null) {
                    return deserializeWithObjectId(p, ctxt);
                }
                return deserializeFromObject(p, ctxt);
            default:
            }
        }
        return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
    }

    /**
     * Secondary deserialization method, called in cases where POJO
     * instance is created as part of deserialization, potentially
     * after collecting some or all of the properties to set.
     */
    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt, Object bean) throws JacksonException
    {
        // [databind#631]: Assign current value, to be accessible by custom serializers
        p.assignCurrentValue(bean);
        if (_injectables != null) {
            injectValues(ctxt, bean);
        }
        // [databind#3079]: Records are immutable, need to construct a new instance
        if (_beanType.isRecordType() && _propertyBasedCreator != null) {
            return _deserializeRecordForUpdate(p, ctxt, bean);
        }
        if (_unwrappedPropertyHandler != null) {
            return deserializeWithUnwrapped(p, ctxt, bean);
        }
        if (_wrappedPropertyHandler != null) {
            return deserializeWithWrapped(p, ctxt, bean);
        }
        if (_externalTypeIdHandler != null) {
            return deserializeWithExternalTypeId(p, ctxt, bean);
        }
        String propName;

        // 23-Mar-2010, tatu: In some cases, we start with full JSON object too...
        if (p.isExpectedStartObjectToken()) {
            propName = p.nextName();
            if (propName == null) {
                // [databind#6357]: only END_OBJECT means there is nothing to update
                if (!p.hasToken(JsonToken.END_OBJECT)) {
                    return _handleUnexpectedWithin(p, ctxt, bean);
                }
                return bean;
            }
        } else if (p.hasTokenId(JsonTokenId.ID_PROPERTY_NAME)) {
            propName = p.currentName();
        } else {
            return bean;
        }
        // [databind#1921]: Immutable POJO whose only assignment path is @JsonCreator:
        // existing instance cannot be updated in-place (no setters/fields/any-setter),
        // so construct a new instance via the creator. This discards existing values
        // (true per-property merge requires getter introspection; out of scope here).
        // Positioned after the `propName == null` / non-object short-circuits so that
        // empty-object and non-object updates continue to return `bean` unchanged.
        if (_propertyBasedCreator != null && !_hasUpdateableProperties()) {
            return deserializeFromObject(p, ctxt);
        }
        if (_needViewProcesing) {
            Class<?> view = ctxt.getActiveView();
            if (view != null) {
                return deserializeWithView(p, ctxt, bean, view);
            }
        }
        // May or may not be interned...
        int ix = _propNameMatcher.matchName(propName);
        while (ix >= 0) {
            p.nextToken();
            SettableBeanProperty prop = _propsByIndex[ix];
            final String currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            ix = p.nextNameMatch(_propNameMatcher);
        }
        if (ix != PropertyNameMatcher.MATCH_END_OBJECT) {
            if (ix == PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _vanillaDeserializeWithUnknown(p, ctxt, bean,
                        p.currentName());
            }
            return _handleUnexpectedWithin(p, ctxt, bean);
        }
        return bean;
    }

    /**
     * Helper method for handling "update" deserialization for Record types
     * (which are immutable and require constructing a new instance).
     *<p>
     * Pre-populates creator properties from the existing Record, then
     * overrides with values from JSON input, and constructs a new Record instance.
     *
     * @since 3.1
     */
    protected Object _deserializeRecordForUpdate(JsonParser p,
            DeserializationContext ctxt, Object existingRecord)
        throws JacksonException
    {
        final PropertyBasedCreator creator = _propertyBasedCreator;
        PropertyValueBuffer buffer = (_anySetter != null)
            ? creator.startBuildingWithAnySetter(p, ctxt, _objectIdReader, _anySetter, false)
            : creator.startBuilding(p, ctxt, _objectIdReader, false);

        // Step 1: Pre-populate buffer from existing Record values, including
        // components marked ignorable so their original values are retained
        // (JSON cannot overwrite them; see Step 2).
        final Class<?> recordClass = _beanType.getRawClass();
        final Method[] accessors = _resolveRecordAccessors(ctxt);
        for (SettableBeanProperty creatorProp : creator.allPropertiesInOrder()) {
            if (creatorProp == null) {
                continue;
            }
            final int creatorIndex = creatorProp.getCreatorIndex();
            if (creatorIndex >= 0 && creatorIndex < accessors.length) {
                try {
                    Object value = accessors[creatorIndex].invoke(existingRecord);
                    buffer.assignParameter(creatorProp, value);
                } catch (Exception e) {
                    throw wrapAndThrow(e, recordClass, creatorProp.getName(), ctxt);
                }
            }
        }

        // Step 2: Parse JSON input, overriding pre-populated values
        String propName;
        if (p.isExpectedStartObjectToken()) {
            propName = p.nextName();
            if (propName == null) {
                // [databind#6357]: only END_OBJECT means Object is empty
                if (!p.hasToken(JsonToken.END_OBJECT)) {
                    return _handleUnexpectedWithin(p, ctxt, existingRecord);
                }
                // Empty object: just build from pre-populated values
                return _buildRecordFromBuffer(ctxt, creator, buffer);
            }
        } else if (p.hasTokenId(JsonTokenId.ID_PROPERTY_NAME)) {
            propName = p.currentName();
        } else {
            // No properties to process: build from pre-populated values
            return _buildRecordFromBuffer(ctxt, creator, buffer);
        }

        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        do {
            p.nextToken(); // to point to value
            final SettableBeanProperty creatorProp = creator.findCreatorProperty(propName);
            if (creatorProp != null) {
                // [databind#5966] Honor @JsonView visibility, injection-only on creator parameters
                // (also covers [databind#5971] view check on the record-update path)
                if (activeView != null && !creatorProp.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, creatorProp, activeView);
                    continue;
                }
                if (creatorProp.isInjectionOnly()) {
                    p.skipChildren();
                    continue;
                }
                // Override the pre-populated value
                buffer.assignParameter(creatorProp,
                        _deserializeWithErrorWrapping(p, ctxt, creatorProp, propName));
                continue;
            }
            // Regular property? Buffer it
            // 09-Feb-2026, tatu: Records really should not have non-Creator Mutators
            //    so leave commented out until there's clear use case
            /*
            int ix = _propNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propsByIndex[ix];
                try {
                    buffer.bufferProperty(prop, _deserializeWithErrorWrapping(p, ctxt, prop, propName));
                } catch (UnresolvedForwardReference reference) {
                    // ignore for Records (unlikely but handle gracefully)
                    p.skipChildren();
                }
                continue;
            }
            */
            // [databind#6115] Things marked as ignorable should not be passed to any setter
            if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // "Any property"?
            if (_anySetter != null) {
                if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                    continue;
                }
                try {
                    // 09-Feb-2026, tatu: as with Mutators, should never have non-Creator
                    //   "any"-properties, so commento out
                    /*
                    if (_anySetter.isFieldType() || _anySetter.isSetterType()) {
                        buffer.bufferAnyProperty(_anySetter, propName,
                                _anySetter.deserialize(p, ctxt));
                    } else {
                        */
                    buffer.bufferAnyParameterProperty(_anySetter, propName, p, ctxt);
                    //}
                } catch (Exception e) {
                    throw wrapAndThrow(e, _beanType.getRawClass(), propName, ctxt);
                }
                continue;
            }
            if (_ignoreAllUnknown) {
                p.skipChildren();
                continue;
            }
            handleUnknownVanilla(p, ctxt, existingRecord, propName);
        } while ((propName = p.nextName()) != null);

        // [databind#6357]: loop also ends on unexpected token
        if (!p.hasToken(JsonToken.END_OBJECT)) {
            return _handleUnexpectedWithin(p, ctxt, existingRecord);
        }
        return _buildRecordFromBuffer(ctxt, creator, buffer);
    }

    /**
     * Helper method for buffering value to pass to any-setter once the bean has
     * been constructed or, if any-setter is a Creator parameter, when constructing it.
     *
     * @since 3.4
     */
    private void _bufferAnyProperty(JsonParser p, DeserializationContext ctxt,
            PropertyValueBuffer buffer, String propName)
        throws JacksonException
    {
        try {
            // [databind#4639] Since 2.18.1 AnySetter might not part of the creator, but just some field.
            if (_anySetter.isFieldType() ||
                    // [databind#4639] 2.18.2: Also should account for setter type :-/
                    _anySetter.isSetterType()) {
                buffer.bufferAnyProperty(_anySetter, propName, p, ctxt);
            } else {
                buffer.bufferAnyParameterProperty(_anySetter, propName, p, ctxt);
            }
        } catch (Exception e) {
            throw wrapAndThrow(e, _beanType.getRawClass(), propName, ctxt);
        }
    }

    /**
     * Helper method for lazily resolving (and caching) Record component accessors,
     * fixing access (as allowed by configuration) once per deserializer instance
     * instead of on every update.
     * Possible race between threads is benign: result is the same either way.
     */
    private Method[] _resolveRecordAccessors(DeserializationContext ctxt)
        throws JacksonException
    {
        Method[] accessors = _recordAccessors;
        if (accessors == null) {
            final Class<?> recordClass = _beanType.getRawClass();
            final RecordComponent[] components = recordClass.getRecordComponents();
            if (components == null) {
                // no reflective access on native image (or not a Record)
                return ctxt.reportBadDefinition(_beanType,
                        "Cannot update Record value: no Record components accessible for type "
                        +ClassUtil.getTypeDescription(_beanType));
            }
            final boolean fixAccess = ctxt.canOverrideAccessModifiers();
            final boolean forceAccess = ctxt.isEnabled(MapperFeature.OVERRIDE_PUBLIC_ACCESS_MODIFIERS);
            accessors = new Method[components.length];
            for (int i = 0; i < components.length; ++i) {
                Method accessor = components[i].getAccessor();
                if (fixAccess) {
                    try {
                        ClassUtil.checkAndFixAccess(accessor, forceAccess);
                    } catch (IllegalArgumentException e) {
                        throw wrapAndThrow(e, recordClass, components[i].getName(), ctxt);
                    }
                }
                accessors[i] = accessor;
            }
            _recordAccessors = accessors;
        }
        return accessors;
    }

    private Object _buildRecordFromBuffer(DeserializationContext ctxt,
            PropertyBasedCreator creator, PropertyValueBuffer buffer)
        throws JacksonException
    {
        try {
            return creator.build(ctxt, buffer);
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);
        }
    }

    /*
    /**********************************************************************
    /* Concrete deserialization methods
    /**********************************************************************
     */

    /**
     * Streamlined version that is only used when no "special"
     * features are enabled, and when current logical token
     * is {@link JsonToken#START_OBJECT} (or equivalent).
     */
    private final Object _vanillaDeserialize(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        final Object bean = _valueInstantiator.createUsingDefault(ctxt);
        // [databind#631]: Assign current value, to be accessible by custom serializers
        p.assignCurrentValue(bean);

        int ix = p.nextNameMatchAndToken(_propNameMatcher);
        while (ix >= 0) {
            SettableBeanProperty prop = _propsByIndex[ix];
            String currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            // Elem #2
            ix = p.nextNameMatchAndToken(_propNameMatcher);
            if (ix < 0) {
                break;
            }
            prop = _propsByIndex[ix];
            currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            // Elem #3
            ix = p.nextNameMatchAndToken(_propNameMatcher);
            if (ix < 0) {
                break;
            }
            prop = _propsByIndex[ix];
            currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            // Elem #4
            ix = p.nextNameMatchAndToken(_propNameMatcher);
            if (ix < 0) {
                break;
            }
            prop = _propsByIndex[ix];
            currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            ix = p.nextNameMatchAndToken(_propNameMatcher);
        }
        if (ix != PropertyNameMatcher.MATCH_END_OBJECT) {
            if (ix == PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _vanillaDeserializeWithUnknown(p, ctxt, bean,
                        p.currentName());
            }
            return _handleUnexpectedWithin(p, ctxt, bean);
        }
        return bean;
    }

    /**
     * Streamlined version that is only used when no "special"
     * features are enabled.
     */
    private final Object _vanillaDeserialize(JsonParser p,
    		DeserializationContext ctxt, JsonToken t)
        throws JacksonException
    {
        final Object bean = _valueInstantiator.createUsingDefault(ctxt);
        if (t != JsonToken.PROPERTY_NAME) {
            return bean;
        }
        // [databind#631]: Assign current value, to be accessible by custom serializers
        // [databind#4184]: but only if we have at least one property
        p.assignCurrentValue(bean);
        int ix = p.currentNameMatch(_propNameMatcher);
        while (ix >= 0) { // minor unrolling here (by-2), less likely on critical path
            SettableBeanProperty prop = _propsByIndex[ix];
            p.nextToken();
            String currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }

            // Elem #2
            ix = p.nextNameMatch(_propNameMatcher);
            if (ix < 0) {
                break;
            }
            prop = _propsByIndex[ix];
            p.nextToken();
            currentName = p.currentName();
            try {
                prop.deserializeAndSet(p, ctxt, bean);
            } catch (Exception e) {
                throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
            }
            ix = p.nextNameMatch(_propNameMatcher);
        }
        if (ix != PropertyNameMatcher.MATCH_END_OBJECT) {
            if (ix == PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _vanillaDeserializeWithUnknown(p, ctxt, bean,
                        p.currentName());
            }
            return _handleUnexpectedWithin(p, ctxt, bean);
        }
        return bean;
    }

    private final Object _vanillaDeserializeWithUnknown(JsonParser p,
            DeserializationContext ctxt, Object bean, String propName) throws JacksonException
    {
        p.nextToken();
        handleUnknownVanilla(p, ctxt, bean, propName);

        while (true) {
            int ix = p.nextNameMatchAndToken(_propNameMatcher);
            if (ix >= 0) { // normal case
                final String currentName = p.currentName();
                try {
                    _propsByIndex[ix].deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    wrapAndThrow(e, bean, _failedPropertyName(currentName, _propsByIndex[ix]), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                return bean;
            }
            if (ix != PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                // [databind#6357]: report same as other loops, do not quietly stop
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            p.nextToken();
            handleUnknownVanilla(p, ctxt, bean, p.currentName());
        }
    }

    /**
     * General version used when handling needs more advanced features.
     */
    @Override
    public Object deserializeFromObject(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        /* 09-Dec-2014, tatu: As per [databind#622], we need to allow Object Id references
         *   to come in as JSON Objects as well; but for now assume they will
         *   be simple, single-property references, which means that we can
         *   recognize them without having to buffer anything.
         *   Once again, if we must, we can do more complex handling with buffering,
         *   but let's only do that if and when that becomes necessary.
         */
        if ((_objectIdReader != null) && _objectIdReader.maySerializeAsObject()) {
            if (p.hasTokenId(JsonTokenId.ID_PROPERTY_NAME)
                    && _objectIdReader.isValidReferencePropertyName(p.currentName(), p)) {
                return deserializeFromObjectId(p, ctxt);
            }
        }
        if (_nonStandardCreation) {
            if (_unwrappedPropertyHandler != null) {
                return deserializeWithUnwrapped(p, ctxt);
            }
            if (_wrappedPropertyHandler != null) {
                return deserializeWithWrapped(p, ctxt);                  // only wrapped
            }
            if (_externalTypeIdHandler != null) {
                return deserializeWithExternalTypeId(p, ctxt);
            }
            Object bean = deserializeFromObjectUsingNonDefault(p, ctxt);
            // 27-May-2014, tatu: I don't think view processing would work
            //   at this point, so commenting it out; but leaving in place
            //   just in case I forgot something fundamental...
            /*
            if (_needViewProcesing) {
                Class<?> view = ctxt.getActiveView();
                if (view != null) {
                    return deserializeWithView(p, ctxt, bean, view);
                }
            }
            */
            return bean;
        }
        final Object bean = _valueInstantiator.createUsingDefault(ctxt);

        // First: do we have native Object Ids (like YAML)?
        if (_objectIdReader != null) {
            if (p.canReadObjectId()) {
                Object id = p.getObjectId();
                if (id != null) {
                    _handleTypedObjectId(p, ctxt, bean, id);
                }
            }
            // [databind#3838]: since 2.16 Uniform handling of missing objectId
            // only for the specific "empty JSON Object" case (and only for non-Native
            // Object Ids, see [databind#4607]
            else if (p.hasTokenId(JsonTokenId.ID_END_OBJECT)) {
                // [databind#4610]: check if we are to skip failure
                if (ctxt.isEnabled(DeserializationFeature.FAIL_ON_UNRESOLVED_OBJECT_IDS)) {
                    ctxt.reportUnresolvedObjectId(_objectIdReader, bean);
                }
            }
        }
        if (_injectables != null) {
            injectValuesBeforeInput(ctxt, bean);
        }
        if (!p.hasTokenId(JsonTokenId.ID_PROPERTY_NAME)) {
            // [databind#6357]: only END_OBJECT means Object is empty
            if (!p.hasToken(JsonToken.END_OBJECT)) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            return bean;
        }
        // [databind#631]: Assign current value, to be accessible by custom serializers
        // [databind#4184]: but only if we have at least one property
        p.assignCurrentValue(bean);
        if (_needViewProcesing) {
            Class<?> view = ctxt.getActiveView();
            if (view != null) {
                return deserializeWithView(p, ctxt, bean, view);
            }
        }
        for (int ix = p.currentNameMatch(_propNameMatcher); ; ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) { // normal case
                p.nextToken();
                final String currentName = p.currentName();
                try {
                    _propsByIndex[ix].deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, _propsByIndex[ix]), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                return bean;
            }
            if (ix != PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            p.nextToken();
            handleUnknownVanilla(p, ctxt, bean, p.currentName());
        }
    }

    /**
     * Method called to deserialize bean using "property-based creator":
     * this means that a non-default constructor or factory method is
     * called, and then possibly other setters. The trick is that
     * values for creator method need to be buffered, first; and
     * due to non-guaranteed ordering possibly some other properties
     * as well.
     */
    @Override
    protected Object _deserializeUsingPropertyBased(final JsonParser p, final DeserializationContext ctxt)
        throws JacksonException
    {
        final PropertyBasedCreator creator = _propertyBasedCreator;
        PropertyValueBuffer buffer = (_anySetter != null)
            ? creator.startBuildingWithAnySetter(p, ctxt, _objectIdReader, _anySetter, false)
            : creator.startBuilding(p, ctxt, _objectIdReader, false);

        // [dataformats-text#22]: Handle native Object Ids (e.g. YAML anchors) that
        // are exposed via parser.getObjectId() rather than as a JSON property.
        // The standard path (no-arg constructor) handles this after bean creation,
        // but for property-based creators we need to capture the id value early
        // so that PropertyValueBuffer.handleIdValue() can bind it after construction.
        if (_objectIdReader != null && p.canReadObjectId()) {
            Object rawId = p.getObjectId();
            if (rawId != null) {
                Object id;
                ValueDeserializer<Object> idDeser = _objectIdReader.getDeserializer();
                if (idDeser.handledType() == rawId.getClass()) {
                    id = rawId;
                } else {
                    id = _convertObjectId(p, ctxt, rawId, idDeser);
                }
                buffer.assignNativeObjectId(id);
            }
        }

        TokenBuffer unknown = null;
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        final boolean skipUnknown = _shouldSkipUnknowns(ctxt);
        JsonToken t = p.currentToken();
        List<BeanReferring> referrings = null;

        for (; t == JsonToken.PROPERTY_NAME; t = p.nextToken()) {
            String propName = p.currentName();
            p.nextToken(); // to point to value
            final SettableBeanProperty creatorProp = creator.findCreatorProperty(propName);
            // Object Id property?
            if (buffer.readIdProperty(propName) && creatorProp == null) {
                continue;
            }

            // Creator property?
            if (creatorProp != null) {
                if (activeView != null && !creatorProp.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, creatorProp, activeView);
                    continue;
                }
                // [databind#1381]: if useInput=FALSE, skip deserialization from input
                if (creatorProp.isInjectionOnly()) {
                    // Skip the input value, will be injected later in PropertyValueBuffer
                    p.skipChildren();
                    continue;
                }
                // Last creator property to set?
                // [databind#4690] cannot quit early as optimization any more
                // if (buffer.assignParameter(creatorProp, value)) { ... build ... }

                // Same as `_deserializeWithErrorWrapping()` but inlined, to use one stack frame
                // less per nesting level
                try {
                    Object value;
                    try {
                        value = creatorProp.deserialize(p, ctxt);
                    } catch (Exception e) {
                        throw wrapAndThrow(e, _beanType.getRawClass(), propName, ctxt);
                    }
                    buffer.assignParameter(creatorProp, value);
                } catch (UnresolvedForwardReference reference) {
                    // [databind#3030]: Handle forward reference in creator property;
                    //   assign null placeholder, resolve after bean construction
                    buffer.assignParameter(creatorProp, null);
                    BeanReferring referring = handleUnresolvedReference(ctxt,
                            creatorProp, buffer, reference);
                    if (referrings == null) {
                        referrings = new ArrayList<>();
                    }
                    referrings.add(referring);
                }
                continue;
            }

            // regular property? needs buffering
            int ix = _propNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propsByIndex[ix];
                // [databind#5969]: must honor active view here too -- otherwise
                // setterless/merging collection properties hidden by view can be
                // populated via the buffering path below.
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                // [databind#3724]: Special handling because Records' ignored creator props
                // weren't removed (to help in creating constructor-backed PropertyCreator)
                // so they ended up in _beanProperties, unlike POJO (whose ignored
                // props are removed)
                // [databind#3938]: except if it's MethodProperty
                if (!_beanType.isRecordType() || (prop instanceof MethodProperty)) {
                    // 12-Aug-2025, tatu: [databind#5237] Mergeable properties need
                    //    special handling: must defer deserialization until POJO
                    //    is constructed.
                    if (prop.isMerging()) {
                        TokenBuffer tb = ctxt.bufferForInputBuffering(p);
                        tb.copyCurrentStructure(p);
                        buffer.bufferMergingProperty(prop, tb);
                        continue;
                    }
                    try {
                        buffer.bufferProperty(prop, _deserializeWithErrorWrapping(p, ctxt, prop, propName));
                    } catch (UnresolvedForwardReference reference) {
                        // 14-Jun-2016, tatu: As per [databind#1261], looks like we need additional
                        //    handling of forward references here. Not exactly sure why existing
                        //    facilities did not cover, but this does appear to solve the problem
                        BeanReferring referring = handleUnresolvedReference(ctxt,
                                prop, buffer, reference);
                        if (referrings == null) {
                            referrings = new ArrayList<>();
                        }
                        referrings.add(referring);
                    }
                    continue;
                }
            }

            // [databind#5865] Things marked as ignorable should not be passed to any setter
            if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // "any property"?
            if (_anySetter != null) {
                if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                    continue;
                }
                _bufferAnyProperty(p, ctxt, buffer, propName);
                continue;
            }
            // 29-Mar-2021, tatu: [databind#3082] May skip collection if we know
            //    they'd just get ignored (note: any-setter handled above; unwrapped
            //    properties also separately handled). Covers `_ignoreAllUnknown` and
            //    [databind#5897] (final type, no handlers, `FAIL_ON_UNKNOWN_PROPERTIES` off).
            if (skipUnknown) {
                // 22-Aug-2021, tatu: [databind#3252] must ensure we do skip the whole value
                p.skipChildren();
                continue;
            }
            // Ok then, let's collect the whole field; name and value
            if (unknown == null) {
                unknown = ctxt.bufferForInputBuffering(p);
            }
            unknown.writeName(propName);
            unknown.copyCurrentStructure(p);
        }

        // [databind#6357]: loop also ends on unexpected token; bean only to be
        // built after actual END_OBJECT
        if (t != JsonToken.END_OBJECT) {
            return _handleUnexpectedWithin(p, ctxt, null);
        }

        // We hit END_OBJECT, so:
        Object bean;
        try {
            bean = creator.build(ctxt, buffer);
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);
        }

        // [databind#1516]: Inject back references for managed reference creator properties
        if (creator.hasManagedReferenceProperties()) {
            for (SettableBeanProperty prop : creator.properties()) {
                if (prop instanceof ManagedReferenceProperty managedProp) {
                    Object value = buffer.getParameter(ctxt, prop);
                    if (value != null) {
                        managedProp.set(ctxt, bean, value);
                    }
                }
            }
        }

        // [databind#5980]: Do NOT assign current value here. With property-based
        //   creators the bean only exists after the closing END_OBJECT has been
        //   consumed -- by which point the stream-read context has already been
        //   popped back to the *enclosing* value. Assigning here would therefore
        //   clobber the enclosing value's `currentValue()` (it can never reach the
        //   bean's own, already-closed scope), breaking custom deserializers of
        //   later sibling properties that rely on `JsonParser.currentValue()`.

        // [databind#4938] Since 2.19, allow returning `null` from creator,
        //  but if so, need to skip all possibly relevant content
        if (bean == null) {
            _handleNullFromPropsBasedCreator(null, ctxt, unknown, referrings);
            return null;
        }

        // 13-Apr-2020, tatu: [databind#2678] need to handle injection here
        if (_injectables != null) {
            injectValues(ctxt, bean);
        }

        if (referrings != null) {
            for (BeanReferring referring : referrings) {
               referring.setBean(bean);
            }
        }
        if (unknown != null) {
            // polymorphic?
            if (bean.getClass() != _beanType.getRawClass()) { // lgtm [java/dereferenced-value-may-be-null]
                return handlePolymorphic(null, ctxt, bean, unknown);
            }
            // no, just some extra unknown properties
            return handleUnknownProperties(ctxt, bean, unknown);
        }
        return bean;
    }

    private BeanReferring handleUnresolvedReference(DeserializationContext ctxt,
            SettableBeanProperty prop, PropertyValueBuffer buffer,
            UnresolvedForwardReference reference)
        throws DatabindException
    {
        BeanReferring referring = new BeanReferring(ctxt, reference,
                prop.getType(), buffer, prop);
        reference.getRoid().appendReferring(referring);
        return referring;
    }

    /**
     * @deprecated Since 3.3 use
     *   {@link #_deserializeWithErrorWrapping(JsonParser, DeserializationContext, SettableBeanProperty, String)}
     */
    @Deprecated // since 3.3
    protected final Object _deserializeWithErrorWrapping(JsonParser p,
            DeserializationContext ctxt, SettableBeanProperty prop)
        throws DatabindException
    {
        return _deserializeWithErrorWrapping(p, ctxt, prop,
                _failedPropertyName(p.currentName(), prop));
    }

    /**
     * @since 3.3
     */
    protected final Object _deserializeWithErrorWrapping(JsonParser p,
            DeserializationContext ctxt, SettableBeanProperty prop, String inputName)
        throws DatabindException
    {
        try {
            return prop.deserialize(p, ctxt);
        } catch (Exception e) {
            throw wrapAndThrow(e, _beanType.getRawClass(), inputName, ctxt);
        }
    }

    /**
     * Helper method called for rare case of pointing to {@link JsonToken#VALUE_NULL}
     * token. While this is most often an erroneous condition, there is one specific
     * case with XML handling where polymorphic type with no properties is exposed
     * as such, and should be handled same as empty Object.
     */
    protected Object deserializeFromNull(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // 17-Dec-2015, tatu: Highly specialized case, mainly to support polymorphic
        //   "empty" POJOs deserialized from XML, where empty XML tag synthesizes a
        //   `VALUE_NULL` tokens
        /*
        if (p.canSynthesizeNulls()) {
            TokenBuffer tb = ctxt.bufferForInputBuffering(p);
            tb.writeEndObject();
            JsonParser p2 = tb.asParser(ctxt, p);
            p2.nextToken(); // to point to END_OBJECT
            // note: don't have ObjectId to consider at this point, so:
            Object ob = _useVanillaProcessing(ctxt) ? _vanillaDeserialize(p2, ctxt, JsonToken.END_OBJECT)
                    : deserializeFromObject(p2, ctxt);
            p2.close();
            tb.close();
            return ob;
        }
        */
        return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
    }

    @Override
    protected Object _deserializeFromArray(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        // note: cannot call `_delegateDeserializer()` since order reversed here:
        ValueDeserializer<Object> delegateDeser = _arrayDelegateDeserializer;
        // fallback to non-array delegate
        if ((delegateDeser != null) || ((delegateDeser = _delegateDeserializer) != null)) {
            Object bean = _valueInstantiator.createUsingArrayDelegate(ctxt,
                    delegateDeser.deserialize(p, ctxt));
            if (_injectables != null) {
                injectValues(ctxt, bean);
            }
            return bean;
        }
        final CoercionAction act = _findCoercionFromEmptyArray(ctxt);
        final boolean unwrap = ctxt.isEnabled(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);

        if (unwrap || (act != CoercionAction.Fail)) {
            JsonToken unwrappedToken = p.nextToken();
            if (unwrappedToken == JsonToken.END_ARRAY) {
                switch (act) {
                case AsEmpty:
                    return getEmptyValue(ctxt);
                case AsNull:
                case TryConvert:
                    return getNullValue(ctxt);
                default:
                }
                return ctxt.handleUnexpectedToken(getValueType(ctxt), JsonToken.START_ARRAY, p, null);
            }
            if (unwrap) {
                // 23-Aug-2022, tatu: To prevent unbounded nested arrays, we better
                //   check there is NOT another START_ARRAY lurking there..
                final Object value;
                if (unwrappedToken == JsonToken.START_ARRAY) {
                    JavaType targetType = getValueType(ctxt);
                    value = ctxt.handleUnexpectedToken(targetType, JsonToken.START_ARRAY, p,
"Cannot deserialize value of type %s from deeply-nested Array: only single wrapper allowed with `%s`",
                            ClassUtil.getTypeDescription(targetType),
                                    "DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS");
                } else {
                    value = deserialize(p, ctxt);
                }
                _verifyEndArrayForSingle(p, ctxt);
                return value;
            }
            // 15-Nov-2022, tatu: ... we probably should pass original `JsonToken.START_ARRAY`
            //     as unexpected token, since `p` now points to `unwrappedToken` instead...
        }
        return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
    }

    /*
    /**********************************************************************
    /* Deserializing when we have to consider an active View
    /**********************************************************************
     */

    protected final Object deserializeWithView(JsonParser p, DeserializationContext ctxt,
            Object bean, Class<?> activeView)
        throws JacksonException
    {
        for (int ix = p.currentNameMatch(_propNameMatcher); ; ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) {
                p.nextToken();
                SettableBeanProperty prop = _propsByIndex[ix];
                if (!prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    prop.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix != PropertyNameMatcher.MATCH_END_OBJECT) {
                if (ix != PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                    return _handleUnexpectedWithin(p, ctxt, bean);
                }
                p.nextToken();
                handleUnknownVanilla(p, ctxt, bean, p.currentName());
                continue;
            }
            return bean;
        }
    }

    /*
    /**********************************************************************
    /* Handling for cases where we have "unwrapped" values
    /**********************************************************************
     */

    /**
     * Method called when there are declared "unwrapped" properties
     * which need special handling
     */
    @SuppressWarnings("resource")
    protected Object deserializeWithUnwrapped(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        if (_delegateDeserializer != null) {
            return _valueInstantiator.createUsingDelegate(ctxt, _delegateDeserializer.deserialize(p, ctxt));
        }
        if (_propertyBasedCreator != null) {
            return deserializeUsingPropertyBasedWithUnwrapped(p, ctxt);
        }
        TokenBuffer tokens = ctxt.bufferForInputBuffering(p);
        tokens.writeStartObject();
        final Object bean = _valueInstantiator.createUsingDefault(ctxt);

        // [databind#631]: Assign current value, to be accessible by custom serializers
        p.assignCurrentValue(bean);

        if (_injectables != null) {
            injectValuesBeforeInput(ctxt, bean);
        }
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        boolean hasUnwrappedContent = false;

        for (int ix = p.currentNameMatch(_propNameMatcher); ; ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) { // common case
                p.nextToken();
                SettableBeanProperty prop = _propsByIndex[ix];
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    prop.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                break;
            }
            if (ix == PropertyNameMatcher.MATCH_ODD_TOKEN) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            final String propName = p.currentName();
            p.nextToken();
            // 29-Nov-2016, tatu: probably should try to avoid sending content
            //    both to any setter AND buffer... but, for now, the only thing
            //    we can do.
            // 19-Dec-2025: [databind#650] We can now distinguish the cases
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable,
            //    so that @JsonIgnore on outer getter doesn't block unwrapped inner property
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName, _ignorableProps)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
                continue;
            }
            // Things marked as ignorable should not be passed to any setter
            if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, bean, propName);
                continue;
            }
            // how about any setter? We'll get copies but...
            if (_anySetter == null) {
                handleUnknownVanilla(p, ctxt, bean, propName);
                continue;
            }
            if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                continue;
            }
            // Need to copy to a separate buffer first
            TokenBuffer b2 = ctxt.bufferAsCopyOfValue(p);
            tokens.writeName(propName);
            tokens.append(b2);
            try {
                _anySetter.deserializeAndSet(b2.asParserOnFirstToken(ctxt), ctxt, bean, propName);
            } catch (Exception e) {
                throw wrapAndThrow(e, bean, propName, ctxt);
            }
        }
        tokens.writeEndObject();
        _unwrappedPropertyHandler.processUnwrapped(p, ctxt, bean, tokens, hasUnwrappedContent);
        return bean;
    }

    @SuppressWarnings("resource")
    protected Object deserializeWithUnwrapped(JsonParser p, DeserializationContext ctxt,
            Object bean)
        throws JacksonException
    {
        JsonToken t = p.currentToken();
        if (t == JsonToken.START_OBJECT) {
            t = p.nextToken();
        }
        TokenBuffer tokens = ctxt.bufferForInputBuffering(p);
        tokens.writeStartObject();
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        boolean hasUnwrappedContent = false;

        for (int ix = p.currentNameMatch(_propNameMatcher); ; ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) { // common case
                p.nextToken();
                SettableBeanProperty prop = _propsByIndex[ix];
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    prop.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                break;
            }
            if (ix == PropertyNameMatcher.MATCH_ODD_TOKEN) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            final String propName = p.currentName();
            p.nextToken();
            // 19-Dec-2025: [databind#650] We can now distinguish the cases
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName, _ignorableProps)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
            } else if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, bean, propName);
            } else if (_anySetter == null) {
                handleUnknownVanilla(p, ctxt, bean, propName);
            } else if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                ; // any-setter not visible in active view: value skipped
            } else {
                // Need to copy to a separate buffer first
                TokenBuffer b2 = ctxt.bufferAsCopyOfValue(p);
                tokens.writeName(propName);
                tokens.append(b2);
                try {
                    _anySetter.deserializeAndSet(b2.asParserOnFirstToken(ctxt), ctxt, bean, propName);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, propName, ctxt);
                }
            }
        }
        tokens.writeEndObject();
        _unwrappedPropertyHandler.processUnwrapped(p, ctxt, bean, tokens, hasUnwrappedContent);
        return bean;
    }

    @SuppressWarnings("resource")
    protected Object deserializeUsingPropertyBasedWithUnwrapped(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // 01-Dec-2016, tatu: Note: This IS legal to call, but only when unwrapped
        //    value itself is NOT passed via `CreatorProperty` (which isn't supported).
        //    Ok however to pass via setter or field.

        final PropertyBasedCreator creator = _propertyBasedCreator;
        // [databind#6689]: any-setter may be a Creator parameter
        PropertyValueBuffer buffer = (_anySetter != null)
            ? creator.startBuildingWithAnySetter(p, ctxt, _objectIdReader, _anySetter, false)
            : creator.startBuilding(p, ctxt, _objectIdReader, false);

        TokenBuffer tokens = ctxt.bufferForInputBuffering(p);
        tokens.writeStartObject();

        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        boolean hasUnwrappedContent = false;
        JsonToken t = p.currentToken();
        for (; t == JsonToken.PROPERTY_NAME; t = p.nextToken()) {
            String propName = p.currentName();
            p.nextToken(); // to point to value
            // creator property?
            final SettableBeanProperty creatorProp = creator.findCreatorProperty(propName);
            // Object Id property?
            if (buffer.readIdProperty(propName) && creatorProp == null) {
                continue;
            }

            if (creatorProp != null) {
                // [databind#5971]: must honor active view here too
                if (activeView != null && !creatorProp.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, creatorProp, activeView);
                    continue;
                }
                // [databind#1381]: if useInput=FALSE, skip deserialization from input
                if (creatorProp.isInjectionOnly()) {
                    // Skip the input value, will be injected later in PropertyValueBuffer
                    p.skipChildren();
                    continue;
                }
                // Last creator property to set?
                // [databind#4690] cannot quit early as optimization any more
                // if (buffer.assignParameter(creatorProp, value)) { ... build ... }
                buffer.assignParameter(creatorProp,
                        _deserializeWithErrorWrapping(p, ctxt, creatorProp, propName));

                continue;
            }
            // regular property? needs buffering
            int ix = _propNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propsByIndex[ix];
                // [databind#5969]: must honor active view here too
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                buffer.bufferProperty(prop, _deserializeWithErrorWrapping(p, ctxt, prop, propName));
                continue;
            }
            // 29-Nov-2016, tatu: probably should try to avoid sending content
            //    both to any setter AND buffer... but, for now, the only thing
            //    we can do.
            // 19-Dec-2025: [databind#650] We can now distinguish the cases
            // but... others should be passed to unwrapped property deserializers
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable,
            //    so that @JsonIgnore on outer getter doesn't block unwrapped inner property
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName, _ignorableProps)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
            } else if (_isIgnoredName(propName)) {
                // [databind#6115] Things marked as ignorable should not be passed to any setter
                handleIgnoredProperty(p, ctxt, handledType(), propName);
            } else if (_anySetter == null) {
                // [databind#650]: priority: @JsonIgnoreProperties > FAIL_ON_UNKNOWN_PROPERTIES
                if (_ignoreAllUnknown) {
                    p.skipChildren();
                } else if (ctxt.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)) {
                    throw UnrecognizedPropertyException.from(p, handledType(), propName, getKnownPropertyNames());
                } else {
                    p.skipChildren();
                }
            } else if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                ; // any-setter not visible in active view: value skipped
            } else {
                // Need to copy to a separate buffer first
                TokenBuffer b2 = ctxt.bufferAsCopyOfValue(p);
                tokens.writeName(propName);
                tokens.append(b2);
                _bufferAnyProperty(b2.asParserOnFirstToken(ctxt), ctxt, buffer, propName);
            }
        }

        // [databind#6357]: loop also ends on unexpected token; must not finalize
        // buffered properties
        if (t != JsonToken.END_OBJECT) {
            return _handleUnexpectedWithin(p, ctxt, null);
        }

        tokens.writeEndObject();

        // We could still have some not-yet-set creator properties that are unwrapped.
        // These have to be processed last, because 'tokens' contains all properties
        // that remain after regular deserialization.
        buffer = _unwrappedPropertyHandler.processUnwrappedCreatorProperties(p, ctxt, buffer, tokens);

        // We hit END_OBJECT, so:
        Object bean;
        try {
            bean = creator.build(ctxt, buffer);
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);
        }
        // [databind#5980]: Do NOT assign current value here -- see explanation in
        //   `_deserializeUsingPropertyBased()`: bean only exists after END_OBJECT has
        //   been consumed, so assigning here would clobber the *enclosing* value.

        // [databind#4938] Since 2.19, allow returning `null` from creator,
        //  but if so, need to skip all possibly relevant content
        if (bean == null) {
            // no "referrings" here either:
            _handleNullFromPropsBasedCreator(p, ctxt, null, null);
            return null;
        }
        if (bean.getClass() != _beanType.getRawClass()) {
            return ctxt.reportInputMismatch(_beanType,
                    "Cannot create polymorphic instances with unwrapped values");
        }
        return _unwrappedPropertyHandler.processUnwrapped(p, ctxt, bean, tokens, hasUnwrappedContent);
    }

    /*
    /**********************************************************************
    /* Handling for cases where we have property/-ies with external type id
    /**********************************************************************
     */

    protected Object deserializeWithExternalTypeId(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        if (_propertyBasedCreator != null) {
            return deserializeUsingPropertyBasedWithExternalTypeId(p, ctxt);
        }
        if (_delegateDeserializer != null) {
            /* 24-Nov-2015, tatu: Use of delegating creator needs to have precedence, and basically
             *   external type id handling just has to be ignored, as they would relate to target
             *   type and not delegate type. Whether this works as expected is another story, but
             *   there's no other way to really mix these conflicting features.
             */
            return _valueInstantiator.createUsingDelegate(ctxt,
                    _delegateDeserializer.deserialize(p, ctxt));
        }

        return deserializeWithExternalTypeId(p, ctxt, _valueInstantiator.createUsingDefault(ctxt));
    }

    protected Object deserializeWithExternalTypeId(JsonParser p, DeserializationContext ctxt,
            Object bean)
        throws JacksonException
    {
        return _deserializeWithExternalTypeId(p, ctxt, bean, _externalTypeIdHandler.start());
    }

    protected Object _deserializeWithExternalTypeId(JsonParser p, DeserializationContext ctxt,
            Object bean, ExternalTypeHandler ext)
        throws JacksonException
    {
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        for (int ix = p.currentNameMatch(_propNameMatcher); ; ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) { // normal case
                SettableBeanProperty prop = _propsByIndex[ix];
                JsonToken t = p.nextToken();
                // [JACKSON-831]: may have property AND be used as external type id:
                // [databind#1329]: if so, and visible=false, skip setting on bean
                if ((t != null) && t.isScalarValue()
                        && ext.handleTypePropertyValue(p, ctxt, p.currentName(), bean)) {
                    continue;
                }
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    prop.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                break;
            }
            if (ix != PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            // ignorable things should be ignored
            final String propName = p.currentName();
            p.nextToken();
            if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, bean, propName);
                continue;
            }
            // but others are likely to be part of external type id thingy...
            if (ext.handlePropertyValue(p, ctxt, propName, bean)) {
                continue;
            }
            // if not, the usual fallback handling:
            if (_anySetter != null) {
                if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                    continue;
                }
                try {
                    _anySetter.deserializeAndSet(p, ctxt, bean, propName);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, propName, ctxt);
                }
                continue;
            }
            // Unknown: let's call handler method
            handleUnknownProperty(p, ctxt, bean, p.currentName());
        }
        // and when we get this far, let's try finalizing the deal:
        return ext.complete(p, ctxt, bean);
    }

    /**
     * Deserialization method for beans that have {@code @JsonWrapped} properties.
     * Creates a new bean instance via the default constructor and delegates to
     * {@link #_deserializeWithWrapped(JsonParser, DeserializationContext, Object)}.
     */
    protected Object deserializeWithWrapped(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        final Object bean = _valueInstantiator.createUsingDefault(ctxt);
        p.assignCurrentValue(bean);
        if (_injectables != null) {
            injectValues(ctxt, bean);
        }
        return _deserializeWithWrapped(p, ctxt, bean);
    }

    /**
     * Updating deserialization method (used by {@code readerForUpdating} / {@code updateValue})
     * for beans with {@code @JsonWrapped} properties.
     */
    protected Object deserializeWithWrapped(JsonParser p, DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        if (p.isExpectedStartObjectToken()) {
            if (p.nextToken() == JsonToken.END_OBJECT) {
                return bean;
            }
        } else if (!p.hasTokenId(JsonTokenId.ID_PROPERTY_NAME)) {
            return bean;
        }
        return _deserializeWithWrapped(p, ctxt, bean);
    }

    private Object _deserializeWithWrapped(JsonParser p, DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        for (int ix = p.currentNameMatch(_propNameMatcher); ;
                ix = p.nextNameMatch(_propNameMatcher)) {
            if (ix >= 0) {
                // Known regular property
                p.nextToken();
                SettableBeanProperty prop = _propsByIndex[ix];
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                try {
                    prop.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, prop.getName(), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                break;
            }
            if (ix == PropertyNameMatcher.MATCH_ODD_TOKEN) {
                return _handleUnexpectedWithin(p, ctxt, bean);
            }
            // MATCH_UNKNOWN_NAME — check if it's a wrapper name
            String propName = p.currentName();
            p.nextToken();

            Map<String, SettableBeanProperty> innerGroup = _wrappedPropertyHandler.findGroup(propName);
            if (innerGroup != null) {
                _deserializeWrappedGroup(p, ctxt, bean, propName, innerGroup, activeView);
                continue;
            }
            handleUnknownVanilla(p, ctxt, bean, propName);
        }
        return bean;
    }

    private void _deserializeWrappedGroup(JsonParser p, DeserializationContext ctxt,
            Object bean, String wrapperName, Map<String, SettableBeanProperty> innerGroup,
            Class<?> activeView)
        throws JacksonException
    {
        JsonToken t = p.currentToken();
        if (t == JsonToken.VALUE_NULL) {
            return;
        }
        if (t != JsonToken.START_OBJECT) {
            ctxt.reportInputMismatch(handledType(),
                "Expected JSON Object for wrapped property group '%s', got %s",
                wrapperName, t);
            return;
        }
        p.assignCurrentValue(bean);

        String innerName;
        while ((innerName = p.nextName()) != null) {
            p.nextToken();
            SettableBeanProperty innerProp = _wrappedPropertyHandler.findInnerProperty(innerGroup, innerName);
            if (innerProp != null) {
                if (activeView != null && !innerProp.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, innerProp, activeView);
                    continue;
                }
                try {
                    innerProp.deserializeAndSet(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, innerName, ctxt);
                }
            } else {
                handleUnknownVanilla(p, ctxt, bean, innerName);
                // Defensive: ensure parser advances if a custom DeserializationProblemHandler
                // handled the property without consuming a structured value.
                p.skipChildren();
            }
        }
        if (p.currentToken() != JsonToken.END_OBJECT) {
            ctxt.reportWrongTokenException(this, JsonToken.END_OBJECT,
                "Expected END_OBJECT after wrapped group '%s'", wrapperName);
        }
    }

    @SuppressWarnings("resource")
    protected Object deserializeUsingPropertyBasedWithExternalTypeId(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        final ExternalTypeHandler ext = _externalTypeIdHandler.start();
        final PropertyBasedCreator creator = _propertyBasedCreator;
        PropertyValueBuffer buffer = creator.startBuilding(p, ctxt, _objectIdReader, false);
        // [databind#5958]: capture active view so type-ID properties respect @JsonView restrictions
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        for (JsonToken t = p.currentToken(); t == JsonToken.PROPERTY_NAME; t = p.nextToken()) {
            String propName = p.currentName();
            t = p.nextToken(); // to point to value
            // creator property?
            final SettableBeanProperty creatorProp = creator.findCreatorProperty(propName);
            // Object Id property?
            if (buffer.readIdProperty(propName) && creatorProp == null) {
                continue;
            }
            if (creatorProp != null) {
                // [databind#5971]: must honor active view here too
                if (activeView != null && !creatorProp.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, creatorProp, activeView);
                    continue;
                }
                // [databind#1381]: if useInput=FALSE, skip deserialization from input
                if (creatorProp.isInjectionOnly()) {
                    // Skip the input value, will be injected later in PropertyValueBuffer
                    p.skipChildren();
                    continue;
                }
                // first: let's check to see if this might be part of value with external type id:
                // 11-Sep-2015, tatu: Important; do NOT pass buffer as last arg, but null,
                //   since it is not the bean
                if (!ext.handlePropertyValue(p, ctxt, propName, null)) {
                    // Last creator property to set?
                    // [databind#4690] cannot quit early as optimization any more
                    // if (buffer.assignParameter(creatorProp, value)) { ... build ... }
                    buffer.assignParameter(creatorProp,
                            _deserializeWithErrorWrapping(p, ctxt, creatorProp, propName));
                }
                continue;
            }
            // regular property? needs buffering
            int ix = _propNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propsByIndex[ix];
                // [databind#5958]: check view before storing external type ID so that a
                // view-restricted type discriminator is not processed in other views.
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                // [databind#3045]: may have property AND be used as external type id:
                // [databind#1329]: if so, and visible=false, skip buffering
                if ((t != null) && t.isScalarValue()
                        && ext.handleTypePropertyValue(p, ctxt, propName, null)) {
                    continue;
                }
                buffer.bufferProperty(prop, prop.deserialize(p, ctxt));
                continue;
            }
            // [databind#6243]: Creator property not found above is one to ignore; must not
            // be passed to external type id handling (but other ignored names, like type id, are)
            if (creator.hasCreatorProperty(propName)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // external type id (or property that depends on it)?
            if (ext.handlePropertyValue(p, ctxt, propName, null)) {
                continue;
            }
            // Things marked as ignorable should not be passed to any setter
            if (_isIgnoredName(propName)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // "any property"?
            if (_anySetter != null) {
                if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                    continue;
                }
                buffer.bufferAnyProperty(_anySetter, propName, p, ctxt);
                continue;
            }
            // Unknown: let's call handler method
            handleUnknownProperty(p, ctxt, _valueClass, propName);
        }
        // [databind#6357]: loop also ends on unexpected token
        if (!p.hasToken(JsonToken.END_OBJECT)) {
            return _handleUnexpectedWithin(p, ctxt, null);
        }
        // We hit END_OBJECT; resolve the pieces:
        try {
            return ext.complete(p, ctxt, buffer, creator);
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);
        }
    }

    protected void _handleNullFromPropsBasedCreator(JsonParser p, DeserializationContext ctxt,
            TokenBuffer unknown, List<BeanReferring> referrings)
    {
        if (p != null) {
            JsonToken t = p.currentToken();
            while (t == JsonToken.PROPERTY_NAME) {
                p.nextToken();
                p.skipChildren();
                t = p.nextToken();
            }
        }
        if (unknown != null) { // nope, just extra unknown stuff...
            handleUnknownProperties(ctxt, null, unknown);
        }
        if (referrings != null) {
            for (BeanReferring referring : referrings) {
               referring.setBean(null);
            }
        }
    }

    /**
     * Method called if an unexpected token (other then {@code JsonToken.PROPERTY_NAME})
     * is found after POJO has been instantiated and partially bound; or,
     * with Creator-based construction, before instantiation
     * (in which case {@code bean} is {@code null}).
     *
     * @since 3.0
     */
    protected Object _handleUnexpectedWithin(JsonParser p,
            DeserializationContext ctxt, Object bean) throws JacksonException
    {
        return _reportUnexpectedWithinObject(p, ctxt);
    }

    static class BeanReferring extends Referring
    {
        private final DeserializationContext _context;
        private final SettableBeanProperty _prop;
        private Object _bean;

        // [databind#3030]: Store resolved value for deferred application
        private Object _resolvedValue;

        BeanReferring(DeserializationContext ctxt, UnresolvedForwardReference ref,
                JavaType valueType, PropertyValueBuffer buffer, SettableBeanProperty prop)
        {
            super(ref, valueType);
            _context = ctxt;
            _prop = prop;
        }

        public void setBean(Object bean) {
            _bean = bean;
            // [databind#6325]: `null` bean means creator returned `null` ([databind#4938]):
            // there is no bean to apply the reference to, so discard instead of failing
            if (bean == null) {
                _resolvedValue = null;
                return;
            }
            // [databind#3030]: Apply deferred forward reference resolution
            if (_resolvedValue != null) {
                _prop.set(_context, _bean, _resolvedValue);
                _resolvedValue = null;
            }
        }

        @Override
        public void handleResolvedForwardReference(DeserializationContext ctxt,
                Object id, Object value)
        {
            if (_bean == null) {
                // [databind#3030]: Defer: bean not yet available (e.g. due to injectable constructor params)
                _resolvedValue = value;
            } else {
                _prop.set(ctxt, _bean, value);
            }
        }
    }
}
