package tools.jackson.databind.deser.bean;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.*;
import tools.jackson.core.JsonParser.NumberType;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.ConfigOverride;
import tools.jackson.databind.deser.*;
import tools.jackson.databind.deser.impl.*;
import tools.jackson.databind.deser.std.StdConvertingDeserializer;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.exc.IgnoredPropertyException;
import tools.jackson.databind.introspect.*;
import tools.jackson.databind.jsontype.TypeDeserializer;
import tools.jackson.databind.type.ClassKey;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.*;

/**
 * Base class for <code>BeanDeserializer</code>.
 */
public abstract class BeanDeserializerBase
    extends StdDeserializer<Object>
    implements ValueInstantiator.Gettable
{
    protected final static PropertyName TEMP_PROPERTY_NAME = new PropertyName("#temporary-name");

    /*
    /**********************************************************************
    /* Information regarding type being deserialized
    /**********************************************************************
     */

    /**
     * Declared type of the bean this deserializer handles.
     */
    protected final JavaType _beanType;

    /**
     * Requested shape from bean class annotations.
     */
    protected final JsonFormat.Shape _serializationShape;

    /*
    /**********************************************************************
    /* Configuration for creating value instance
    /**********************************************************************
     */

    /**
     * Object that handles details of constructing initial
     * bean value (to which bind data to), unless instance
     * is passed (via updateValue())
     */
    protected final ValueInstantiator _valueInstantiator;

    /**
     * Deserializer that is used iff delegate-based creator is
     * to be used for deserializing from JSON Object.
     *<p>
     * NOTE: cannot be {@code final} because we need to get it during
     * {@code resolve()} method (and not contextualization).
     */
    protected ValueDeserializer<Object> _delegateDeserializer;

    /**
     * Deserializer that is used iff array-delegate-based creator
     * is to be used for deserializing from JSON Object.
     *<p>
     * NOTE: cannot be {@code final} because we need to get it during
     * {@code resolve()} method (and not contextualization).
     */
    protected ValueDeserializer<Object> _arrayDelegateDeserializer;

    /**
     * If the bean needs to be instantiated using constructor
     * or factory method
     * that takes one or more named properties as argument(s),
     * this creator is used for instantiation.
     * This value gets resolved during general resolution.
     */
    protected PropertyBasedCreator _propertyBasedCreator;

    /**
     * Flag that is set to mark cases where deserialization from Object value
     * using otherwise "standard" property binding will need to use non-default
     * creation method: namely, either "full" delegation (array-delegation does
     * not apply), or properties-based Creator method is used.
     *<p>
     * Note that flag is somewhat mis-named as it is not affected by scalar-delegating
     * creators; it only has effect on Object Value binding.
     */
    protected boolean _nonStandardCreation;

    /**
     * Flag that indicates that no "special features" other than possible
     * JSON View handling are enabled, so the simplest processing is
     * possible when no view is active.
     * Subclasses may clear this flag to disable vanilla processing.
     *<p>
     * NOTE: since 3.3 this flag does not take JSON Views into account
     * ([databind#6219]): callers need to use {@link #_useVanillaProcessing}
     * instead of checking the flag directly, to honor the active view.
     */
    protected boolean _vanillaProcessing;

    /*
    /**********************************************************************
    /* Property information, setters
    /**********************************************************************
     */

    /**
     * Mapping of property names to properties, built when all properties
     * to use have been successfully resolved.
     */
    protected final BeanPropertyMap _beanProperties;

    /**
     * Checker used for matching names from input against names to ignore (or
     * include) when property names are matched case-insensitively;
     * {@code null} if not, or if there are no names to check against.
     *
     * @since 3.4
     */
    protected final IgnorePropertiesUtil.Checker _caseInsensitiveIgnoreChecker;

    /**
     * List of {@link ValueInjector}s, if any injectable values are
     * expected by the bean; otherwise null.
     * This includes injectors used for injecting values via setters
     * and fields, but not ones passed through constructor parameters.
     */
    protected final ValueInjector[] _injectables;

    /**
     * Fallback setter used for handling any properties that are not
     * mapped to regular setters. If setter is not null, it will be
     * called once for each such property.
     */
    protected SettableAnyProperty _anySetter;

    /**
     * In addition to properties that are set, we will also keep
     * track of recognized but ignorable properties: these will
     * be skipped without errors or warnings.
     */
    protected final Set<String> _ignorableProps;

    /**
     * Keep track of the properties that need to be specifically included.
     */
    protected final Set<String> _includableProps;

    /**
     * Flag that can be set to ignore and skip unknown properties.
     * If set, will not throw an exception for unknown properties.
     */
    protected final boolean _ignoreAllUnknown;

    /**
     * Flag that indicates that some aspect of deserialization depends
     * on active view used (if any)
     */
    protected final boolean _needViewProcesing;

    /**
     * We may also have one or more back reference fields (usually
     * zero or one).
     */
    protected final Map<String, SettableBeanProperty> _backRefs;

    /*
    /**********************************************************************
    /* Related handlers
    /**********************************************************************
     */

    /**
     * Lazily constructed map used to contain deserializers needed
     * for polymorphic subtypes.
     * Note that this is <b>only needed</b> for polymorphic types,
     * that is, when the actual type is not statically known.
     * For other types this remains null.
     */
    protected transient volatile ConcurrentHashMap<ClassKey, ValueDeserializer<Object>> _subDeserializers;

    /**
     * [databind#1921]: Lazily computed cache for {@link #_hasUpdateableProperties()}.
     * {@code null} until the first call; safe under concurrent reads/writes since
     * the computation is pure and the cached reference is an immutable Boolean
     * (benign race at worst causes redundant computation).
     * Intentionally not propagated by copy constructors — copies recompute lazily
     * so the cache stays consistent with a potentially-different property set.
     *
     * @since 3.2
     */
    protected transient volatile Boolean _hasUpdateablePropertiesFlag;

    /**
     * If one of properties has "unwrapped" value, we need separate
     * helper object
     */
    protected UnwrappedPropertyHandler _unwrappedPropertyHandler;

    /**
     * Handler for properties annotated with {@code @JsonWrapped}, if any.
     *
     * @since 3.3
     */
    protected WrappedPropertyHandler _wrappedPropertyHandler;

    /**
     * Handler that we need if any of properties uses external
     * type id.
     */
    protected ExternalTypeHandler _externalTypeIdHandler;

    /**
     * If an Object Id is to be used for value handled by this
     * deserializer, this reader is used for handling.
     */
    protected final ObjectIdReader _objectIdReader;

    /**
     * Flag set after {@code resolve()} has fully contextualized bean properties
     * (second pass). Used by {@code createContextual()} to determine if
     * a contextual copy's properties need re-contextualization
     * (when copying from a partially-resolved deserializer during recursive
     * type resolution; see [databind#1755]).
     * Also serves as a recursion guard: set before contextualizing to
     * prevent infinite recursion on self-referencing types.
     *
     * @since 3.2
     */
    protected volatile boolean _propertiesContextualized;

    /**
     * Re-entry guard for {@link PropertyBasedCreator} construction within
     * {@link #createContextual}: set to {@code true} while
     * {@code PropertyBasedCreator.construct()} is running, to prevent
     * infinite recursion when mutually-referencing types both use
     * property-based {@code @JsonCreator}s.
     *<p>
     * NOTE: only accessed within {@code synchronized (_valueInstantiator)} block.
     *
     * @since 3.2
     */
    private boolean _creatorBeingResolved;

    /*
    /**********************************************************************
    /* Life-cycle, construction, initialization
    /**********************************************************************
     */

    /**
     * Constructor used when initially building a deserializer
     * instance, given a {@link BeanDeserializerBuilder} that
     * contains configuration.
     */
    protected BeanDeserializerBase(BeanDeserializerBuilder builder,
            BeanDescription.Supplier beanDescRef,
            BeanPropertyMap properties, Map<String, SettableBeanProperty> backRefs,
            Set<String> ignorableProps, boolean ignoreAllUnknown,
            Set<String> includableProps,
            boolean hasViews)
    {
        super(beanDescRef.getType());
        _beanType = beanDescRef.getType();

        _valueInstantiator = builder.getValueInstantiator();
        _delegateDeserializer = null;
        _arrayDelegateDeserializer = null;
        _propertyBasedCreator = null;

        _beanProperties = properties;
        _backRefs = backRefs;
        _ignorableProps = ignorableProps;
        _ignoreAllUnknown = ignoreAllUnknown;
        _includableProps = includableProps;
        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();

        _anySetter = builder.getAnySetter();
        List<ValueInjector> injectables = builder.getInjectables();
        _injectables = (injectables == null || injectables.isEmpty()) ? null
                : injectables.toArray(new ValueInjector[0]);
        _objectIdReader = builder.getObjectIdReader();

        // 02-May-2020, tatu: This boolean setting is only used when binding from
        //    Object value, and hence does not consider "array-delegating" or various
        //    scalar-delegation cases. It is set when default (0-argument) constructor
        //    is NOT to be used when binding an Object value (or in case of
        //    POJO-as-array, Array value).
        _nonStandardCreation = (_unwrappedPropertyHandler != null)
            || _valueInstantiator.canCreateUsingDelegate()
        // [databind#2486]: as per above, array-delegating creator should not be considered
        //   as doing so will prevent use of Array-or-standard-Object deserialization
        //            || _valueInstantiator.canCreateUsingArrayDelegate()
            || _valueInstantiator.canCreateFromObjectWith()
            || !_valueInstantiator.canCreateUsingDefault()
            ;

        // Any transformation we may need to apply?
        _serializationShape = beanDescRef.findExpectedFormat(_beanType.getRawClass()).getShape();

        _needViewProcesing = hasViews;
        // [databind#6219]: view processing only needed if a view is active,
        // which is checked per-call
        _vanillaProcessing = !_nonStandardCreation
                && (_injectables == null)
                // also, may need to reorder stuff if we expect Object Id:
                && (_objectIdReader == null)
                ;
    }

    protected BeanDeserializerBase(BeanDeserializerBase src) {
        this(src, src._ignoreAllUnknown);
    }

    protected BeanDeserializerBase(BeanDeserializerBase src, boolean ignoreAllUnknown)
    {
        super(src._beanType);

        _beanType = src._beanType;

        _valueInstantiator = src._valueInstantiator;
        _delegateDeserializer = src._delegateDeserializer;
        _arrayDelegateDeserializer = src._arrayDelegateDeserializer;
        _propertyBasedCreator = src._propertyBasedCreator;

        _beanProperties = src._beanProperties;
        _backRefs = src._backRefs;
        _ignorableProps = src._ignorableProps;
        _ignoreAllUnknown = ignoreAllUnknown;
        _includableProps = src._includableProps;
        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();
        _anySetter = src._anySetter;
        _injectables = src._injectables;
        _objectIdReader = src._objectIdReader;

        _nonStandardCreation = src._nonStandardCreation;
        _unwrappedPropertyHandler = src._unwrappedPropertyHandler;
        _wrappedPropertyHandler = src._wrappedPropertyHandler;
        _needViewProcesing = src._needViewProcesing;
        _serializationShape = src._serializationShape;

        _vanillaProcessing = src._vanillaProcessing;

        _externalTypeIdHandler = src._externalTypeIdHandler;
    }

    protected BeanDeserializerBase(BeanDeserializerBase src,
            UnwrappedPropertyHandler unwrapHandler, PropertyBasedCreator propertyBasedCreator,
           BeanPropertyMap renamedProperties, boolean ignoreAllUnknown)
    {
        this(src, unwrapHandler, propertyBasedCreator, renamedProperties, ignoreAllUnknown,
                NameTransformer.NOP);
    }

    /**
     * Constructor used in cases where unwrapping-with-name-change has been
     * invoked and lookup indices need to be updated.
     *
     * @since 3.4
     */
    protected BeanDeserializerBase(BeanDeserializerBase src,
            UnwrappedPropertyHandler unwrapHandler, PropertyBasedCreator propertyBasedCreator,
            BeanPropertyMap renamedProperties, boolean ignoreAllUnknown,
            NameTransformer transformer)
    {
        super(src._beanType);

        _beanType = src._beanType;

        _valueInstantiator = src._valueInstantiator;
        _delegateDeserializer = src._delegateDeserializer;
        _arrayDelegateDeserializer = src._arrayDelegateDeserializer;

        _backRefs = src._backRefs;
        _ignoreAllUnknown = ignoreAllUnknown;
        // [databind#6689]: any-setter must only get names with prefix/suffix (removed);
        // and names to ignore/include, checked before calling it, must match
        if ((src._anySetter == null) || (transformer == NameTransformer.NOP)) {
            _anySetter = src._anySetter;
            _ignorableProps = src._ignorableProps;
            _includableProps = src._includableProps;
        } else {
            _anySetter = src._anySetter.unwrapped(transformer);
            _ignorableProps = _transformNames(src._ignorableProps, transformer);
            _includableProps = _transformNames(src._includableProps, transformer);
        }
        _injectables = src._injectables;
        _objectIdReader = src._objectIdReader;

        _nonStandardCreation = src._nonStandardCreation;

        _unwrappedPropertyHandler = unwrapHandler;
        _propertyBasedCreator = propertyBasedCreator;
        _beanProperties = renamedProperties;
        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();

        _needViewProcesing = src._needViewProcesing;
        _serializationShape = src._serializationShape;

        // probably adds a twist, so:
        _vanillaProcessing = false;

        _externalTypeIdHandler = src._externalTypeIdHandler;
    }

    protected BeanDeserializerBase(BeanDeserializerBase src, ObjectIdReader oir)
    {
        super(src._beanType);
        _beanType = src._beanType;

        _valueInstantiator = src._valueInstantiator;
        _delegateDeserializer = src._delegateDeserializer;
        _arrayDelegateDeserializer = src._arrayDelegateDeserializer;
        _propertyBasedCreator = src._propertyBasedCreator;

        _backRefs = src._backRefs;
        _ignorableProps = src._ignorableProps;
        _ignoreAllUnknown = src._ignoreAllUnknown;
        _includableProps = src._includableProps;
        _anySetter = src._anySetter;
        _injectables = src._injectables;

        _nonStandardCreation = src._nonStandardCreation;
        _unwrappedPropertyHandler = src._unwrappedPropertyHandler;
        _wrappedPropertyHandler = src._wrappedPropertyHandler;
        _needViewProcesing = src._needViewProcesing;
        _serializationShape = src._serializationShape;

        // then actual changes:
        _objectIdReader = oir;

        if (oir == null) {
            _beanProperties = src._beanProperties;
            _vanillaProcessing = src._vanillaProcessing;
        } else {
            // 18-Nov-2012, tatu: May or may not have annotations for id property;
            //   but no easy access. But hard to see id property being optional,
            //   so let's consider required at this point.
            // [databind#5909]: builder-based subclasses rebind id'd instance
            // from Builder to built object via finishBuild — flag accordingly.
            ObjectIdValueProperty idProp = new ObjectIdValueProperty(oir,
                    PropertyMetadata.STD_REQUIRED, this instanceof BuilderBasedDeserializer);
            _beanProperties = src._beanProperties.withProperty(idProp);
            _vanillaProcessing = false;
        }

        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();
        _externalTypeIdHandler = src._externalTypeIdHandler;
    }

    /**
     * @since 2.12
     */
    public BeanDeserializerBase(BeanDeserializerBase src,
            Set<String> ignorableProps, Set<String> includableProps)
    {
        super(src._beanType);
        _beanType = src._beanType;

        _valueInstantiator = src._valueInstantiator;
        _delegateDeserializer = src._delegateDeserializer;
        _arrayDelegateDeserializer = src._arrayDelegateDeserializer;
        // [databind#6243]: Creator must not find properties by names this variant ignores
        _propertyBasedCreator = (src._propertyBasedCreator == null) ? null
                : src._propertyBasedCreator.withByNameInclusion(ignorableProps, includableProps);

        _backRefs = src._backRefs;
        _ignorableProps = ignorableProps;
        _ignoreAllUnknown = src._ignoreAllUnknown;
        _includableProps = includableProps;
        _anySetter = src._anySetter;
        _injectables = src._injectables;

        _nonStandardCreation = src._nonStandardCreation;
        _unwrappedPropertyHandler = src._unwrappedPropertyHandler;
        _wrappedPropertyHandler = src._wrappedPropertyHandler;
        _needViewProcesing = src._needViewProcesing;
        _serializationShape = src._serializationShape;

        _vanillaProcessing = src._vanillaProcessing;
        _objectIdReader = src._objectIdReader;

        // 01-May-2016, tatu: [databind#1217]: Remove properties from mapping,
        //    to avoid them being deserialized
        _beanProperties = src._beanProperties.withoutProperties(ignorableProps, includableProps);
        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();

        _externalTypeIdHandler = src._externalTypeIdHandler;
    }

    protected BeanDeserializerBase(BeanDeserializerBase src, BeanPropertyMap beanProps)
    {
        super(src._beanType);
        _beanType = src._beanType;

        _valueInstantiator = src._valueInstantiator;
        _delegateDeserializer = src._delegateDeserializer;
        _arrayDelegateDeserializer = src._arrayDelegateDeserializer;
        _propertyBasedCreator = src._propertyBasedCreator;

        _beanProperties = beanProps;
        _backRefs = src._backRefs;
        _ignorableProps = src._ignorableProps;
        _ignoreAllUnknown = src._ignoreAllUnknown;
        _includableProps = src._includableProps;
        _caseInsensitiveIgnoreChecker = _constructCaseInsensitiveIgnoreChecker();
        _anySetter = src._anySetter;
        _injectables = src._injectables;
        _objectIdReader = src._objectIdReader;

        _nonStandardCreation = src._nonStandardCreation;
        _unwrappedPropertyHandler = src._unwrappedPropertyHandler;
        _wrappedPropertyHandler = src._wrappedPropertyHandler;
        _needViewProcesing = src._needViewProcesing;
        _serializationShape = src._serializationShape;

        _vanillaProcessing = src._vanillaProcessing;

        _externalTypeIdHandler = src._externalTypeIdHandler;
    }

    public abstract BeanDeserializerBase withObjectIdReader(ObjectIdReader oir);

    public abstract BeanDeserializerBase withByNameInclusion(Set<String> ignorableProps, Set<String> includableProps);

    public abstract BeanDeserializerBase withIgnoreAllUnknown(boolean ignoreUnknown);

    /**
     * Mutant factory method that custom sub-classes must override; not left as
     * abstract to prevent more drastic backwards compatibility problems.
     */
    public BeanDeserializerBase withBeanProperties(BeanPropertyMap props) {
        throw new UnsupportedOperationException("Class "+getClass().getName()
                +" does not override `withBeanProperties()`, needs to");
    }

    @Override
    public abstract ValueDeserializer<Object> unwrappingDeserializer(DeserializationContext ctxt,
            NameTransformer unwrapper);

    /**
     * Fluent factory for creating a variant that can handle
     * POJO output as a JSON Array. Implementations may ignore this request
     * if no such input is possible.
     */
    protected abstract BeanDeserializerBase asArrayDeserializer();

    // @since 3.0
    protected abstract void initNameMatcher(DeserializationContext ctxt);

    /*
    /**********************************************************************
    /* Validation, post-processing
    /**********************************************************************
     */

    /**
     * Method called to finalize setup of this deserializer,
     * after deserializer itself has been registered.
     * This is needed to handle recursive and transitive dependencies.
     */
    @Override
    public void resolve(DeserializationContext ctxt)
    {
        ExternalTypeHandler.Builder extTypes = null;
        // if ValueInstantiator can use "creator" approach, need to resolve it here...
        SettableBeanProperty[] creatorProps;

        if (_valueInstantiator.canCreateFromObjectWith()) {
            creatorProps = _valueInstantiator.getFromObjectArguments(ctxt.getConfig());

            // 22-Jan-2018, tatu: May need to propagate "ignorable" status (from `Access.READ_ONLY`
            //     or perhaps class-ignorables) into Creator properties too. Cannot just delete,
            //     at this point, but is needed for further processing down the line
            if (_ignorableProps != null || _includableProps != null) {
                for (int i = 0, end = creatorProps.length; i < end; ++i) {
                    SettableBeanProperty prop  = creatorProps[i];
                    if (IgnorePropertiesUtil.shouldIgnore(prop.getName(), _ignorableProps, _includableProps)) {
                        creatorProps[i].markAsIgnorable();
                    }
                }
            }
        } else {
            creatorProps = null;
        }
        UnwrappedPropertyHandler unwrapped = null;

        // [databind#3216]: If using purely delegating creator (no property-based
        //   creator), bean properties are not used during deserialization so we
        //   can skip resolving their deserializers. This avoids failures from
        //   properties with types that cannot be resolved (e.g., Maps with
        //   unsupported key types).
        final boolean skipPropertyResolution = _valueInstantiator.canCreateUsingDelegate()
                && (creatorProps == null);

        if (!skipPropertyResolution) {
            // 24-Mar-2017, tatu: Looks like we may have to iterate over
            //   properties twice, to handle potential issues with recursive
            //   types (see [databind#1575] f.ex).
            // First loop: find deserializer if not yet known, but do not yet
            // contextualize (since that can lead to problems with self-references)
            // 22-Jan-2018, tatu: NOTE! Need not check for `isIgnorable` as that can
            //   only happen for props in `creatorProps`

            for (SettableBeanProperty prop : _beanProperties) {
                // [databind#962]: no eager lookup for inject-only [creator] properties
                if (prop.hasValueDeserializer() || prop.isInjectionOnly()) {
                    continue;
                }
                // [databind#125]: allow use of converters
                ValueDeserializer<?> deser = _findConvertingDeserializer(ctxt, prop);
                if (deser == null) {
                    deser = ctxt.findNonContextualValueDeserializer(prop.getType());
                }
                SettableBeanProperty newProp = prop.withValueDeserializer(deser);
                if (prop != newProp) {
                    _replaceProperty(_beanProperties, creatorProps, prop, newProp);
                }
            }

            // Second loop: contextualize, find other pieces
            for (SettableBeanProperty origProp : _beanProperties) {
                SettableBeanProperty prop = origProp;
                ValueDeserializer<?> deser = prop.getValueDeserializer();
                deser = ctxt.handlePrimaryContextualization(deser, prop, prop.getType());
                prop = prop.withValueDeserializer(deser);
                // Need to link managed references with matching back references
                prop = _resolveManagedReferenceProperty(ctxt, prop);

                // [databind#351]: need to wrap properties that require object id resolution.
                if (!(prop instanceof ManagedReferenceProperty)) {
                    prop = _resolvedObjectIdProperty(ctxt, prop);
                }
                // Support unwrapped values (via @JsonUnwrapped)
                NameTransformer xform = _findPropertyUnwrapper(ctxt, prop);
                if (xform != null) {
                    ValueDeserializer<Object> orig = prop.getValueDeserializer();
                    ValueDeserializer<Object> unwrapping = orig.unwrappingDeserializer(ctxt, xform);

                    if ((unwrapping != orig) && (unwrapping != null)) {
                        prop = prop.withValueDeserializer(unwrapping);
                        if (unwrapped == null) {
                            unwrapped = new UnwrappedPropertyHandler();
                        }
                        if (prop.isCreatorProperty()) {
                            unwrapped.addCreatorProperty(prop);
                        } else {
                            unwrapped.addProperty(prop);
                        }
                        // 12-Dec-2014, tatu: As per [databind#647], we will have problems if
                        //    the original property is left in place. So let's remove it now.
                        // 25-Mar-2017, tatu: Wonder if this could be problematic wrt creators?
                        //    (that is, should we remove it from creator too)
                        _beanProperties.remove(prop);
                        continue;
                    }
                }

                // 26-Oct-2016, tatu: Need to have access to value deserializer to know if
                //   merging needed, and now seems to be reasonable time to do that.
                final PropertyMetadata md = prop.getMetadata();
                prop = _resolveMergeAndNullSettings(ctxt, prop, md);

                // non-static inner classes too:
                prop = _resolveInnerClassValuedProperty(ctxt, prop);
                if (prop != origProp) {
                    _replaceProperty(_beanProperties, creatorProps, origProp, prop);
                }

                // one more thing: if this property uses "external property" type inclusion,
                // it needs different handling altogether
                if (prop.hasValueTypeDeserializer()) {
                    TypeDeserializer typeDeser = prop.getValueTypeDeserializer();
                    if (typeDeser.getTypeInclusion() == JsonTypeInfo.As.EXTERNAL_PROPERTY) {
                        if (extTypes == null) {
                            extTypes = ExternalTypeHandler.builder(_beanType);
                        }
                        extTypes.addExternal(prop, typeDeser,
                                prop.findAliases(ctxt.getConfig()));
                        // In fact, remove from list of known properties to simplify later handling
                        _beanProperties.remove(prop);
                        continue;
                    }
                }
            }
        }
        // [databind#1755]: mark that bean properties are fully contextualized
        _propertiesContextualized = true;

        // "any setter" may also need to be resolved now
        if (_anySetter != null) {
            if (!_anySetter.hasValueDeserializer()) {
                _anySetter = _anySetter.withValueDeserializer(findDeserializer(ctxt,
                        _anySetter.getType(), _anySetter.getProperty()));
            }
            BeanProperty prop = _anySetter.getProperty();
            NullValueProvider nuller = _findNullProvider(ctxt, prop,
                    prop.getMetadata().getValueNulls(), _anySetter.getValueDeserializer());
            if (nuller != null) {
                _anySetter = _anySetter.withNullProvider(nuller);
            }
        }
        // as well as delegate-based constructor:
        if (_valueInstantiator.canCreateUsingDelegate()) {
            JavaType delegateType = _valueInstantiator.getDelegateType(ctxt.getConfig());
            if (delegateType == null) {
                ctxt.reportBadDefinition(_beanType, String.format(
                        "Invalid delegate-creator definition for %s: value instantiator (%s) returned true for 'canCreateUsingDelegate()', but null for 'getDelegateType()'",
                        ClassUtil.getTypeDescription(_beanType), ClassUtil.classNameOf(_valueInstantiator)));
            }
            _delegateDeserializer = _findDelegateDeserializer(ctxt, delegateType,
                    _valueInstantiator.getDelegateCreator());
        }

        // and array-delegate-based constructor:
        if (_valueInstantiator.canCreateUsingArrayDelegate()) {
            JavaType delegateType = _valueInstantiator.getArrayDelegateType(ctxt.getConfig());
            if (delegateType == null) {
                ctxt.reportBadDefinition(_beanType, String.format(
                        "Invalid delegate-creator definition for %s: value instantiator (%s) returned true for 'canCreateUsingArrayDelegate()', but null for 'getArrayDelegateType()'",
                        ClassUtil.getTypeDescription(_beanType), ClassUtil.classNameOf(_valueInstantiator)));
            }
            _arrayDelegateDeserializer = _findDelegateDeserializer(ctxt, delegateType,
                    _valueInstantiator.getArrayDelegateCreator());
        }

        // And now that we know CreatorProperty instances are also resolved can finally create the creator:
        if (creatorProps != null) {
            _propertyBasedCreator = PropertyBasedCreator.construct(ctxt, _valueInstantiator,
                    creatorProps, _beanProperties)
                    .withByNameInclusion(_ignorableProps, _includableProps);
        }

        if (extTypes != null) {
            // 21-Jun-2016, tatu: related to [databind#999], may need to link type ids too,
            //    so need to pass collected properties
            _externalTypeIdHandler = extTypes.build(_beanProperties);
            // we consider this non-standard, to offline handling
            _nonStandardCreation = true;
        }

        if (unwrapped != null) { // we consider this non-standard, to offline handling
            _nonStandardCreation = true;
            // [databind#650]: Initialize unwrapped property names for hasUnwrappedProperty()
            _unwrappedPropertyHandler = unwrapped.initializeUnwrappedPropertyNames(ctxt);
        } else {
            _unwrappedPropertyHandler = null;
        }

        // Detect @JsonWrapped properties
        WrappedPropertyHandler wrapped = null;
        AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
        if (intr != null) {
            // Iterate a copy since we'll modify _beanProperties
            List<SettableBeanProperty> allProps = new ArrayList<>();
            for (SettableBeanProperty prop : _beanProperties) {
                allProps.add(prop);
            }

            // First pass: collect wrapped properties and validate
            Map<String, List<SettableBeanProperty>> groups = new LinkedHashMap<>();
            for (SettableBeanProperty prop : allProps) {
                AnnotatedMember member = prop.getMember();
                if (member == null) {
                    continue;
                }
                String wrapperName = intr.findWrappedGroupName(ctxt.getConfig(), member);
                if (wrapperName == null || wrapperName.isEmpty()) {
                    continue;  // not wrapped, or explicitly disabled via @JsonWrapped("")
                }

                // Validate: creator parameter
                if ((prop instanceof CreatorProperty) && ((CreatorProperty) prop).getCreatorIndex() >= 0) {
                    ctxt.reportBadDefinition(handledType(),
                        String.format("@JsonWrapped on creator parameter '%s' is not supported",
                            prop.getName()));
                }

                groups.computeIfAbsent(wrapperName, k -> new ArrayList<>()).add(prop);
            }

            if (!groups.isEmpty()) {
                // Only standard BeanDeserializer supports @JsonWrapped (not Builder, AsArray, Throwable, etc.)
                if (this instanceof BuilderBasedDeserializer) {
                    ctxt.reportBadDefinition(handledType(),
                        "@JsonWrapped is not supported with Builder-based deserialization");
                }
                if (getClass() != BeanDeserializer.class) {
                    ctxt.reportBadDefinition(handledType(),
                        String.format("@JsonWrapped is not supported with %s",
                            ClassUtil.classNameOf(this)));
                }
                // Property-based creators cannot currently buffer wrapped properties.
                if (_propertyBasedCreator != null) {
                    ctxt.reportBadDefinition(handledType(),
                        "@JsonWrapped is not supported with a property-based creator");
                }
                if (_delegateDeserializer != null || _arrayDelegateDeserializer != null) {
                    ctxt.reportBadDefinition(handledType(),
                        "@JsonWrapped is not supported with delegate creators");
                }
                if (!_valueInstantiator.canCreateUsingDefault()) {
                    ctxt.reportBadDefinition(handledType(),
                        "@JsonWrapped requires a default (no-arg) constructor");
                }
                if (_objectIdReader != null) {
                    ctxt.reportBadDefinition(handledType(),
                        "@JsonWrapped is not supported with Object Id handling");
                }
                if (_externalTypeIdHandler != null) {
                    ctxt.reportBadDefinition(_beanType, String.format(
                            "Cannot (yet) use @JsonWrapped and @JsonTypeInfo(As.EXTERNAL_PROPERTY) "
                            + "on properties of the same Bean (%s)",
                            ClassUtil.getTypeDescription(_beanType)));
                }
                if (_unwrappedPropertyHandler != null) {
                    ctxt.reportBadDefinition(handledType(),
                        String.format("Cannot use both @JsonWrapped and @JsonUnwrapped on the same bean '%s': "
                            + "combined deserialization is not supported (post-MVP limitation). "
                            + "Use one or the other.", ClassUtil.classNameOf(handledType())));
                }

                // Validate: name conflicts (wrapper name vs any property name, flat or wrapped)
                Set<String> wrapperNames = groups.keySet();
                for (SettableBeanProperty prop : allProps) {
                    if (wrapperNames.contains(prop.getName())) {
                        ctxt.reportBadDefinition(handledType(),
                            String.format("Wrapper name '%s' conflicts with existing property '%s'",
                                prop.getName(), prop.getName()));
                    }
                }
                // Validate: duplicate inner property names across groups
                Set<String> seenInnerNames = new HashSet<>();
                for (Map.Entry<String, List<SettableBeanProperty>> entry : groups.entrySet()) {
                    for (SettableBeanProperty prop : entry.getValue()) {
                        if (!seenInnerNames.add(prop.getName())) {
                            ctxt.reportBadDefinition(handledType(),
                                String.format("Duplicate @JsonWrapped inner property name '%s'",
                                    prop.getName()));
                        }
                    }
                }

                // Build handler and remove wrapped properties from bean properties
                DeserializationConfig config = ctxt.getConfig();
                wrapped = new WrappedPropertyHandler(_beanProperties.isCaseInsensitive(),
                        config.getLocale());
                for (Map.Entry<String, List<SettableBeanProperty>> entry : groups.entrySet()) {
                    for (SettableBeanProperty prop : entry.getValue()) {
                        wrapped.addProperty(entry.getKey(), prop, config);
                        _beanProperties.remove(prop);
                    }
                }
            }
        }

        if (wrapped != null) {
            _wrappedPropertyHandler = wrapped;
            _nonStandardCreation = true;
        }

        // [databind#2039]: combination of unwrapped and external type id not (yet) supported
        if (_unwrappedPropertyHandler != null && _externalTypeIdHandler != null) {
            ctxt.reportBadDefinition(_beanType, String.format(
                    "Cannot (yet) use @JsonUnwrapped and @JsonTypeInfo(As.EXTERNAL_PROPERTY) "
                    + "on properties of the same Bean (%s)",
                    ClassUtil.getTypeDescription(_beanType)));
        }
        // may need to disable vanilla processing, if unwrapped handling was enabled...
        _vanillaProcessing = _vanillaProcessing && !_nonStandardCreation;
    }

    protected void _replaceProperty(BeanPropertyMap props, SettableBeanProperty[] creatorProps,
            SettableBeanProperty origProp, SettableBeanProperty newProp)
    {
        props.replace(origProp, newProp);
        // [databind#795]: Make sure PropertyBasedCreator's properties stay in sync
        if (creatorProps != null) {
            // 18-May-2015, tatu: _Should_ start with consistent set. But can we really
            //   fully count on this? May need to revisit in future; seems to hold for now.
            for (int i = 0, len = creatorProps.length; i < len; ++i) {
                if (creatorProps[i] == origProp) {
                    creatorProps[i] = newProp;
                    return;
                }
            }
            /*
            // ... as per above, it is possible we'd need to add this as fallback
            // if (but only if) identity check fails?
            for (int i = 0, len = creatorProps.length; i < len; ++i) {
                if (creatorProps[i].getName().equals(origProp.getName())) {
                    creatorProps[i] = newProp;
                    return;
                }
            }
            */
        }
    }

    @SuppressWarnings("unchecked")
    private ValueDeserializer<Object> _findDelegateDeserializer(DeserializationContext ctxt,
            JavaType delegateType, AnnotatedWithParams delegateCreator)
    {
        // 27-Nov-2023, tatu: [databind#4200] Need to resolve PropertyMetadata.
        //   And all we have is the actual Creator method; but for annotations
        //   we actually need the one parameter -- if there is one
        //   (NOTE! This would not work for case of more than one parameter with
        //   delegation, others injected)
        final BeanProperty property;

        if ((delegateCreator != null) && (delegateCreator.getParameterCount() == 1)) {
            AnnotatedMember delegator = delegateCreator.getParameter(0);
            PropertyMetadata propMd = _getSetterInfo(ctxt, delegator, delegateType);
            property = new BeanProperty.Std(TEMP_PROPERTY_NAME,
                    delegateType, null, delegator, propMd);
        } else {
            // No creator indicated; or Zero, or more than 2 arguments (since we don't
            // know which one is the  "real" delegating parameter. Although could possibly
            // figure it out if someone provides actual use case
            property = new BeanProperty.Std(TEMP_PROPERTY_NAME,
                    delegateType, null, delegateCreator,
                    PropertyMetadata.STD_OPTIONAL);
        }
        TypeDeserializer td = (TypeDeserializer)  delegateType.getTypeHandler();
        if (td == null) {
            td = ctxt.findTypeDeserializer(delegateType);
        }
        // 04-May-2018, tatu: [databind#2021] check if there's custom deserializer attached
        //    to type (resolved from parameter)
        ValueDeserializer<Object> dd = (ValueDeserializer<Object>) delegateType.getValueHandler();
        if (dd == null) {
            dd = findDeserializer(ctxt, delegateType, property);
        } else {
            dd = (ValueDeserializer<Object>) ctxt.handleSecondaryContextualization(dd, property, delegateType);
        }
        if (td != null) {
            td = td.forProperty(property);
            return new TypeWrappedDeserializer(td, dd);
        }
        return dd;
    }

    /**
     * Method essentially copied from {@code BasicDeserializerFactory},
     * needed to find {@link PropertyMetadata} for Delegating Creator,
     * for access to annotation-derived info.
     */
    protected PropertyMetadata _getSetterInfo(DeserializationContext ctxt,
            AnnotatedMember accessor, JavaType type)
    {
        final DeserializationConfig config = ctxt.getConfig();

        PropertyMetadata metadata = PropertyMetadata.STD_OPTIONAL;
        boolean needMerge = true;
        Nulls valueNulls = null;
        Nulls contentNulls = null;

        // NOTE: compared to `POJOPropertyBuilder`, we only have access to creator
        // parameter, not other accessors, so code bit simpler
        // Ok, first: does property itself have something to say?
        JsonSetter.Value propSetterInfo = ctxt.getAnnotationIntrospector()
                .findSetterInfo(config, accessor);
        if (propSetterInfo != null) {
            valueNulls = propSetterInfo.nonDefaultValueNulls();
            contentNulls = propSetterInfo.nonDefaultContentNulls();
        }
        // If not, config override?
        if (needMerge || (valueNulls == null) || (contentNulls == null)) {
            ConfigOverride co = config.getConfigOverride(type.getRawClass());
            JsonSetter.Value setterInfo = co.getNullHandling();
            if (setterInfo != null) {
                if (valueNulls == null) {
                    valueNulls = setterInfo.nonDefaultValueNulls();
                }
                if (contentNulls == null) {
                    contentNulls = setterInfo.nonDefaultContentNulls();
                }
            }
        }
        if (needMerge || (valueNulls == null) || (contentNulls == null)) {
            JsonSetter.Value setterInfo = config.getDefaultNullHandling();
            if (valueNulls == null) {
                valueNulls = setterInfo.nonDefaultValueNulls();
            }
            if (contentNulls == null) {
                contentNulls = setterInfo.nonDefaultContentNulls();
            }
        }
        if ((valueNulls != null) || (contentNulls != null)) {
            metadata = metadata.withNulls(valueNulls, contentNulls);
        }
        return metadata;
    }

    /**
     * Helper method that can be used to see if specified property is annotated
     * to indicate use of a converter for property value (in case of container types,
     * it is container type itself, not key or content type).
     *<p>
     * NOTE: returned deserializer is NOT yet contextualized, caller needs to take
     * care to do that.
     */
    protected ValueDeserializer<Object> _findConvertingDeserializer(DeserializationContext ctxt,
            SettableBeanProperty prop)
    {
        Object convDef = ctxt.getAnnotationIntrospector()
                .findDeserializationConverter(ctxt.getConfig(), prop.getMember());
        if (convDef != null) {
            Converter<Object,Object> conv = ctxt.converterInstance(prop.getMember(), convDef);
            JavaType delegateType = conv.getInputType(ctxt.getTypeFactory());
            // 25-Mar-2017, tatu: should not yet contextualize
//                ValueDeserializer<?> deser = ctxt.findContextualValueDeserializer(delegateType, prop);
            ValueDeserializer<?> deser = ctxt.findNonContextualValueDeserializer(delegateType);
            return new StdConvertingDeserializer<Object>(conv, delegateType, deser);
        }
        return null;
    }

    /**
     * Although most of post-processing is done in resolve(), we only get
     * access to referring property's annotations here; and this is needed
     * to support per-property ObjectIds.
     * We will also consider Shape transformations (read from Array) at this
     * point, since it may come from either Class definition or property.
     */
    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctxt,
            BeanProperty property)
    {
        // [databind#1622], [databind#3355]: due to cyclic dependencies, sometimes
        // resolve() called _after_ this method so we may need to separately resolve
        // Property-based Creator. This is WRONG -- this method should NOT modify its
        // state, but needs must
        if (_propertyBasedCreator == null && _valueInstantiator.canCreateFromObjectWith()) {
            // Let's guard state mutation wrt concurrency
            synchronized (_valueInstantiator) {
                // 13-Mar-2026, tatu: [kotlin-module#54]: guard against infinite recursion
                // when mutually-referencing types both use property-based @JsonCreator:
                // PropertyBasedCreator.construct() contextualizes creator properties,
                // which can recurse back to createContextual() for this same type.
                if (!_creatorBeingResolved) {
                    _creatorBeingResolved = true;
                    try {
                        SettableBeanProperty[] creatorProps = _valueInstantiator.getFromObjectArguments(ctxt.getConfig());
                        _propertyBasedCreator = PropertyBasedCreator.construct(
                                ctxt, _valueInstantiator, creatorProps, _beanProperties)
                                .withByNameInclusion(_ignorableProps, _includableProps);
                    } finally {
                        _creatorBeingResolved = false;
                    }
                }
            }
        }

        ObjectIdReader oir = _objectIdReader;

        // First: may have an override for Object Id:
        final AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
        final DeserializationConfig config = ctxt.getConfig();
        final AnnotatedMember accessor = (property == null) ? null : property.getMember();
        if (accessor != null) {
            ObjectIdInfo objectIdInfo = intr.findObjectIdInfo(config, accessor);
            if (objectIdInfo != null) { // some code duplication here as well (from BeanDeserializerFactory)
                // 2.1: allow modifications by "id ref" annotations as well:
                objectIdInfo = intr.findObjectReferenceInfo(config, accessor, objectIdInfo);

                Class<?> implClass = objectIdInfo.getGeneratorType();
                // Property-based generator is trickier
                JavaType idType;
                SettableBeanProperty idProp;
                ObjectIdGenerator<?> idGen;
                ObjectIdResolver resolver = ctxt.objectIdResolverInstance(accessor, objectIdInfo);
                if (implClass == ObjectIdGenerators.PropertyGenerator.class) {
                    PropertyName propName = objectIdInfo.getPropertyName();
                    idProp = findProperty(propName);
                    if (idProp == null) {
                        return ctxt.reportBadDefinition(_beanType, String.format(
                                "Invalid Object Id definition for %s: cannot find property with name %s",
                                ClassUtil.nameOf(handledType()), ClassUtil.name(propName)));
                    }
                    idType = idProp.getType();
                    idGen = new PropertyBasedObjectIdGenerator(objectIdInfo.getScope());
                } else { // other types are to be simpler
                    JavaType type = ctxt.constructType(implClass);
                    idType = ctxt.getTypeFactory().findTypeParameters(type, ObjectIdGenerator.class)[0];
                    idProp = null;
                    idGen = ctxt.objectIdGeneratorInstance(accessor, objectIdInfo);
                }
                ValueDeserializer<?> deser = ctxt.findRootValueDeserializer(idType);
                oir = ObjectIdReader.construct(idType, objectIdInfo.getPropertyName(),
                		idGen, deser, idProp, resolver);
            }
        }
        // either way, need to resolve serializer:
        BeanDeserializerBase contextual = this;
        if (oir != null && oir != _objectIdReader) {
            contextual = contextual.withObjectIdReader(oir);
        }

        // And possibly add more properties to ignore
        if (accessor != null) {
            contextual = _handleByNameInclusion(ctxt, intr, contextual, accessor);
        }

        // One more thing: are we asked to serialize POJO as array?
        JsonFormat.Value format = findFormatOverrides(ctxt, property, handledType());
        JsonFormat.Shape shape = null;
        if (format != null) {
            if (format.hasShape()) {
                shape = format.getShape();
            }
            // 16-May-2016, tatu: How about per-property case-insensitivity?
            Boolean B = format.getFeature(JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES);
            if (B != null) {
                // [databind#5962]: must rebuild from the (possibly filtered) contextual
                // BeanPropertyMap so that per-property @JsonIgnoreProperties exclusions
                // applied by _handleByNameInclusion() above are preserved.
                BeanPropertyMap propsOrig = contextual._beanProperties;
                BeanPropertyMap props = propsOrig.withCaseInsensitivity(B.booleanValue());
                if (props != propsOrig) {
                    contextual = contextual.withBeanProperties(props);
                    if (contextual._wrappedPropertyHandler != null) {
                        contextual._wrappedPropertyHandler = contextual._wrappedPropertyHandler
                                .withCaseInsensitivity(B.booleanValue(), ctxt.getConfig());
                    }
                }
            }
        }
        contextual.initNameMatcher(ctxt);
        if (shape == null) {
            shape = _serializationShape;
        }
        if (shape == JsonFormat.Shape.ARRAY) {
            if (contextual._wrappedPropertyHandler != null) {
                return (BeanDeserializerBase) ctxt.reportBadDefinition(_beanType, String.format(
                        "@JsonWrapped is not supported with @JsonFormat(shape=ARRAY) for %s",
                        ClassUtil.getTypeDescription(_beanType)));
            }
            // [databind#4277]: Detect incompatible combination of ARRAY shape with EXTERNAL_PROPERTY
            if (contextual._externalTypeIdHandler != null) {
                return (BeanDeserializerBase) ctxt.reportBadDefinition(_beanType,
                    """
Cannot use `@JsonFormat(shape=JsonFormat.Shape.ARRAY)` with `@JsonTypeInfo(include=JsonTypeInfo.As.EXTERNAL_PROPERTY)` for type %s: `EXTERNAL_PROPERTY` requires object-style JSON with named properties, but `ARRAY` shape uses positional JSON arrays.
Working alternatives:
1. Use `@JsonTypeInfo(include=JsonTypeInfo.As.PROPERTY)` - type ID inside value object
2. Use `@JsonTypeInfo(include=JsonTypeInfo.As.WRAPPER_ARRAY)` - wrap value with type
3. Implement a custom deserializer for protocol-specific requirements
                    """.formatted(ClassUtil.getTypeDescription(_beanType)));
            }
            contextual = contextual.asArrayDeserializer();
        }
        // [databind#1755]: If a contextual copy was created from a partially-resolved
        // deserializer (happens during recursive type resolution), its property
        // deserializers may not yet be contextualized (e.g. CollectionDeserializer
        // without content deserializer). Contextualize them here.
        // The flag also serves as recursion guard: setting it before contextualizing
        // prevents infinite recursion on self-referencing types.
        if (contextual != this && !_propertiesContextualized) {
            _propertiesContextualized = true;
            contextual._contextualizeProperties(ctxt);
        }
        return contextual;
    }

    /**
     * Helper method for [databind#1755]: contextualize property deserializers
     * of a contextual copy that may have been created from a partially-resolved
     * deserializer during recursive type resolution.
     *
     * @since 3.2
     */
    protected void _contextualizeProperties(DeserializationContext ctxt)
    {
        _propertiesContextualized = true;
        for (SettableBeanProperty origProp : _beanProperties) {
            ValueDeserializer<?> deser = origProp.getValueDeserializer();
            if (deser != null) {
                ValueDeserializer<?> newDeser = ctxt.handlePrimaryContextualization(
                        deser, origProp, origProp.getType());
                if (newDeser != deser) {
                    SettableBeanProperty newProp = origProp.withValueDeserializer(newDeser);
                    _beanProperties.replace(origProp, newProp);
                }
            }
        }
    }

    protected BeanDeserializerBase _handleByNameInclusion(DeserializationContext ctxt,
            AnnotationIntrospector intr,
            BeanDeserializerBase contextual,
            AnnotatedMember accessor)
    {
        final DeserializationConfig config = ctxt.getConfig();
        JsonIgnoreProperties.Value ignorals = intr.findPropertyIgnoralByName(config, accessor);

        // 30-Mar-2020, tatu: As per [databind#2627], need to also allow
        //    per-property override to "ignore all unknown".
        //  NOTE: there is no way to override with `false` because annotation
        //  defaults to `false` (i.e. cannot know if `false` is explicit value)
        if (ignorals.getIgnoreUnknown() && !_ignoreAllUnknown) {
            contextual = contextual.withIgnoreAllUnknown(true);
        }

        final Set<String> namesToIgnore = ignorals.findIgnoredForDeserialization();
        final Set<String> prevNamesToIgnore = contextual._ignorableProps;
        final Set<String> newNamesToIgnore;

        if (namesToIgnore.isEmpty()) {
            newNamesToIgnore = prevNamesToIgnore;
        } else if ((prevNamesToIgnore == null) || prevNamesToIgnore.isEmpty()) {
            newNamesToIgnore = namesToIgnore;
        } else {
            newNamesToIgnore = new HashSet<>(prevNamesToIgnore);
            newNamesToIgnore.addAll(namesToIgnore);
        }

        final Set<String> prevNamesToInclude = contextual._includableProps;
        final Set<String> newNamesToInclude = IgnorePropertiesUtil.combineNamesToInclude(prevNamesToInclude,
                intr.findPropertyInclusionByName(config, accessor).getIncluded());

        if (!Objects.equals(newNamesToIgnore, prevNamesToIgnore)
                || !Objects.equals(newNamesToInclude, prevNamesToInclude)) {
            contextual = contextual.withByNameInclusion(newNamesToIgnore, newNamesToInclude);
        }
        return contextual;
    }

    /**
     * Helper method called to see if given property is part of 'managed' property
     * pair (managed + back reference), and if so, handle resolution details.
     */
    protected SettableBeanProperty _resolveManagedReferenceProperty(DeserializationContext ctxt,
            SettableBeanProperty prop)
    {
        String refName = prop.getManagedReferenceName();
        if (refName == null) {
            return prop;
        }
        ValueDeserializer<?> valueDeser = prop.getValueDeserializer();
        SettableBeanProperty backProp = valueDeser.findBackReference(refName);
        if (backProp == null) {
            // [databind#3304]: Provide more informative error message when the property
            // is a container type with abstract/interface content type -- common case is
            // when @JsonBackReference only exists on a subtype, not on the declared
            // (abstract/interface) element type
            JavaType propType = prop.getType();
            String msg;
            JavaType ct;
            if (propType.isContainerType()
                    && (ct = propType.getContentType()) != null
                    && ct.isAbstract()) {
                msg = String.format(
"Cannot handle managed/back reference %s: no back reference property found from type %s"
+" (content type %s is abstract: `@JsonBackReference` must be defined on the abstract"
+" type or interface, not just on its subtypes)",
ClassUtil.name(refName), ClassUtil.getTypeDescription(propType),
ClassUtil.getTypeDescription(ct));
            } else {
                msg = "Cannot handle managed/back reference %s: no back reference property found from type %s".formatted(
                        ClassUtil.name(refName), ClassUtil.getTypeDescription(propType));
            }
            return ctxt.reportBadDefinition(_beanType, msg);
        }
        // also: verify that type is compatible
        JavaType referredType = _beanType;
        JavaType backRefType = backProp.getType();
        boolean isContainer = prop.getType().isContainerType();
        if (!backRefType.getRawClass().isAssignableFrom(referredType.getRawClass())) {
            ctxt.reportBadDefinition(_beanType, String.format(
                    "Cannot handle managed/back reference %s: back reference type (%s) not compatible with managed type (%s)",
                    ClassUtil.name(refName), ClassUtil.getTypeDescription(backRefType),
                    referredType.getRawClass().getName()));
        }
        return new ManagedReferenceProperty(prop, refName, backProp, isContainer);
    }

    /**
     * Method that wraps given property with {@link ObjectIdReferenceProperty}
     * in case where object id resolution is required.
     */
    protected SettableBeanProperty _resolvedObjectIdProperty(DeserializationContext ctxt,
            SettableBeanProperty prop)
    {
        ObjectIdInfo objectIdInfo = prop.getObjectIdInfo();
        ValueDeserializer<Object> valueDeser = prop.getValueDeserializer();
        ObjectIdReader objectIdReader = (valueDeser == null) ? null : valueDeser.getObjectIdReader(ctxt);
        if (objectIdInfo == null && objectIdReader == null) {
            return prop;
        }
        return new ObjectIdReferenceProperty(prop, objectIdInfo);
    }

    /**
     * Helper method called to see if given property might be so-called unwrapped
     * property: these require special handling.
     */
    protected NameTransformer _findPropertyUnwrapper(DeserializationContext ctxt,
            SettableBeanProperty prop)
    {
        AnnotatedMember am = prop.getMember();
        if (am != null) {
            NameTransformer unwrapper = ctxt.getAnnotationIntrospector().findUnwrappingNameTransformer(
                    ctxt.getConfig(), am);
            if (unwrapper != null) {
                return unwrapper;
            }
        }
        return null;
    }

    /**
     * Helper method that will handle gruesome details of dealing with properties
     * that have non-static inner class as value...
     */
    protected SettableBeanProperty _resolveInnerClassValuedProperty(DeserializationContext ctxt,
            SettableBeanProperty prop)
    {
        /* Should we encounter a property that has non-static inner-class
         * as value, we need to add some more magic to find the "hidden" constructor...
         */
        ValueDeserializer<Object> deser = prop.getValueDeserializer();
        // ideally wouldn't rely on it being BeanDeserializerBase; but for now it'll have to do
        if (deser instanceof BeanDeserializerBase bd) {
            ValueInstantiator vi = bd.getValueInstantiator();
            if (!vi.canCreateUsingDefault()) { // no default constructor
                Class<?> valueClass = prop.getType().getRawClass();
                // NOTE: almost same as `isNonStaticInnerClass()` but need to know enclosing...
                Class<?> enclosing = ClassUtil.getOuterClass(valueClass);
                // and is inner class of the bean class...
                if ((enclosing != null) && (enclosing == _beanType.getRawClass())) {
                    for (Constructor<?> ctor : valueClass.getConstructors()) {
                        if (ctor.getParameterCount() == 1) {
                            Class<?>[] paramTypes = ctor.getParameterTypes();
                            if (enclosing.equals(paramTypes[0])) {
                                if (ctxt.canOverrideAccessModifiers()) {
                                    ClassUtil.checkAndFixAccess(ctor, ctxt.isEnabled(MapperFeature.OVERRIDE_PUBLIC_ACCESS_MODIFIERS));
                                }
                                return new InnerClassProperty(prop, ctor);
                            }
                        }
                    }
                }
            }
        }
        return prop;
    }

    protected SettableBeanProperty _resolveMergeAndNullSettings(DeserializationContext ctxt,
            SettableBeanProperty prop, PropertyMetadata propMetadata)
    {
        PropertyMetadata.MergeInfo merge = propMetadata.getMergeInfo();
        // First mergeability
        if (merge != null) {
            ValueDeserializer<?> valueDeser = prop.getValueDeserializer();
            Boolean mayMerge = valueDeser.supportsUpdate(ctxt.getConfig());

            if (mayMerge == null) {
                // we don't really know if it's ok; so only use if explicitly specified
                if (merge.fromDefaults) {
                    return prop;
                }
            } else if (!mayMerge.booleanValue()) { // prevented
                if (!merge.fromDefaults) {
                    // If attempt was made via explicit annotation/per-type config override,
                    // should be reported; may or may not result in exception
                    ctxt.handleBadMerge(valueDeser);
                }
                return prop;
            }
            // Anyway; if we get this far, do enable merging
            AnnotatedMember accessor = merge.getter;
            accessor.fixAccess(ctxt.isEnabled(MapperFeature.OVERRIDE_PUBLIC_ACCESS_MODIFIERS));
            if (!(prop instanceof SetterlessProperty)) {
                prop = MergingSettableBeanProperty.construct(prop, accessor);
            }
        }

        // And after this, see if we require non-standard null handling
        NullValueProvider nuller = findValueNullProvider(ctxt, prop, propMetadata);
        if (nuller != null) {
            prop = prop.withNullProvider(nuller);
        }
        return prop;
    }

    /*
    /**********************************************************************
    /* Public accessors; null/empty value providers
    /**********************************************************************
     */

    @Override
    public AccessPattern getNullAccessPattern() {
        // POJO types do not have custom `null` values
        return AccessPattern.ALWAYS_NULL;
    }

    @Override
    public AccessPattern getEmptyAccessPattern() {
        // Empty values cannot be shared
        return AccessPattern.DYNAMIC;
    }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt) throws JacksonException {
        // 20-Nov-2022, tatu: Ok one more complication; may want to consider
        //     EITHER default Creator OR properties-one with no args.
        //     But that is encapsulated by `ValueInstantiator` now
        // return _valueInstantiator.createUsingDefault(ctxt);
        return _valueInstantiator.createUsingDefaultOrWithoutArguments(ctxt);
    }

    /*
    /**********************************************************************
    /* Public accessors; other
    /**********************************************************************
     */

    @Override
    public boolean isCachable() { return true; }

    /**
     * Accessor for checking whether this deserializer is operating
     * in case-insensitive manner.
     *
     * @return True if this deserializer should match property names without
     *    considering casing; false if case has to match exactly.
     *
     * @since 2.12
     */
    public boolean isCaseInsensitive() {
        return _beanProperties.isCaseInsensitive();
    }

    @Override // since 2.9
    public Boolean supportsUpdate(DeserializationConfig config) {
        // although with possible caveats, yes, values can be updated
        // 23-Oct-2016, tatu: Perhaps in future could and should verify from
        //   bean settings...
        return Boolean.TRUE;
    }

    @Override
    public Class<?> handledType() {
        return _beanType.getRawClass();
    }

    /**
     * Overridden to return true for those instances that are
     * handling value for which Object Identity handling is enabled
     * (either via value type or referring property).
     */
    @Override
    public ObjectIdReader getObjectIdReader(DeserializationContext ctxt) {
        return _objectIdReader;
    }

    /**
     * Accessor for checking if the POJO handled by this deserializer has given
     *    physical property (regular or unwrapped, not including
     *    "any properties".
     *
     * @param propertyName Property to check
     *
     * @return True if the POJO handled by this deserializer has given
     *    physical property (regular or unwrapped); not including
     *    "any properties"
     */
    public boolean hasProperty(String propertyName) {
        // normal properties
        if (_beanProperties.findDefinition(propertyName) != null) {
            return true;
        }
        // 19-Dec-2025: [databind#650] Check unwrapped properties too.
        if (_unwrappedPropertyHandler != null) {
            if (_unwrappedPropertyHandler.hasUnwrappedProperty(propertyName)) {
                return true;
            }
        }
        // 19-Dec-2025: [databind#650] but should "any-setter" be considered too?
        // if (_anySetter != null) {
        //     return true;
        // }
        return false;
    }

    public boolean hasViews() {
        return _needViewProcesing;
    }

    /**
     * Whether the vanilla fast path may be used for this call.
     * View processing is required only when a view is actually active,
     * so the fast path is also valid for beans with views if no view is active.
     * See [databind#6219].
     *
     * @since 3.3
     */
    protected final boolean _useVanillaProcessing(DeserializationContext ctxt) {
        return _vanillaProcessing
                && (!_needViewProcesing || (ctxt.getActiveView() == null));
    }

    @Override
    public boolean hasAnySetter() {
        return _anySetter != null;
    }

    @Override // @since 3.4
    public boolean acceptsUnwrappedProperty(String propName) {
        return ((_anySetter != null) && (_anySetter.nameToSet(propName) != null))
                // Aliases do not get prefix/suffix
                || (_beanProperties.getNameMatcher().matchName(propName) >= 0)
                // Nor do properties with external type id, or the type ids
                || ((_externalTypeIdHandler != null)
                        && _externalTypeIdHandler.handlesProperty(propName))
                || ((_unwrappedPropertyHandler != null)
                        && _unwrappedPropertyHandler.hasUnwrappedProperty(propName));
    }

    private static Set<String> _transformNames(Set<String> names, NameTransformer transformer) {
        if (names == null) {
            return null;
        }
        Set<String> result = new HashSet<>();
        for (String name : names) {
            result.add(transformer.transform(name));
        }
        return result;
    }

    @Override // @since 3.4
    public void collectCaseInsensitivePropertyNamesTo(Set<String> names) {
        // Same names as with `collectAllPropertyNamesTo()`, but only ones that are
        // matched case-insensitively
        if (_beanProperties.isCaseInsensitive()) {
            final Locale locale = _beanProperties.getLocale();
            Set<String> ownNames = new HashSet<>();
            for (SettableBeanProperty prop : _beanProperties) {
                ownNames.add(prop.getName());
            }
            _beanProperties.collectAliasNames(ownNames);
            for (String name : ownNames) {
                names.add(name.toLowerCase(locale));
            }
        }
        if (_unwrappedPropertyHandler != null) {
            _unwrappedPropertyHandler.collectCaseInsensitivePropertyNamesTo(names);
        }
    }

    /**
     * Accessor for checking number of deserialized properties.
     */
    public int getPropertyCount() {
        return _beanProperties.size();
    }

    /**
     * [databind#1921]: Check whether any property can assign a value into an
     * existing instance — either via setter/field mutator, any-setter, or as
     * a {@link CreatorProperty} that has a fallback setter. Returns false for
     * fully-immutable types whose only assignment path is via {@code @JsonCreator}.
     * Result is cached lazily in {@link #_hasUpdateablePropertiesFlag}.
     *
     * @since 3.2
     */
    protected boolean _hasUpdateableProperties() {
        Boolean cached = _hasUpdateablePropertiesFlag;
        if (cached != null) {
            return cached;
        }
        boolean result = _computeHasUpdateableProperties();
        _hasUpdateablePropertiesFlag = result;
        return result;
    }

    private boolean _computeHasUpdateableProperties() {
        if (_anySetter != null) {
            return true;
        }
        for (SettableBeanProperty prop : _beanProperties) {
            if (prop instanceof CreatorProperty property) {
                if (property.hasFallbackSetter()) {
                    return true;
                }
            } else {
                return true;
            }
        }
        return false;
    }

    @Override
    public Collection<Object> getKnownPropertyNames() {
        ArrayList<Object> names = new ArrayList<>();
        for (SettableBeanProperty prop : _beanProperties) {
            names.add(prop.getName());
        }
        // 22-Nov-2017, tatu: Won't quite work yet...
        /*
        if (_unwrappedPropertyHandler != null) {
            for (SettableBeanProperty prop : _unwrappedPropertyHandler.getHandledProperties()) {
                names.add(prop.getName());
            }
        }
        */
        return names;
    }

    @Override
    public void collectAllPropertyNamesTo(Set<String> names) {
        for (SettableBeanProperty prop : _beanProperties) {
            names.add(prop.getName());
        }
        // [databind#5911]: also include alias names so outer bean can route
        // @JsonAlias-matched properties into this unwrapped deserializer.
        _beanProperties.collectAliasNames(names);
        if (_unwrappedPropertyHandler != null) {
            _unwrappedPropertyHandler.collectUnwrappedPropertyNamesTo(names);
        }
    }

    @Override
    public JavaType getValueType() { return _beanType; }

    @Override // since 2.12
    public LogicalType logicalType() {
        return LogicalType.POJO;
    }

    /**
     * Accessor for iterating over properties this deserializer uses; with
     * the exception that properties passed via Creator methods
     * (specifically, "property-based constructor") are not included,
     * but can be accessed separate by calling
     * {@link #creatorProperties}
     */
    public Iterator<SettableBeanProperty> properties()
    {
        if (_beanProperties == null) {
            throw new IllegalStateException("Can only call after BeanDeserializer has been resolved");
        }
        return _beanProperties.iterator();
    }

    /**
     * Accessor for finding properties that represents values to pass
     * through property-based creator method (constructor or
     * factory method)
     */
    public Iterator<SettableBeanProperty> creatorProperties()
    {
        if (_propertyBasedCreator == null) {
            return Collections.<SettableBeanProperty>emptyList().iterator();
        }
        return _propertyBasedCreator.properties().iterator();
    }

    public SettableBeanProperty findProperty(PropertyName propertyName)
    {
        return findProperty(propertyName.getSimpleName());
    }

    /**
     * Accessor for finding the property with given name, if POJO
     * has one. Name used is the external name, i.e. name used
     * in external data representation (JSON).
     *<p>
     * NOTE: does NOT match "unwrapped" properties POJO contains (if any).
     */
    protected SettableBeanProperty findProperty(String propertyName)
    {
        SettableBeanProperty prop = (_beanProperties == null) ?
                null : _beanProperties.findDefinition(propertyName);
        if (prop == null && _propertyBasedCreator != null) {
            prop = _propertyBasedCreator.findCreatorProperty(propertyName);
        }
        return prop;
    }

    /**
     * Alternate find method that tries to locate a property with given
     * <code>property index</code>.
     * Note that access by index is not necessarily faster than by name,
     * since properties are not directly indexable; however, for most
     * instances difference is not significant as number of properties
     * is low.
     */
    public SettableBeanProperty findProperty(int propertyIndex)
    {
        SettableBeanProperty prop = (_beanProperties == null) ?
                null : _beanProperties.findDefinition(propertyIndex);
        if (prop == null && _propertyBasedCreator != null) {
            prop = _propertyBasedCreator.findCreatorProperty(propertyIndex);
        }
        return prop;
    }

    /**
     * Method needed by {@link BeanDeserializerFactory} to properly link
     * managed- and back-reference pairs.
     */
    @Override
    public SettableBeanProperty findBackReference(String logicalName)
    {
        if (_backRefs == null) {
            return null;
        }
        return _backRefs.get(logicalName);
    }

    @Override // ValueInstantiator.Gettable
    public ValueInstantiator getValueInstantiator() {
        return _valueInstantiator;
    }

    /*
    /**********************************************************************
    /* Partial deserializer implementation
    /**********************************************************************
     */

    /**
     * General version used when handling needs more advanced
     * features.
     */
    public abstract Object deserializeFromObject(JsonParser p, DeserializationContext ctxt)
        throws JacksonException;

    @Override
    public Object deserializeWithType(JsonParser p, DeserializationContext ctxt,
            TypeDeserializer typeDeserializer)
        throws JacksonException
    {
        // 16-Feb-2012, tatu: ObjectId may be used as well... need to check that first
        if (_objectIdReader != null) {
            // 05-Aug-2013, tatu: May use native Object Id
            if (p.canReadObjectId()) {
                Object id = p.getObjectId();
                if (id != null) {
                    Object ob = typeDeserializer.deserializeTypedFromObject(p, ctxt);
                    return _handleTypedObjectId(p, ctxt, ob, id);
                }
            }
            // or, Object Ids Jackson explicitly sets
            JsonToken t = p.currentToken();
            if (t != null) {
                // Most commonly, a scalar (int id, uuid String, ...)
                if (t.isScalarValue()) {
                    return deserializeFromObjectId(p, ctxt);
                }
                // but, with 2.5+, a simple Object-wrapped value also legal:
                // [databind#4014]: only consume START_OBJECT when Object Id may
                // actually be serialized as an Object; otherwise we'd advance
                // past START_OBJECT without consuming the matching END_OBJECT.
                if (_objectIdReader.maySerializeAsObject()) {
                    if (t == JsonToken.START_OBJECT) {
                        t = p.nextToken();
                    }
                    if ((t == JsonToken.PROPERTY_NAME)
                            && _objectIdReader.isValidReferencePropertyName(p.currentName(), p)) {
                        return deserializeFromObjectId(p, ctxt);
                    }
                }
            }
        }
        // In future could check current token... for now this should be enough:
        return typeDeserializer.deserializeTypedFromObject(p, ctxt);
    }

    /**
     * Off-lined method called to handle "native" Object Id that has been read
     * and known to be associated with given deserialized POJO.
     */
    protected Object _handleTypedObjectId(JsonParser p, DeserializationContext ctxt,
            Object pojo, Object rawId)
        throws JacksonException
    {
        // One more challenge: type of id may not be type of property we are expecting
        // later on; specifically, numeric ids vs Strings.
        ValueDeserializer<Object> idDeser = _objectIdReader.getDeserializer();
        final Object id;

        // Ok, this is bit ridiculous; let's see if conversion is needed:
        if (idDeser.handledType() == rawId.getClass()) {
            // nope: already same type
            id = rawId;
        } else {
            id = _convertObjectId(p, ctxt, rawId, idDeser);
        }

        ReadableObjectId roid = ctxt.findObjectId(id, _objectIdReader.generator, _objectIdReader.resolver);
        // [dataformats-text#292]: skip if already bound to this object
        // (may happen with polymorphic builder deserialization where the subtype
        // deserializer already handled ObjectId binding via finishBuild/updateObjectId)
        if (roid.resolve() != pojo) {
            // [databind#5909]: builder-based path will rebuild via finishBuild
            if (this instanceof BuilderBasedDeserializer) {
                roid.markMayRebind();
            }
            roid.bindItem(ctxt, pojo);
        }
        // also: may need to set a property value as well
        SettableBeanProperty idProp = _objectIdReader.idProperty;
        if (idProp != null) {
            // [databind#4729] Records/Creators do not have setters, skip
            if (idProp.isCreatorProperty()) {
                return pojo;
            }
            return idProp.setAndReturn(ctxt, pojo, id);
        }
        return pojo;
    }

    /**
     * Helper method we need to do necessary conversion from whatever native object id
     * type is, into declared type that Jackson internals expect. This may be
     * simple cast (for String ids), or something more complicated; in latter
     * case we may need to create bogus content buffer to allow use of
     * id deserializer.
     */
    @SuppressWarnings("resource") // TokenBuffers don't need close, nor parser thereof
    protected Object _convertObjectId(JsonParser p, DeserializationContext ctxt,
            Object rawId, ValueDeserializer<Object> idDeser)
        throws JacksonException
    {
        TokenBuffer buf = ctxt.bufferForInputBuffering(p);
        if (rawId instanceof String rString) {
            buf.writeString(rString);
        } else if (rawId instanceof Long rLong) {
            buf.writeNumber(rLong.longValue());
        } else if (rawId instanceof Integer rInt) {
            buf.writeNumber(rInt.intValue());
        } else {
            // should we worry about UUIDs? They should be fine, right?
            // 07-Aug-2014, tatu: Maybe, but not necessarily; had issues with
            //   Smile format; [dataformat-smile#19], possibly related.
            // 01-Sep-2016, tatu: For non-JSON, might want to consider `writeEmbeddedObject`
            //   but that won't work for default impl (JSON and most dataformats)
            buf.writePOJO(rawId);
        }
        JsonParser bufParser = buf.asParserOnFirstToken(ctxt);
        return idDeser.deserialize(bufParser, ctxt);
    }

    /**
     * Alternative deserialization method used when we expect to see Object Id;
     * if so, we will need to ensure that the Id is seen before anything
     * else, to ensure that it is available for solving references,
     * even if JSON itself is not ordered that way. This may require
     * buffering in some cases, but usually just a simple lookup to ensure
     * that ordering is correct.
     *<p>
     * Used by both {@link BeanDeserializer} and
     * {@link BuilderBasedDeserializer} (since 3.2, [databind#1496]).
     */
    protected Object deserializeWithObjectId(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        return deserializeFromObject(p, ctxt);
    }

    /**
     * Method called in cases where it looks like we got an Object Id
     * to parse and use as a reference.
     */
    protected Object deserializeFromObjectId(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        Object id = _objectIdReader.readObjectReference(p, ctxt);
        ReadableObjectId roid = ctxt.findObjectId(id, _objectIdReader.generator, _objectIdReader.resolver);
        // do we have it resolved?
        Object pojo = roid.resolve();
        if (pojo == null) { // not yet; should wait...
            throw new UnresolvedForwardReference(p,
                    "Could not resolve Object Id ["+id+"] (for "+_beanType+").",
                    p.currentLocation(), roid);
        }
        return pojo;
    }

    protected Object deserializeFromObjectUsingNonDefault(JsonParser p,
            DeserializationContext ctxt)
        throws JacksonException
    {
        // 02-Jul-2024, tatu: [databind#4602] Need to tweak regular and "array" delegating
        //   Creator handling
        final ValueDeserializer<Object> delegateDeser = _delegateDeserializer(p);
        if (delegateDeser != null) {
            // [databind#5909]: signal delegate-bind-pending so that any ROID
            // bound during delegate deserialization retains resolved Referrings
            // — needed for collection-property forward refs to be rebound after
            // updateObjectId(delegate, bean) below.
            final boolean track = _objectIdReader != null;
            if (track) {
                ctxt.enterDelegateBindPending();
            }
            final Object delegate;
            try {
                delegate = delegateDeser.deserialize(p, ctxt);
            } finally {
                if (track) {
                    ctxt.exitDelegateBindPending();
                }
            }
            final Object bean = _valueInstantiator.createUsingDelegate(ctxt, delegate);
            if (_injectables != null) {
                injectValues(ctxt, bean);
            }
            // [databind#1706]: if ObjectId was bound to delegate, re-bind to final bean
            if (_objectIdReader != null && bean != delegate) {
                ctxt.updateObjectId(delegate, bean);
            }
            return bean;
        }
        if (_propertyBasedCreator != null) {
            return _deserializeUsingPropertyBased(p, ctxt);
        }
        // 25-Jan-2017, tatu: We do not actually support use of Creators for non-static
        //   inner classes -- with one and only one exception; that of default constructor!
        //   -- so let's indicate it
        Class<?> raw = _beanType.getRawClass();
        // [databind#3229]: Give a more specific message for local/anonymous classes
        if (ClassUtil.isLocalType(raw, true) != null) {
            return ctxt.handleMissingInstantiator(raw, null, p,
"cannot construct instance of local/anonymous class (consider using `readerForUpdating()` to update an existing instance instead)");
        }
        if (ClassUtil.isNonStaticInnerClass(raw)) {
            return ctxt.handleMissingInstantiator(raw, null, p,
"non-static inner classes like this can only by instantiated using default, no-argument constructor");
        }
        // 01-May-2022, tatu: [databind#3417] special handling for (Graal) native images
        if (NativeImageUtil.needsReflectionConfiguration(raw)) {
            return ctxt.handleMissingInstantiator(raw, null, p,
"cannot deserialize from Object value (no delegate- or property-based Creator): this appears to be a native image, in which case you may need to configure reflection for the class that is to be deserialized");
        }
        return ctxt.handleMissingInstantiator(raw, getValueInstantiator(), p,
"cannot deserialize from Object value (no delegate- or property-based Creator)");
    }

    protected abstract Object _deserializeUsingPropertyBased(final JsonParser p,
            final DeserializationContext ctxt) throws JacksonException;

    public Object deserializeFromNumber(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // First things first: id Object Id is used, most likely that's it
        if (_objectIdReader != null) {
            return deserializeFromObjectId(p, ctxt);
        }
        final ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
        NumberType nt = p.getNumberType();
        if (nt == NumberType.INT) {
            if (delegateDeser != null) {
                // [databind#6652]: `createFromInt()` can use `long` creator too
                if (!_valueInstantiator.canCreateFromInt()
                        && !_valueInstantiator.canCreateFromLong()) {
                    Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                            delegateDeser.deserialize(p, ctxt));
                    if (_injectables != null) {
                        injectValues(ctxt, bean);
                    }
                    return bean;
                }
            }
            return _valueInstantiator.createFromInt(ctxt, p.getIntValue());
        }
        if (nt == NumberType.LONG) {
            if (delegateDeser != null) {
                if (!_valueInstantiator.canCreateFromLong()) {
                    Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                            delegateDeser.deserialize(p, ctxt));
                    if (_injectables != null) {
                        injectValues(ctxt, bean);
                    }
                    return bean;
                }
            }
            return _valueInstantiator.createFromLong(ctxt, p.getLongValue());
        }
        if (nt == NumberType.BIG_INTEGER) {
            if (delegateDeser != null) {
                if (!_valueInstantiator.canCreateFromBigInteger()) {
                    Object bean = _valueInstantiator.createUsingDelegate(ctxt, delegateDeser.deserialize(p, ctxt));
                    if (_injectables != null) {
                        injectValues(ctxt, bean);
                    }
                    return bean;
                }
            }
            return _valueInstantiator.createFromBigInteger(ctxt, p.getBigIntegerValue());
        }

        return ctxt.handleMissingInstantiator(handledType(), getValueInstantiator(), p,
                "no suitable creator method found to deserialize from Number value (%s)",
                p.getNumberValue());
    }

    public Object deserializeFromString(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // First things first: id Object Id is used, most likely that's it
        if (_objectIdReader != null) {
            return deserializeFromObjectId(p, ctxt);
        }
        // Bit complicated if we have delegating creator; may need to use it,
        // or might not...
        ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
        if (delegateDeser != null) {
            if (!_valueInstantiator.canCreateFromString()) {
                Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                        delegateDeser.deserialize(p, ctxt));
                if (_injectables != null) {
                    injectValues(ctxt, bean);
                }
                return bean;
            }
        }
        return _deserializeFromString(p, ctxt);
    }

    /**
     * Method called to deserialize POJO value from a JSON floating-point
     * number.
     */
    public Object deserializeFromDouble(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        NumberType t = p.getNumberType();
        // no separate methods for taking float...
        if ((t == NumberType.DOUBLE) || (t == NumberType.FLOAT)) {
            ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
            if (delegateDeser != null) {
                if (!_valueInstantiator.canCreateFromDouble()) {
                    Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                            delegateDeser.deserialize(p, ctxt));
                    if (_injectables != null) {
                        injectValues(ctxt, bean);
                    }
                    return bean;
                }
            }
            return _valueInstantiator.createFromDouble(ctxt, p.getDoubleValue());
        }

        if (t == NumberType.BIG_DECIMAL) {
            ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
            if (delegateDeser != null) {
                if (!_valueInstantiator.canCreateFromBigDecimal()) {
                    Object bean = _valueInstantiator.createUsingDelegate(ctxt, delegateDeser.deserialize(p, ctxt));
                    if (_injectables != null) {
                        injectValues(ctxt, bean);
                    }
                    return bean;
                }
            }

            return _valueInstantiator.createFromBigDecimal(ctxt, p.getDecimalValue());
        }

        return ctxt.handleMissingInstantiator(handledType(), getValueInstantiator(), p,
                "no suitable creator method found to deserialize from Number value (%s)",
                p.getNumberValue());
    }

    /**
     * Method called to deserialize POJO value from a JSON boolean value (true, false)
     */
    public Object deserializeFromBoolean(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
        if (delegateDeser != null) {
            if (!_valueInstantiator.canCreateFromBoolean()) {
                Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                        delegateDeser.deserialize(p, ctxt));
                if (_injectables != null) {
                    injectValues(ctxt, bean);
                }
                return bean;
            }
        }
        boolean value = p.hasToken(JsonToken.VALUE_TRUE);
        return _valueInstantiator.createFromBoolean(ctxt, value);
    }

    public Object deserializeFromEmbedded(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        // First things first: id Object Id is used, most likely that's it; specifically,
        // true for UUIDs when written as binary (with Smile, other binary formats)
        if (_objectIdReader != null) {
            return deserializeFromObjectId(p, ctxt);
        }
        // 26-Jul-2017, tatu: as per [databind#1711] need to support delegating case too
        ValueDeserializer<Object> delegateDeser = _delegateDeserializer();
        if (delegateDeser != null) {
            if (!_valueInstantiator.canCreateFromString()) {
                Object bean = _valueInstantiator.createUsingDelegate(ctxt,
                        delegateDeser.deserialize(p, ctxt));
                if (_injectables != null) {
                    injectValues(ctxt, bean);
                }
                return bean;
            }
        }

        // 26-Jul-2017, tatu: related to [databind#1711], let's actually verify assignment
        //    compatibility before returning. Bound to catch misconfigured cases and produce
        //    more meaningful exceptions.
        Object value = p.getEmbeddedObject();
        if (value != null) {
            if (!_beanType.isTypeOrSuperTypeOf(value.getClass())) {
                // allow this to be handled...
                value = ctxt.handleWeirdNativeValue(_beanType, value, p);
            }
        }
        return value;
    }

    protected final ValueDeserializer<Object> _delegateDeserializer() {
        ValueDeserializer<Object> deser = _delegateDeserializer;
        if (deser == null) {
            deser = _arrayDelegateDeserializer;
        }
        return deser;
    }

    /**
     * Alternate to {@link #_delegateDeserializer()} which will only consider
     * {@code _arrayDelegateDeserializer} if given {@link JsonParser} points to
     * {@link JsonToken#START_ARRAY} token.
     */
    protected final ValueDeserializer<Object> _delegateDeserializer(JsonParser p) {
        if (_delegateDeserializer == null) {
            // Note! Will not call `JsonParser.isExpectedArrayToken()` as that could
            // "transform" `JsonToken.START_OBJECT` into `JsonToken.START_ARRAY` and
            // here there is no strong expectation of Array value
            if (_arrayDelegateDeserializer != null) {
                // Alas, need bit elaborate logic: either JSON Array, OR no
                // Properties-based Creator
                if (p.hasToken(JsonToken.START_ARRAY)
                        || (_propertyBasedCreator == null)) {
                    return _arrayDelegateDeserializer;
                }
            }
        }
        return _delegateDeserializer;
    }

    /*
    /**********************************************************************
    /* Overridable helper methods
    /**********************************************************************
     */

    protected void injectValues(DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        for (ValueInjector injector : _injectables) {
            injector.inject(ctxt, bean);
        }
    }

    /**
     * Variant of {@link #injectValues} to call for an instance just created using
     * default Creator, before any of values from input are assigned: differs in that
     * values are also injected for {@code @JacksonInject(useInput = OptBoolean.TRUE)}
     * (to be overwritten by values from input, if any).
     *
     * @since 3.4
     */
    protected void injectValuesBeforeInput(DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        for (ValueInjector injector : _injectables) {
            injector.inject(ctxt, bean, true);
        }
    }

    /**
     * Method called to handle set of one or more unknown properties,
     * stored in their entirety in given {@link TokenBuffer}
     * (as field entries, name and value).
     */
    protected Object handleUnknownProperties(DeserializationContext ctxt,
            Object bean, TokenBuffer unknownTokens)
        throws JacksonException
    {
        // First: add closing END_OBJECT as marker
        unknownTokens.writeEndObject();

        // note: buffer does NOT have starting START_OBJECT
        JsonParser bufferParser = unknownTokens.asParser(ctxt);
        while (bufferParser.nextToken() != JsonToken.END_OBJECT) {
            String propName = bufferParser.currentName();
            // Unknown: let's call handler method
            bufferParser.nextToken();
            handleUnknownProperty(bufferParser, ctxt, bean, propName);
        }
        return bean;
    }

    /**
     * True when unknown properties can be skipped via {@code skipChildren()}
     * instead of buffered into a {@link TokenBuffer}. The buffer is otherwise
     * needed for polymorphic replay (tokens unknown to the base may be known
     * to a resolved subtype) or {@link #handleUnknownProperties}. Returns
     * true when {@link #_ignoreAllUnknown} is set, or (per [databind#5897])
     * the bean type is {@code final} (no subtype possible), no
     * {@link DeserializationProblemHandler}s are registered, and
     * {@link DeserializationFeature#FAIL_ON_UNKNOWN_PROPERTIES} is disabled.
     *<p>
     * May be overridden by subclasses (notably {@code BuilderBasedDeserializer})
     * where the type relevant to polymorphic replay differs from {@code _beanType}.
     *
     * @since 3.2
     */
    protected boolean _shouldSkipUnknowns(DeserializationContext ctxt) {
        if (_ignoreAllUnknown) {
            return true;
        }
        return _beanType.isFinal()
                && ctxt.getConfig().getProblemHandlers() == null
                && !ctxt.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    /**
     * Helper method for checking whether a property with given name from input,
     * one that did not match any property, is to be ignored as per
     * {@code @JsonIgnoreProperties}, {@code @JsonIncludeProperties} and other
     * name-based ignorals.
     *<p>
     * With case-insensitive property matching, names are matched case-insensitively
     * here too, the same way they would have matched properties. Which properties
     * are removed is still decided by exact names.
     *
     * @since 3.4
     */
    protected final boolean _isIgnoredName(String propName) {
        if (_caseInsensitiveIgnoreChecker != null) {
            // same Locale as property name matching uses
            return _caseInsensitiveIgnoreChecker.shouldIgnore(
                    propName.toLowerCase(_beanProperties.getLocale()));
        }
        return IgnorePropertiesUtil.shouldIgnore(propName, _ignorableProps, _includableProps);
    }

    // @since 3.4
    private IgnorePropertiesUtil.Checker _constructCaseInsensitiveIgnoreChecker() {
        if (!_beanProperties.isCaseInsensitive()) {
            return null;
        }
        return IgnorePropertiesUtil.buildCaseInsensitiveCheckerIfNeeded(_ignorableProps,
                _includableProps, _beanProperties.getLocale());
    }

    /**
     * Helper method called for an unknown property, when using "vanilla"
     * processing.
     *
     * @param beanOrBuilder Either POJO instance (if constructed), or builder
     *   (in case of builder-based approach), that has property we haven't been
     *   able to handle yet.
     */
    protected void handleUnknownVanilla(JsonParser p, DeserializationContext ctxt,
            Object beanOrBuilder, String propName)
        throws JacksonException
    {
        if (_isIgnoredName(propName)) {
            handleIgnoredProperty(p, ctxt, beanOrBuilder, propName);
        } else if (_anySetter != null) {
            if (_skipIfAnySetterNotInView(p, ctxt, propName)) {
                return;
            }
            try {
               // should we consider return type of any setter?
                _anySetter.deserializeAndSet(p, ctxt, beanOrBuilder, propName);
            } catch (Exception e) {
                throw wrapAndThrow(e, beanOrBuilder, propName, ctxt);
            }
        } else {
            // Unknown: let's call handler method
            handleUnknownProperty(p, ctxt, beanOrBuilder, propName);
        }
    }

    /**
     * Helper method called before passing a property value to "any setter":
     * if the any-setter is not visible in the active view (if any), value is
     * skipped (or, if {@link DeserializationFeature#FAIL_ON_UNEXPECTED_VIEW_PROPERTIES}
     * is enabled, an exception is thrown), same as with regular properties.
     *
     * @return {@code true} if value was skipped; {@code false} if it is to be
     *    passed to any-setter
     *
     * @since 3.4
     */
    protected boolean _skipIfAnySetterNotInView(JsonParser p, DeserializationContext ctxt,
            String propName)
        throws JacksonException
    {
        if (_needViewProcesing) {
            final Class<?> activeView = ctxt.getActiveView();
            if ((activeView != null) && !_anySetter.visibleInView(activeView)) {
                handlePropertyNotInView(p, ctxt, propName, activeView);
                return true;
            }
        }
        return false;
    }

    /**
     * Method called when a property value is encountered for a property
     * (or "any setter") not visible in the active view: value is skipped,
     * unless {@link DeserializationFeature#FAIL_ON_UNEXPECTED_VIEW_PROPERTIES}
     * is enabled, in which case an exception is thrown.
     *
     * @since 3.4
     */
    protected void handlePropertyNotInView(JsonParser p, DeserializationContext ctxt,
            String propName, Class<?> activeView)
        throws JacksonException
    {
        // [databind#437]: fields in other views to be considered as unknown properties
        if (ctxt.isEnabled(DeserializationFeature.FAIL_ON_UNEXPECTED_VIEW_PROPERTIES)) {
            ctxt.reportInputMismatch(handledType(),
                    String.format("Input mismatch while deserializing %s. Property '%s' is not part of current active view '%s'" +
                            " (disable 'DeserializationFeature.FAIL_ON_UNEXPECTED_VIEW_PROPERTIES' to allow)",
                            ClassUtil.nameOf(handledType()), propName, activeView.getName()));
        }
        p.skipChildren();
    }

    /**
     * Method called when a JSON property is encountered that has not matching
     * setter, any-setter or field, and thus cannot be assigned.
     */
    @Override
    protected void handleUnknownProperty(JsonParser p, DeserializationContext ctxt,
            Object beanOrClass, String propName)
        throws JacksonException
    {
        if (_ignoreAllUnknown) {
            p.skipChildren();
            return;
        }
        if (_isIgnoredName(propName)) {
            handleIgnoredProperty(p, ctxt, beanOrClass, propName);
            return;
        }
        // Otherwise use default handling (call handler(s); if not
        // handled, throw exception or skip depending on settings)
        super.handleUnknownProperty(p, ctxt, beanOrClass, propName);
    }

    /**
     * Method called when an explicitly ignored property (one specified with a
     * name to match, either by property annotation or class annotation) is encountered.
     */
    protected void handleIgnoredProperty(JsonParser p, DeserializationContext ctxt,
            Object beanOrClass, String propName)
        throws JacksonException
    {
        if (ctxt.isEnabled(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES)) {
            throw IgnoredPropertyException.from(p, beanOrClass, propName, getKnownPropertyNames());
        }
        p.skipChildren();
    }

    /**
     * Method called in cases where we may have polymorphic deserialization
     * case: that is, type of Creator-constructed bean is not the type
     * of deserializer itself. It should be a sub-class or implementation
     * class; either way, we may have more specific deserializer to use
     * for handling it.
     *
     * @param p (optional) If not null, parser that has more properties to handle
     *   (in addition to buffered properties); if null, all properties are passed
     *   in buffer
     */
    protected Object handlePolymorphic(JsonParser p, DeserializationContext ctxt,
            Object bean, TokenBuffer unknownTokens)
        throws JacksonException
    {
        // First things first: maybe there is a more specific deserializer available?
        ValueDeserializer<Object> subDeser = _findSubclassDeserializer(ctxt, bean, unknownTokens);
        if (subDeser != null) {
            if (unknownTokens != null) {
                // need to add END_OBJECT marker first
                unknownTokens.writeEndObject();
                JsonParser p2 = unknownTokens.asParserOnFirstToken(ctxt, p);
                bean = subDeser.deserialize(p2, ctxt, bean);
            }
            // Original parser may also have some leftovers
            if (p != null) {
                bean = subDeser.deserialize(p, ctxt, bean);
            }
            return bean;
        }
        // nope; need to use this deserializer. Unknowns we've seen so far?
        if (unknownTokens != null) {
            bean = handleUnknownProperties(ctxt, bean, unknownTokens);
        }
        // and/or things left to process via main parser?
        if (p != null) {
            bean = deserialize(p, ctxt, bean);
        }
        return bean;
    }

    /**
     * Helper method called to (try to) locate deserializer for given sub-type of
     * type that this deserializer handles.
     */
    protected ValueDeserializer<Object> _findSubclassDeserializer(DeserializationContext ctxt,
            Object bean, TokenBuffer unknownTokens)
        throws JacksonException
    {
        // First: maybe we have already created sub-type deserializer?
        final ClassKey classKey = new ClassKey(bean.getClass());
        ValueDeserializer<Object> subDeser = (_subDeserializers == null) ? null : _subDeserializers.get(classKey);
        if (subDeser != null) {
            return subDeser;
        }
        // If not, maybe we can locate one. First, need provider
        final JavaType type = ctxt.constructType(bean.getClass());
        /* 30-Jan-2012, tatu: Ideally we would be passing referring
         *   property; which in theory we could keep track of via
         *   ResolvableDeserializer (if we absolutely must...).
         *   But for now, let's not bother.
         */
//        subDeser = ctxt.findValueDeserializer(type, _property);
        subDeser = ctxt.findRootValueDeserializer(type);
        // Also, need to cache it
        if (subDeser != null) {
            if (_subDeserializers == null) {
                synchronized (this) {
                    if (_subDeserializers == null) {
                        _subDeserializers = new ConcurrentHashMap<>();
                    }
                }
            }
            _subDeserializers.put(classKey, subDeser);
        }
        return subDeser;
    }

    // [databind#6357]: content is an Object, so generic "cannot deserialize from
    // Number value" style message would be misleading. End-of-input has its own message.
    final Object _reportUnexpectedWithinObject(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        final JavaType type = getValueType(ctxt);
        final JsonToken t = p.currentToken();
        if (t == null) {
            return ctxt.handleUnexpectedToken(type, p);
        }
        return ctxt.handleUnexpectedToken(type, t, p,
                "Unexpected token (`JsonToken.%s`) within Object value of type %s: expected property name or `JsonToken.END_OBJECT`",
                t, ClassUtil.getTypeDescription(type));
    }

    /**
     * Helper method for handling unexpected views.
     * <p>
     * When a property is not in the active view it should be skipped silently unless
     * {@link DeserializationFeature#FAIL_ON_UNEXPECTED_VIEW_PROPERTIES} is enabled.
     * <p>
     * [databind#437, databind#6077]: Fields in other views should be considered unknown properties.
     *
     * @since 3.2.1
     */
    protected void handleUnexpectedView(JsonParser p, DeserializationContext ctxt,
            SettableBeanProperty property, Class<?> activeView)
        throws JacksonException
    {
        handlePropertyNotInView(p, ctxt, property.getName(), activeView);
    }

    /**
     * Helper method for POJO-as-Array deserializers that advances to the next token,
     * failing on end-of-input.
     *
     * @return True if the next token is {@code END_ARRAY}; false for any other token
     *
     * @since 3.3
     */
    protected final boolean _nextIsEndArray(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        final JsonToken t = p.nextToken();
        // [databind#6394]: must not keep looping on end-of-input
        if (t == null) {
            ctxt.reportInputMismatch(this, "Unexpected end-of-input in array");
        }
        return t == JsonToken.END_ARRAY;
    }

    /**
     * Helper method for POJO-as-Array deserializers that skips the current value, and any
     * values after it, up to the closing {@code END_ARRAY}.
     *
     * @since 3.3
     */
    protected final void _skipToEndArray(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        do {
            p.skipChildren();
        } while (!_nextIsEndArray(p, ctxt));
    }

    /*
    /**********************************************************************
    /* Helper methods for error reporting
    /**********************************************************************
     */

    /**
     * Helper method for determining name to report for a property whose value
     * could not be deserialized: name as found in input, if known; otherwise
     * logical name of the property. Input name may be unknown since not all
     * parsers expose it when positioned at a {@code START_OBJECT} or
     * {@code START_ARRAY} value (Avro backend being one example).
     *
     * @since 3.3
     */
    protected final String _failedPropertyName(String inputName, SettableBeanProperty prop) {
        return (inputName == null) ? prop.getName() : inputName;
    }

    /**
     * Method that will modify caught exception (passed in as argument)
     * as necessary to include reference information, and to ensure it
     * is a subtype of {@link DatabindException}, or an unchecked exception.
     *<p>
     * Rules for wrapping and unwrapping are bit complicated; essentially:
     *<ul>
     * <li>Errors are to be passed as is (if uncovered via unwrapping)
     * <li>{@code JacksonException} are to be passed as is
     *</ul>
     * The method always throws but declares its return type as
     * {@link DatabindException} in order to allow callers to invoke method as
     * {@code throw wrapAndThrow(...);} thereby ensuring complete code
     * coverage is possible. This also ensures that all call paths within
     * this method throw an exception; otherwise they would be required
     * to return.
     */
    public DatabindException wrapAndThrow(Throwable t, Object bean, String fieldName,
            DeserializationContext ctxt)
    {
        // 23-Aug-2022, tatu: Due to fix to prevent "double-array-wrapping", looks
        //    like 'fieldName' may occasionally be `null`; hence
        if (fieldName == null) {
            fieldName = "";
        }
        throw DatabindException.wrapWithPath(ctxt,
                throwOrReturnThrowable(ctxt, t),
                new JacksonException.Reference(bean, fieldName));
    }

    private Throwable throwOrReturnThrowable(DeserializationContext ctxt, Throwable t)
        throws JacksonException
    {
        // 05-Mar-2009, tatu: But one nasty edge is when we get
        //   StackOverflow: usually due to infinite loop. But that
        //   often gets hidden within an InvocationTargetException...
        while (t instanceof InvocationTargetException && t.getCause() != null) {
            t = t.getCause();
        }
        // Errors to be passed as is
        ClassUtil.throwIfError(t);
        // but note: JacksonExceptions are to be wrapped (except not DatabindException
        // but method called takes care of dealing with those)
        if ((t instanceof RuntimeException exception)
                && !(t instanceof JacksonException)) {
            boolean wrap = (ctxt == null) || ctxt.isEnabled(DeserializationFeature.WRAP_EXCEPTIONS);
            if (!wrap) { // [JACKSON-407] -- allow disabling wrapping for unchecked exceptions
                throw exception;
            }
        }
        return t;
    }

    protected Object wrapInstantiationProblem(DeserializationContext ctxt,Throwable t)
        throws JacksonException
    {
        while (t instanceof InvocationTargetException && t.getCause() != null) {
            t = t.getCause();
        }
        // Errors and "plain" IOExceptions to be passed as is
        ClassUtil.throwIfError(t);
        ClassUtil.throwIfJacksonE(t);
        boolean wrap = (ctxt == null) || ctxt.isEnabled(DeserializationFeature.WRAP_EXCEPTIONS);
        if (!wrap) {
            ClassUtil.throwIfRTE(t);
        }
        return ctxt.handleInstantiationProblem(_beanType.getRawClass(), null, t);
    }
}
