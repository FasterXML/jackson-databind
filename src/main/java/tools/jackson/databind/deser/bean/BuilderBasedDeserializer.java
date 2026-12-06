package tools.jackson.databind.deser.bean;

import java.util.*;

import tools.jackson.core.*;
import tools.jackson.core.sym.PropertyNameMatcher;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.deser.BeanDeserializerBuilder;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.impl.ExternalTypeHandler;
import tools.jackson.databind.deser.impl.ObjectIdReader;
import tools.jackson.databind.deser.impl.UnwrappedPropertyHandler;
import tools.jackson.databind.introspect.AnnotatedMethod;
import tools.jackson.databind.introspect.BeanPropertyDefinition;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.util.IgnorePropertiesUtil;
import tools.jackson.databind.util.NameTransformer;
import tools.jackson.databind.util.TokenBuffer;

/**
 * Class that handles deserialization using a separate
 * Builder class, which is used for data binding and
 * produces actual deserialized value at the end
 * of data binding.
 *<p>
 * Note on implementation: much of code has been copied from
 * {@link BeanDeserializer}; there may be opportunities to
 * refactor this in future.
 */
public class BuilderBasedDeserializer
    extends BeanDeserializerBase
{
    protected final AnnotatedMethod _buildMethod;

    /**
     * Type that the builder will produce, target type; as opposed to
     * `handledType()` which refers to Builder class.
     */
    protected final JavaType _targetType;

    private NameTransformer _valuePropertyNameTransformer = NameTransformer.NOP;
    private transient volatile Set<String> _requiredValuePropertyNames;

    // @since 3.0
    protected PropertyNameMatcher _propertyNameMatcher;

    // @since 3.0
    protected SettableBeanProperty[] _propertiesByIndex;

    /**
     * State marker we need in order to avoid infinite recursion for some cases
     * (not very clean, alas, but has to do for now)
     */
    private volatile transient NameTransformer _currentlyTransforming;

    /*
    /**********************************************************************
    /* Life-cycle, construction, initialization
    /**********************************************************************
     */

    public BuilderBasedDeserializer(BeanDeserializerBuilder builder,
            BeanDescription.Supplier beanDescRef, JavaType targetType,
            BeanPropertyMap properties, Map<String, SettableBeanProperty> backRefs,
            Set<String> ignorableProps, boolean ignoreAllUnknown,
            Set<String> includableProps,
            boolean hasViews)
    {
        super(builder, beanDescRef, properties, backRefs,
                ignorableProps, ignoreAllUnknown, includableProps, hasViews);
        _targetType = targetType;
        _buildMethod = builder.getBuildMethod();
    }

    /**
     * Copy-constructor that can be used by sub-classes to allow
     * copy-on-write styling copying of settings of an existing instance.
     */
    protected BuilderBasedDeserializer(BuilderBasedDeserializer src)
    {
        this(src, src._ignoreAllUnknown);
    }

    protected BuilderBasedDeserializer(BuilderBasedDeserializer src, boolean ignoreAllUnknown)
    {
        super(src, ignoreAllUnknown);
        _buildMethod = src._buildMethod;
        _targetType = src._targetType;
        _valuePropertyNameTransformer = src._valuePropertyNameTransformer;
        _propertyNameMatcher = src._propertyNameMatcher;
        _propertiesByIndex = src._propertiesByIndex;
    }

    protected BuilderBasedDeserializer(BuilderBasedDeserializer src,
            UnwrappedPropertyHandler unwrapHandler, PropertyBasedCreator pbCreator,
            BeanPropertyMap renamedProperties, boolean ignoreAllUnknown
    ) {
        super(src, unwrapHandler, pbCreator, renamedProperties, ignoreAllUnknown);
        _buildMethod = src._buildMethod;
        _targetType = src._targetType;
        _valuePropertyNameTransformer = src._valuePropertyNameTransformer;
        _propertyNameMatcher = _beanProperties.getNameMatcher();
        _propertiesByIndex = _beanProperties.getNameMatcherProperties();
    }

    public BuilderBasedDeserializer(BuilderBasedDeserializer src, ObjectIdReader oir) {
        super(src, oir);
        _buildMethod = src._buildMethod;
        _targetType = src._targetType;
        _valuePropertyNameTransformer = src._valuePropertyNameTransformer;
        _propertyNameMatcher = src._propertyNameMatcher;
        _propertiesByIndex = src._propertiesByIndex;
    }

    public BuilderBasedDeserializer(BuilderBasedDeserializer src, Set<String> ignorableProps) {
        this(src, ignorableProps, src._includableProps);
    }

    public BuilderBasedDeserializer(BuilderBasedDeserializer src, Set<String> ignorableProps, Set<String> includableProps) {
        super(src, ignorableProps, includableProps);
        _buildMethod = src._buildMethod;
        _targetType = src._targetType;
        _valuePropertyNameTransformer = src._valuePropertyNameTransformer;
        _propertyNameMatcher = src._propertyNameMatcher;
        _propertiesByIndex = src._propertiesByIndex;
    }

    public BuilderBasedDeserializer(BuilderBasedDeserializer src, BeanPropertyMap props) {
        super(src, props);
        _buildMethod = src._buildMethod;
        _targetType = src._targetType;
        _valuePropertyNameTransformer = src._valuePropertyNameTransformer;
        _propertyNameMatcher = _beanProperties.getNameMatcher();
        _propertiesByIndex = _beanProperties.getNameMatcherProperties();
    }

    @Override
    Set<String> _defaultRequiredPropertyNames(DeserializationContext ctxt) {
        Set<String> required = _requiredValuePropertyNames;
        if (required != null) {
            return required;
        }
        BeanDescription value = ctxt.introspectBeanDescriptionForCreation(_targetType);
        required = new HashSet<>();
        for (BeanPropertyDefinition property : value.findProperties()) {
            if (property.isRequired()) {
                required.add(_valuePropertyNameTransformer.transform(property.getName()));
            }
        }
        required = Set.copyOf(required);
        _requiredValuePropertyNames = required;
        return required;
    }

    @Override
    protected void initNameMatcher(DeserializationContext ctxt) {
        _beanProperties.initMatcher(ctxt.tokenStreamFactory());
        _propertyNameMatcher = _beanProperties.getNameMatcher();
        _propertiesByIndex = _beanProperties.getNameMatcherProperties();
    }

    @Override
    public ValueDeserializer<Object> unwrappingDeserializer(DeserializationContext ctxt,
            NameTransformer transformer)
    {
        // main thing really is to just enforce ignoring of unknown properties; since
        // there may be multiple unwrapped values and properties for all may be interleaved...
        if (_currentlyTransforming == transformer) {
            return this;
        }
        _currentlyTransforming = transformer;
        try {
            UnwrappedPropertyHandler uwHandler = _unwrappedPropertyHandler;
            // delegate further unwraps, if any
            if (uwHandler != null) {
                uwHandler = uwHandler.renameAll(ctxt, transformer);
            }
            PropertyBasedCreator pbCreator = _propertyBasedCreator;
            if (pbCreator != null) {
                pbCreator = pbCreator.renameAll(ctxt, transformer);
            }
            // and handle direct unwrapping as well:
            BeanPropertyMap props = _beanProperties.renameAll(ctxt, transformer);
            BuilderBasedDeserializer unwrapped = new BuilderBasedDeserializer(
                    this, uwHandler, pbCreator, props, true);
            unwrapped._valuePropertyNameTransformer = NameTransformer.chainedTransformer(
                    transformer, _valuePropertyNameTransformer);
            return unwrapped;
        } finally { _currentlyTransforming = null; }
    }

    @Override
    public BeanDeserializerBase withObjectIdReader(ObjectIdReader oir) {
        return new BuilderBasedDeserializer(this, oir);
    }

    @Override
    public BeanDeserializerBase withByNameInclusion(Set<String> ignorableProps,
            Set<String> includableProps) {
        return new BuilderBasedDeserializer(this, ignorableProps, includableProps);
    }

    @Override
    public BeanDeserializerBase withIgnoreAllUnknown(boolean ignoreUnknown) {
        return new BuilderBasedDeserializer(this, ignoreUnknown);
    }

    @Override
    public BeanDeserializerBase withBeanProperties(BeanPropertyMap props) {
        return new BuilderBasedDeserializer(this, props);
    }

    @Override
    protected BeanDeserializerBase asArrayDeserializer() {
        return new BeanAsArrayBuilderDeserializer(this, _targetType,
                _beanProperties.getPrimaryProperties(),
                _buildMethod);
    }

    /*
    /**********************************************************************
    /* ValueDeserializer implementation
    /**********************************************************************
     */

    @Override
    public Boolean supportsUpdate(DeserializationConfig config) {
        // 26-Oct-2016, tatu: No, we can't merge Builder-based POJOs as of now
        return Boolean.FALSE;
    }

    // [databind#5897]: for builder-based deser, polymorphism is determined by what
    // `build()` returns vs the declared target type — the builder class itself may
    // be final while still producing subtypes of a non-final target. Check
    // `_targetType` (built value type) rather than `_beanType` (builder class).
    @Override
    protected boolean _shouldSkipUnknowns(DeserializationContext ctxt) {
        if (_ignoreAllUnknown) {
            return true;
        }
        return _targetType.isFinal()
                && ctxt.getConfig().getProblemHandlers() == null
                && !ctxt.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    protected Object finishBuild(DeserializationContext ctxt, Object builder)
            throws JacksonException
    {
        // As per [databind#777], allow returning builder itself
        if (null == _buildMethod) {
            return builder;
        }
        // [databind#1496]: Object Id resolution may return an already-built target
        // object (not the builder), so skip the build step in that case
        if (!handledType().isInstance(builder)) {
            // Verify it is actually the target type, not some unexpected type
            if (!_targetType.getRawClass().isInstance(builder)) {
                ctxt.reportBadDefinition(_targetType, String.format(
                        "Builder-based deserialization of %s received unexpected type `%s`"
                        + " (expected builder type `%s` or target type `%s`)",
                        _targetType, ClassUtil.classNameOf(builder),
                        ClassUtil.nameOf(handledType()), ClassUtil.getTypeDescription(_targetType)));
            }
            return builder;
        }
        // [databind#1496]: check for pending forward references that would be lost
        // after building (they point to the builder, not the built object)
        if (_objectIdReader != null && ctxt.hasPendingForwardRefsFor(builder)) {
            ctxt.reportBadDefinition(_targetType, String.format(
                    "Cannot resolve forward Object Id references for Builder-based type %s:"
                    + " forward references were registered against the Builder instance,"
                    + " which is discarded after building"
                    + " (forward Object Id references not yet supported with Builder-based deserialization)",
                    ClassUtil.getTypeDescription(_targetType)));
        }
        try {
            Object result = _buildMethod.getMember().invoke(builder, (Object[]) null);
            // [databind#1496]: rebind Object Id from builder to built object
            if (_objectIdReader != null && result != builder) {
                ctxt.updateObjectId(builder, result);
            }
            return result;
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);
        }
    }

    /**
     * Main deserialization method for bean-based objects (POJOs).
     */
    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // common case first:
        if (p.isExpectedStartObjectToken()) {
            if (_useVanillaProcessing(ctxt)) {
                RequiredPropertyParser tracking = _trackRequiredProperties(p, ctxt);
                Object builder = (tracking == null) ? _vanillaDeserialize(p, ctxt)
                        : tracking.read(ctxt, () -> _vanillaDeserialize(tracking, ctxt), handledType());
                return finishBuild(ctxt, builder);
            }
            p.nextToken();
            if (_objectIdReader != null) {
                return finishBuild(ctxt, deserializeWithObjectId(p, ctxt));
            }
            return finishBuild(ctxt, deserializeFromObject(p, ctxt));
        }
        // and then others, generally requiring use of @JsonCreator
        switch (p.currentTokenId()) {
        case JsonTokenId.ID_STRING:
            return finishBuild(ctxt, deserializeFromString(p, ctxt));
        case JsonTokenId.ID_NUMBER_INT:
            return finishBuild(ctxt, deserializeFromNumber(p, ctxt));
        case JsonTokenId.ID_NUMBER_FLOAT:
            return finishBuild(ctxt, deserializeFromDouble(p, ctxt));
        case JsonTokenId.ID_EMBEDDED_OBJECT:
            return p.getEmbeddedObject();
        case JsonTokenId.ID_TRUE:
        case JsonTokenId.ID_FALSE:
            return finishBuild(ctxt, deserializeFromBoolean(p, ctxt));
        case JsonTokenId.ID_START_ARRAY:
            // these only work if there's a (delegating) creator, or UNWRAP_SINGLE_ARRAY
            // [databind#2608]: Do NOT call `finishBuild()` as method implements it
            return _deserializeFromArray(p, ctxt);
        case JsonTokenId.ID_PROPERTY_NAME:
        case JsonTokenId.ID_END_OBJECT:
            if (_objectIdReader != null) {
                return finishBuild(ctxt, deserializeWithObjectId(p, ctxt));
            }
            return finishBuild(ctxt, deserializeFromObject(p, ctxt));
        default:
        }
        return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
    }

    /**
     * Secondary deserialization method, called in cases where POJO
     * instance is created as part of deserialization, potentially
     * after collecting some or all of the properties to set.
     *<p>
     * For Builder-based deserialization, this is supported only when the
     * caller passes a {@link #handledType() Builder} instance (see
     * [databind#2100]); the builder is used as the mutable accumulator,
     * JSON properties are applied to it, and {@code build()} is then
     * invoked to produce the target value. Passing an already-built value
     * is not supported, because builder-backed POJOs are typically
     * immutable and there is no general way to re-populate builder state
     * from a built instance.
     */
    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt,
    		Object value) throws JacksonException
    {
        if (handledType().isAssignableFrom(value.getClass())) {
            return finishBuild(ctxt, _deserialize(p, ctxt, value));
        }
        return ctxt.reportBadDefinition(_targetType, String.format(
                "Deserialization of %s by passing existing instance (of %s) not supported:"
                + " for Builder-based deserialization, pass a Builder (of %s) instance instead",
                ClassUtil.getTypeDescription(_targetType),
                ClassUtil.classNameOf(value),
                ClassUtil.nameOf(handledType())));
    }

    /*
    /**********************************************************************
    /* Concrete deserialization methods
    /**********************************************************************
     */

    /**
     * Streamlined version that is only used when no "special"
     * features are enabled.
     */
    private final Object _vanillaDeserialize(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        Object builder = _valueInstantiator.createUsingDefault(ctxt);
        while (true) {
            int ix = p.nextNameMatch(_propertyNameMatcher);
            if (ix >= 0) {
                p.nextToken();
                // Report name as found in input (may be alias), same as `deserializeFromObject()`
                final String currentName = p.currentName();
                try {
                    builder = _propertiesByIndex[ix].deserializeSetAndReturn(p, ctxt, builder);
                } catch (Exception e) {
                    throw wrapAndThrow(e, builder, _failedPropertyName(currentName, _propertiesByIndex[ix]), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                return builder;
            }
            if (ix == PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                p.nextToken();
                handleUnknownVanilla(p, ctxt, builder, p.currentName());
                continue;
            }
            return _handleUnexpectedWithin(p, ctxt, builder);
        }
    }

    /**
     * General version used when handling needs more advanced
     * features.
     */
    @Override
    public Object deserializeFromObject(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        RequiredPropertyParser tracking = _trackRequiredProperties(p, ctxt);
        return (tracking == null) ? _deserializeFromObject(p, ctxt)
                : tracking.read(ctxt, () -> _deserializeFromObject(tracking, ctxt), handledType());
    }

    @Override
    boolean _usesDelegatingObjectCreator(JsonParser p) {
        return (_unwrappedPropertyHandler != null || _externalTypeIdHandler == null)
                && super._usesDelegatingObjectCreator(p);
    }

    private Object _deserializeFromObject(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        if (_nonStandardCreation) {
            if (_unwrappedPropertyHandler != null) {
                return deserializeWithUnwrapped(p, ctxt);
            }
            if (_externalTypeIdHandler != null) {
                return deserializeWithExternalTypeId(p, ctxt);
            }
            return deserializeFromObjectUsingNonDefault(p, ctxt);
        }
        Object bean = _valueInstantiator.createUsingDefault(ctxt);
        // [dataformats-text#292]: Handle native Object Ids (e.g. YAML anchors)
        if (_objectIdReader != null) {
            if (p.canReadObjectId()) {
                Object id = p.getObjectId();
                if (id != null) {
                    _handleTypedObjectId(p, ctxt, bean, id);
                }
            }
        }
        if (_injectables != null) {
            injectValues(ctxt, bean);
        }
        if (_needViewProcesing) {
            Class<?> view = ctxt.getActiveView();
            if (view != null) {
                return deserializeWithView(p, ctxt, bean, view);
            }
        }
        for (int ix = p.currentNameMatch(_propertyNameMatcher); ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) { // normal case
                p.nextToken();
                String currentName = p.currentName();
                try {
                    bean = _propertiesByIndex[ix].deserializeSetAndReturn(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, _propertiesByIndex[ix]), ctxt);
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
     *
     * @return Builder instance constructed
     */
    @Override
    protected Object _deserializeUsingPropertyBased(final JsonParser p,
            final DeserializationContext ctxt)
        throws JacksonException
    {
        final PropertyBasedCreator creator = _propertyBasedCreator;
        PropertyValueBuffer buffer = _startBuildingForBuilder(p, ctxt);

        // [dataformats-text#22]: Handle native Object Ids (e.g. YAML anchors)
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

        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        // 04-Jan-2010, tatu: May need to collect unknown properties for polymorphic cases
        TokenBuffer unknown = null;

        JsonToken t = p.currentToken();
        final boolean skipUnknown = _shouldSkipUnknowns(ctxt);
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
                if (buffer.assignParameter(creatorProp, creatorProp.deserialize(p, ctxt))) {
                    p.nextToken(); // to move to following PROPERTY_NAME/END_OBJECT
                    Object builder;
                    try {
                        builder = creator.build(ctxt, buffer, true);
                    } catch (Exception e) {
                        throw wrapAndThrow(e, _beanType.getRawClass(), propName, ctxt);
                    }
                    //  polymorphic?
                    if (builder.getClass() != _beanType.getRawClass()) {
                        return handlePolymorphic(p, ctxt, builder, unknown);
                    }
                    if (unknown != null) { // nope, just extra unknown stuff...
                        builder = handleUnknownProperties(ctxt, builder, unknown);
                    }
                    // or just clean?
                    return _deserialize(p, ctxt, builder);
                }
                continue;
            }
            // regular property? needs buffering
            int ix = _propertyNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propertiesByIndex[ix];
                // [databind#5969]: must honor active view here too -- otherwise
                // a view-restricted property seen before the creator completes can be
                // populated via the buffering path below.
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                // !!! 21-Nov-2017, tatu: Regular deserializer handles references here...
                buffer.bufferProperty(prop, prop.deserialize(p, ctxt));
                continue;
            }
            // Things marked as ignorable should not be passed to "any"-setter
            if (IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // "any" property?
            if (_anySetter != null) {
                if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                    continue;
                }
                buffer.bufferAnyProperty(_anySetter, propName, p, ctxt);
                continue;
            }
            if (skipUnknown) {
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

        // [databind#6357]: loop also ends on unexpected token; builder only to be
        // constructed after actual END_OBJECT
        if (t != JsonToken.END_OBJECT) {
            return _handleUnexpectedWithin(p, ctxt, null);
        }

        // We hit END_OBJECT, so:
        Object builder;
        try {
            builder = creator.build(ctxt, buffer, true);
        } catch (Exception e) {
            builder = wrapInstantiationProblem(ctxt, e);
        }
        if (unknown != null) {
            // polymorphic?
            if (builder.getClass() != _beanType.getRawClass()) {
                return handlePolymorphic(null, ctxt, builder, unknown);
            }
            // no, just some extra unknown properties
            return handleUnknownProperties(ctxt, builder, unknown);
        }
        return builder;
    }

    protected final Object _deserialize(JsonParser p,
            DeserializationContext ctxt, Object builder) throws JacksonException
    {
        if (_injectables != null) {
            injectValues(ctxt, builder);
        }
        if (_unwrappedPropertyHandler != null) {
            if (p.hasToken(JsonToken.START_OBJECT)) {
                p.nextToken();
            }
            TokenBuffer tokens = ctxt.bufferForInputBuffering(p);
            tokens.writeStartObject();
            return deserializeWithUnwrapped(p, ctxt, builder, tokens, false);
        }
        if (_externalTypeIdHandler != null) {
            return deserializeWithExternalTypeId(p, ctxt, builder);
        }
        if (_needViewProcesing) {
            Class<?> view = ctxt.getActiveView();
            if (view != null) {
                return deserializeWithView(p, ctxt, builder, view);
            }
        }
        int ix = p.isExpectedStartObjectToken() ?
                p.nextNameMatch(_propertyNameMatcher) : p.currentNameMatch(_propertyNameMatcher);
        for (; ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) {
                p.nextToken();
                SettableBeanProperty prop = _propertiesByIndex[ix];
                final String currentName = p.currentName();
                try {
                    builder = prop.deserializeSetAndReturn(p, ctxt, builder);
                } catch (Exception e) {
                    throw wrapAndThrow(e, builder, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                return builder;
            }
            if (ix != PropertyNameMatcher.MATCH_UNKNOWN_NAME) {
                return _handleUnexpectedWithin(p, ctxt, builder);
            }
            p.nextToken();
            handleUnknownVanilla(p, ctxt, builder, p.currentName());
        }
    }

    @Override
    protected Object _deserializeFromArray(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        // note: cannot call `_delegateDeserializer()` since order reversed here:
        ValueDeserializer<Object> delegateDeser = _arrayDelegateDeserializer;
        // fallback to non-array delegate
        if ((delegateDeser != null) || ((delegateDeser = _delegateDeserializer) != null)) {
            Object builder = _valueInstantiator.createUsingArrayDelegate(ctxt,
                    delegateDeser.deserialize(p, ctxt));
            if (_injectables != null) {
                injectValues(ctxt, builder);
            }
            return finishBuild(ctxt, builder);
        }
        final CoercionAction act = _findCoercionFromEmptyArray(ctxt);
        final boolean unwrap = ctxt.isEnabled(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);

        if (unwrap || (act != CoercionAction.Fail)) {
            JsonToken t = p.nextToken();
            if (t == JsonToken.END_ARRAY) {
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
                final Object value = deserialize(p, ctxt);
                if (p.nextToken() != JsonToken.END_ARRAY) {
                    handleMissingEndArrayForSingle(p, ctxt);
                }
                return value;
            }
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
        for (int ix = p.currentNameMatch(_propertyNameMatcher); ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) {
                p.nextToken();
                SettableBeanProperty prop = _propertiesByIndex[ix];
                if (!prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    bean = prop.deserializeSetAndReturn(p, ctxt, bean);
                } catch (Exception e) {
                    throw wrapAndThrow(e, bean, _failedPropertyName(currentName, prop), ctxt);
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
        Object bean = _valueInstantiator.createUsingDefault(ctxt);

        if (_injectables != null) {
            injectValues(ctxt, bean);
        }

        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        boolean hasUnwrappedContent = false;

        for (int ix = p.currentNameMatch(_propertyNameMatcher); ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) { // common case
                p.nextToken();
                SettableBeanProperty prop = _propertiesByIndex[ix];
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    bean = prop.deserializeSetAndReturn(p, ctxt, bean);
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
            // 29-Dec-2025: [databind#650] We can avoid buffering and passing to any props
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable,
            //    so that @JsonIgnore on outer getter doesn't block unwrapped inner property
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
                continue;
            }
            // ignorable things should be ignored
            if (IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps)) {
                handleIgnoredProperty(p, ctxt, bean, propName);
                continue;
            }
            // how about any setter?
            if (_anySetter == null) {
                handleUnknownVanilla(p, ctxt, bean, propName);
                continue;
            }
            if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                continue;
            }
            try {
                _anySetter.deserializeAndSet(p, ctxt, bean, propName);
            } catch (Exception e) {
                throw wrapAndThrow(e, bean, propName, ctxt);
            }
        }
        tokens.writeEndObject();
        return _unwrappedPropertyHandler.processUnwrappedForBuilder(p, ctxt, bean, tokens, hasUnwrappedContent);
    }

    /**
     * @deprecated Since 3.3 use
     *    {@link #deserializeWithUnwrapped(JsonParser, DeserializationContext, Object, TokenBuffer, boolean)}
     */
    @Deprecated // since 3.3
    protected Object deserializeWithUnwrapped(JsonParser p,
            DeserializationContext ctxt, Object builder, TokenBuffer tokens)
        throws JacksonException
    {
        return deserializeWithUnwrapped(p, ctxt, builder, tokens, false);
    }

    /**
     * @param hasUnwrappedContent Whether {@code tokens} already contains unwrapped
     *    content (buffered before the Creator completed)
     *
     * @since 3.3
     */
    protected Object deserializeWithUnwrapped(JsonParser p,
            DeserializationContext ctxt, Object builder, TokenBuffer tokens,
            boolean hasUnwrappedContent)
        throws JacksonException
    {
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        for (int ix = p.currentNameMatch(_propertyNameMatcher); ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) { // common case
                p.nextToken();
                SettableBeanProperty prop = _propertiesByIndex[ix];
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    builder = prop.deserializeSetAndReturn(p, ctxt, builder);
                } catch (Exception e) {
                    wrapAndThrow(e, builder, _failedPropertyName(currentName, prop), ctxt);
                }
                continue;
            }
            if (ix == PropertyNameMatcher.MATCH_END_OBJECT) {
                break;
            }
            if (ix == PropertyNameMatcher.MATCH_ODD_TOKEN) {
                return _handleUnexpectedWithin(p, ctxt, builder);
            }
            final String propName = p.currentName();
            p.nextToken();
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
                continue;
            }
            if (IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps)) {
                handleIgnoredProperty(p, ctxt, builder, propName);
                continue;
            }
            // how about any setter?
            if (_anySetter == null) {
                handleUnknownVanilla(p, ctxt, builder, propName);
                continue;
            }
            if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                continue;
            }
            _anySetter.deserializeAndSet(p, ctxt, builder, propName);
        }
        tokens.writeEndObject();
        return _unwrappedPropertyHandler.processUnwrappedForBuilder(p, ctxt, builder, tokens, hasUnwrappedContent);
    }

    @SuppressWarnings("resource")
    protected Object deserializeUsingPropertyBasedWithUnwrapped(JsonParser p,
    		DeserializationContext ctxt)
        throws JacksonException
    {
        final PropertyBasedCreator creator = _propertyBasedCreator;
        PropertyValueBuffer buffer = _startBuildingForBuilder(p, ctxt);
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;

        TokenBuffer tokens = ctxt.bufferForInputBuffering(p);
        tokens.writeStartObject();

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
                if (buffer.assignParameter(creatorProp, creatorProp.deserialize(p, ctxt))) {
                    t = p.nextToken(); // to move to following FIELD_NAME/END_OBJECT
                    Object builder = null;
                    try {
                        builder = creator.build(ctxt, buffer, true);
                    } catch (Exception e) {
                        throw wrapAndThrow(e, _beanType.getRawClass(), propName, ctxt);
                    }
                    if (builder.getClass() != _beanType.getRawClass()) {
                        return handlePolymorphic(p, ctxt, builder, tokens);
                    }
                    return deserializeWithUnwrapped(p, ctxt, builder, tokens, hasUnwrappedContent);
                }
                continue;
            }
            // regular property? needs buffering
            int ix = _propertyNameMatcher.matchName(propName);
            if (ix >= 0) {
                SettableBeanProperty prop = _propertiesByIndex[ix];
                // [databind#5969]: must honor active view here too
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                buffer.bufferProperty(prop, prop.deserialize(p, ctxt));
                continue;
            }
            // 29-Dec-2025: [databind#650] We can avoid buffering and passing to any props
            // 09-Mar-2026: [databind#1075] Check unwrapped properties BEFORE ignorable,
            //    so that an ignored name in the outer type doesn't block an unwrapped
            //    inner property. Must match `deserializeWithUnwrapped()`, which this
            //    method delegates to once the Creator is complete -- otherwise the
            //    result would depend on JSON property order.
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propName)) {
                hasUnwrappedContent = true;
                tokens.writeName(propName);
                tokens.copyCurrentStructure(p);
                continue;
            }
            if (IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps)) {
                handleIgnoredProperty(p, ctxt, handledType(), propName);
                continue;
            }
            // how about any setter?
            if (_anySetter == null) {
                handleUnknownVanilla(p, ctxt, null, propName);
                continue;
            }
            if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                continue;
            }
            buffer.bufferAnyProperty(_anySetter, propName, p, ctxt);
        }
        // [databind#6357]: loop also ends on unexpected token; must not finalize
        // buffered properties
        if (t != JsonToken.END_OBJECT) {
            return _handleUnexpectedWithin(p, ctxt, null);
        }

        tokens.writeEndObject();

        // We hit END_OBJECT, so:
        Object builder = null;
        try {
            builder = creator.build(ctxt, buffer, true);
        } catch (Exception e) {
            return wrapInstantiationProblem(ctxt, e);

        }
        return _unwrappedPropertyHandler.processUnwrappedForBuilder(p, ctxt, builder, tokens, hasUnwrappedContent);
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
        return deserializeWithExternalTypeId(p, ctxt, _valueInstantiator.createUsingDefault(ctxt));
    }

    protected Object deserializeWithExternalTypeId(JsonParser p,
    		DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        final Class<?> activeView = _needViewProcesing ? ctxt.getActiveView() : null;
        final ExternalTypeHandler ext = _startExternalTypeIdHandler(p);

        for (int ix = p.currentNameMatch(_propertyNameMatcher); ; ix = p.nextNameMatch(_propertyNameMatcher)) {
            if (ix >= 0) { // normal case
                SettableBeanProperty prop = _propertiesByIndex[ix];
                JsonToken t = p.nextToken();
                // May have property AND be used as external type id:
                if ((t != null) && t.isScalarValue()) {
                    ext.handleTypePropertyValue(p, ctxt, p.currentName(), bean);
                }
                if (activeView != null && !prop.visibleInView(activeView)) {
                    handleUnexpectedView(p, ctxt, prop, activeView);
                    continue;
                }
                final String currentName = p.currentName();
                try {
                    bean = prop.deserializeSetAndReturn(p, ctxt, bean);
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
            // advanced to value
            p.nextToken();
            // ignorable things should be ignored
            final String propName = p.currentName();
            if (IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps)) {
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
            } else {
                // Unknown: let's call handler method
                handleUnknownProperty(p, ctxt, bean, propName);
            }
        }
        // and when we get this far, let's try finalizing the deal:
        return ext.complete(p, ctxt, bean);
    }

    protected Object deserializeUsingPropertyBasedWithExternalTypeId(JsonParser p,
    		DeserializationContext ctxt)
        throws JacksonException
    {
        // !!! 04-Mar-2012, TODO: Need to fix -- will not work as is...
        JavaType t = _targetType;
        return ctxt.reportBadDefinition(t, String.format(
                "Deserialization (of %s) with Builder, External type id, @JsonCreator not yet implemented",
                t));
    }

    /*
    /**********************************************************************
    /* Error handling
    /**********************************************************************
     */

    /**
     * Method called if an unexpected token (other then <code>FIELD_NAME</code>)
     * is found after POJO has been instantiated and partially bound; or,
     * with Creator-based construction, before instantiation
     * (in which case {@code beanOrBuilder} is {@code null}).
     *
     * @since 3.0
     */
    protected Object _handleUnexpectedWithin(JsonParser p,
            DeserializationContext ctxt, Object beanOrBuilder) throws JacksonException
    {
        return _reportUnexpectedWithinObject(p, ctxt);
    }
}
