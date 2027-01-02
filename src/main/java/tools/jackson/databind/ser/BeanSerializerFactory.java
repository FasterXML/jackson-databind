package tools.jackson.databind.ser;

import java.io.Serial;
import java.util.*;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;

import tools.jackson.core.*;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.SerializerFactoryConfig;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.introspect.*;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.bean.WrappedPropertyGroupWriter;
import tools.jackson.databind.ser.impl.FilteredBeanPropertyWriter;
import tools.jackson.databind.ser.impl.ObjectIdWriter;
import tools.jackson.databind.ser.impl.PropertyBasedObjectIdGenerator;
import tools.jackson.databind.ser.impl.UnsupportedTypeSerializer;
import tools.jackson.databind.ser.jdk.MapEntryAsPOJOSerializer;
import tools.jackson.databind.ser.jdk.MapSerializer;
import tools.jackson.databind.ser.std.StdConvertingSerializer;
import tools.jackson.databind.ser.std.ToEmptyObjectSerializer;
import tools.jackson.databind.type.ReferenceType;
import tools.jackson.databind.util.*;
import tools.jackson.databind.util.SimpleBeanPropertyDefinition;

/**
 * Factory class that can provide serializers for any regular Java beans
 * (as defined by "having at least one get method recognizable as bean
 * accessor" -- where {@link Object#getClass} does not count);
 * as well as for "standard" JDK types. Latter is achieved
 * by delegating calls to {@link BasicSerializerFactory}
 * to find serializers both for "standard" JDK types (and in some cases,
 * sub-classes as is the case for collection classes like
 * {@link java.util.List}s and {@link java.util.Map}s) and bean (value)
 * classes.
 *<p>
 * Note about delegating calls to {@link BasicSerializerFactory}:
 * although it would be nicer to use linear delegation
 * for construction (to essentially dispatch all calls first to the
 * underlying {@link BasicSerializerFactory}; or alternatively after
 * failing to provide bean-based serializer}, there is a problem:
 * priority levels for detecting standard types are mixed. That is,
 * we want to check if a type is a bean after some of "standard" JDK
 * types, but before the rest.
 * As a result, "mixed" delegation used, and calls are NOT done using
 * regular {@link SerializerFactory} interface but rather via
 * direct calls to {@link BasicSerializerFactory}.
 *<p>
 * Finally, since all caching is handled by the serializer provider
 * (not factory) and there is no configurability, this
 * factory is stateless.
 * This means that a global singleton instance can be used.
 */
public class BeanSerializerFactory
    extends BasicSerializerFactory
    implements java.io.Serializable
{
    @Serial
    private static final long serialVersionUID = 3;

    /**
     * Like {@link BasicSerializerFactory}, this factory is stateless, and
     * thus a single shared global (== singleton) instance can be used
     * without thread-safety issues.
     */
    public final static BeanSerializerFactory instance = new BeanSerializerFactory(null);

    /*
    /**********************************************************************
    /* Life-cycle: creation, configuration
    /**********************************************************************
     */

    /**
     * Constructor for creating instances with specified configuration.
     */
    protected BeanSerializerFactory(SerializerFactoryConfig config)
    {
        super(config);
    }

    /**
     * Method used by module registration functionality, to attach additional
     * serializer providers into this serializer factory. This is typically
     * handled by constructing a new instance with additional serializers,
     * to ensure thread-safe access.
     */
    @Override
    public SerializerFactory withConfig(SerializerFactoryConfig config)
    {
        if (_factoryConfig == config) {
            return this;
        }
        /* 22-Nov-2010, tatu: Handling of subtypes is tricky if we do immutable-with-copy-ctor;
         *    and we pretty much have to here either choose between losing subtype instance
         *    when registering additional serializers, or losing serializers.
         *    Instead, let's actually just throw an error if this method is called when subtype
         *    has not properly overridden this method; this to indicate problem as soon as possible.
         */
        ClassUtil.verifyMustOverride(BeanSerializerFactory.class, this, "withConfig");
        return new BeanSerializerFactory(config);
    }

    /*
    /**********************************************************************
    /* SerializerFactory impl
    /**********************************************************************
     */

    /**
     * Main serializer constructor method. We will have to be careful
     * with respect to ordering of various method calls: essentially
     * we want to reliably figure out which classes are standard types,
     * and which are beans. The problem is that some bean Classes may
     * implement standard interfaces (say, {@link java.lang.Iterable}.
     *<p>
     * Note: sub-classes may choose to complete replace implementation,
     * if they want to alter priority of serializer lookups.
     */
    @Override
    @SuppressWarnings("unchecked")
    public ValueSerializer<Object> createSerializer(SerializationContext ctxt, JavaType origType,
            BeanDescription.Supplier beanDescRef, JsonFormat.Value formatOverrides)
    {
        // Very first thing, let's check if there is explicit serializer annotation:
        ValueSerializer<?> ser = findSerializerFromAnnotation(ctxt,
                beanDescRef.getClassInfo());
        if (ser != null) {
            return (ValueSerializer<Object>) ser;
        }
        final SerializationConfig config = ctxt.getConfig();
        boolean staticTyping;
        // Next: we may have annotations that further indicate actual type to use (a super type)
        JavaType type;

        try {
            type = config.getAnnotationIntrospector()
                    .refineSerializationType(config, beanDescRef.getClassInfo(), origType);
        } catch (JacksonException e) {
            return ctxt.reportBadTypeDefinition(beanDescRef, e.getMessage());
        }
        if (type == origType) { // no changes, won't force static typing
            staticTyping = false;
        } else { // changes; assume static typing; plus, need to re-introspect if class differs
            staticTyping = true;
            if (!type.hasRawClass(origType.getRawClass())) {
                beanDescRef = ctxt.lazyIntrospectBeanDescription(type);
            }
        }
        // Slight detour: do we have a Converter to consider?
        Converter<Object,Object> conv = config.findSerializationConverter(beanDescRef.getClassInfo());
        if (conv != null) { // yup, need converter
            JavaType delegateType = conv.getOutputType(ctxt.getTypeFactory());

            // One more twist, as per [databind#288]; probably need to get new BeanDesc
            if (!delegateType.hasRawClass(type.getRawClass())) {
                beanDescRef = ctxt.lazyIntrospectBeanDescription(delegateType);
                // [#359]: explicitly check (again) for @JsonSerialize...
                ser = findSerializerFromAnnotation(ctxt, beanDescRef.getClassInfo());
            }
            // [databind#731]: Should skip if nominally java.lang.Object
            if ((ser == null) && !delegateType.isJavaLangObject()) {
                ser = _createSerializer2(ctxt, beanDescRef, delegateType, formatOverrides, true);
            }
            return new StdConvertingSerializer(conv, delegateType, ser, null);
        }
        // No, regular serializer
        return (ValueSerializer<Object>) _createSerializer2(ctxt, beanDescRef, type, formatOverrides, staticTyping);
    }

    protected ValueSerializer<?> _createSerializer2(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef, JavaType type, JsonFormat.Value formatOverrides,
            boolean staticTyping)
    {
        ValueSerializer<?> ser = null;
        final SerializationConfig config = ctxt.getConfig();

        // Container types differ from non-container types
        // (note: called method checks for module-provided serializers)
        if (type.isContainerType()) {
            if (!staticTyping) {
                staticTyping = usesStaticTyping(config, beanDescRef);
            }
            // 03-Aug-2012, tatu: As per [databind#40], may require POJO serializer...
            ser =  buildContainerSerializer(ctxt, type, beanDescRef, formatOverrides, staticTyping);
            // Will return right away, since called method does post-processing:
            if (ser != null) {
                return ser;
            }
        } else {
            if (type.isReferenceType()) {
                ser = findReferenceSerializer(ctxt, (ReferenceType) type, beanDescRef,
                        formatOverrides, staticTyping);
            } else if (type.isEnumType()) {
                for (Serializers serializers : customSerializers()) {
                    if ((ser = serializers.findEnumSerializer(config, type, beanDescRef, formatOverrides)) != null) {
                        break;
                    }
                }
            } else if (type.isTypeOrSubTypeOf(TreeNode.class)) {
                for (Serializers serializers : customSerializers()) {
                    if ((ser = serializers.findTreeNodeSerializer(config, type, beanDescRef, formatOverrides)) != null) {
                        break;
                    }
                }
            } else {
                // Modules may provide serializers of POJO types:
                for (Serializers serializers : customSerializers()) {
                    if ((ser = serializers.findSerializer(config, type, beanDescRef, formatOverrides)) != null) {
                        break;
                    }
                }
            }
        }

        if (ser == null) {
            // Otherwise, we will check "primary types"; main types that have
            // precedence over POJO handling
            ser = findSerializerByPrimaryType(ctxt, type, beanDescRef, formatOverrides, staticTyping);
            if (ser == null) {
                // Then JacksonSerializable, @JsonValue etc.
                ser = findSerializerByAnnotations(ctxt, type, beanDescRef);
                if (ser == null) {
                    // ... but annotations lookup must predate Enum lookup
                    if (type.isEnumType()) {
                        // NOTE: may still return `null` (with Shape override)
                        ser = buildEnumSerializer(ctxt, type, beanDescRef,
                                _calculateEffectiveFormat(ctxt,
                                        beanDescRef, Enum.class, formatOverrides));
                    }
                    if (ser == null) {
                        // And this is where this class comes in: if type is not a
                        // known "primary JDK type", perhaps it's a POJO (aka Bean)?
                        //  We can still get a null, for various reasons
                        ser = constructBeanOrAddOnSerializer(ctxt, type, beanDescRef, formatOverrides, staticTyping);
                        if (ser == null) {
                            ser = ctxt.getUnknownTypeSerializer(beanDescRef.getBeanClass());
                        }
                    }
                }
            }
        }
        // cannot be null any more (always get at least "unknown" serializer)
        if (_factoryConfig.hasSerializerModifiers()) {
            for (ValueSerializerModifier mod : _factoryConfig.serializerModifiers()) {
                ser = mod.modifySerializer(config, beanDescRef, ser);
            }
        }
        return ser;
    }

    /*
    /**********************************************************************
    /* Overridable non-public factory methods
    /**********************************************************************
     */

    /**
     * Method called to construct serializer based on checking which condition is matched:
     * <ol>
     *  <li>Nominal type is {@code java.lang.Object}: if so, return special "no type known" serializer
     *   </li>
     *  <li>If a known "not-POJO" type (like JDK {@code Proxy}), return {@code null}
     *   </li>
     *  <li>If at least one logical property found, build actual {@code BeanSerializer}
     *   </li>
     *  <li>If add-on type (like {@link java.lang.Iterable}) found, create appropriate serializer
     *   </li>
     *  <li>If one of Jackson's "well-known" annotations found, create bogus "empty Object" Serializer
     *   </li>
     *  </ol>
     *  or, if none matched, return {@code null}.
     */
    @SuppressWarnings("unchecked")
    protected ValueSerializer<Object> constructBeanOrAddOnSerializer(SerializationContext ctxt,
            JavaType type,BeanDescription.Supplier beanDescRef, JsonFormat.Value format, boolean staticTyping)
    {
        // 13-Oct-2010, tatu: quick sanity check: never try to create bean serializer for plain Object
        // 05-Jul-2012, tatu: ... but we should be able to just return "unknown type" serializer, right?
        if (beanDescRef.getBeanClass() == Object.class) {
            return ctxt.getUnknownTypeSerializer(Object.class);
//            throw new IllegalArgumentException("Cannot create bean serializer for Object.class");
        }
        // We also know some types are not beans...
        if (!isPotentialBeanType(type.getRawClass())) {
            // Except we do need to allow serializers for Enums, if shape dictates (which it does
            // if we end up here)
            if (!type.isEnumType()) {
                return null;
            }
        }
        ValueSerializer<?> ser = _findUnsupportedTypeSerializer(ctxt, type, beanDescRef);
        if (ser != null) {
            return (ValueSerializer<Object>) ser;
        }
        // 02-Sep-2021, tatu: [databind#3244] Should not try "proper" serialization of
        //      things like ObjectMapper, JsonParser or JsonGenerator...
        if (_isUnserializableJacksonType(ctxt, type)) {
            return new ToEmptyObjectSerializer(type);
        }
        // 08-Feb-2025, tatu: [databind#4963] Need to have explicit serializer for
        //   Map.Entry type that are from JDK (for others just use regular introspection)
        if (type.isTypeOrSubTypeOf(Map.Entry.class)
                && ClassUtil.isJDKClass(type.getRawClass())) {
            return (ValueSerializer<Object>)(ValueSerializer<?>) MapEntryAsPOJOSerializer.create(ctxt, type);
        }
        final SerializationConfig config = ctxt.getConfig();
        BeanSerializerBuilder builder = constructBeanSerializerBuilder(config, beanDescRef);

        // First: any detectable (auto-detect, annotations) properties to serialize?
        List<BeanPropertyWriter> props = findBeanProperties(ctxt, beanDescRef, builder);
        if (props == null) {
            props = new ArrayList<>();
        } else {
            props = removeOverlappingExternalTypeIds(ctxt, beanDescRef, builder, props);
        }

        // [databind#638]: Allow injection of "virtual" properties:
        ctxt.getAnnotationIntrospector().findAndAddVirtualProperties(config, beanDescRef.getClassInfo(), props);

        // allow modification bean properties to serialize
        if (_factoryConfig.hasSerializerModifiers()) {
            for (ValueSerializerModifier mod : _factoryConfig.serializerModifiers()) {
                props = mod.changeProperties(config, beanDescRef, props);
            }
        }

        // Any properties to suppress?

        // 10-Dec-2021, tatu: [databind#3305] Some JDK types need special help
        //    (initially, `CharSequence` with its `isEmpty()` default impl)
        props = filterUnwantedJDKProperties(config, beanDescRef, props);
        props = filterBeanProperties(config, beanDescRef, props);

        // Need to allow reordering of properties to serialize
        if (_factoryConfig.hasSerializerModifiers()) {
            for (ValueSerializerModifier mod : _factoryConfig.serializerModifiers()) {
                props = mod.orderProperties(config, beanDescRef, props);
            }
        }

        // And if Object Id is needed, some preparation for that as well: better
        // do before view handling, mostly for the custom id case which needs
        // access to a property
        builder.setObjectIdWriter(constructObjectIdHandler(ctxt, beanDescRef, props));

        props = _groupWrappedProperties(ctxt, beanDescRef, props);

        // [databind#1410]: Verify no bean property conflicts with class-level
        //   type id property name (for As.PROPERTY inclusion)
        // [databind#5615]: Must be done after filterBeanProperties() (and
        //   _groupWrappedProperties()) so ignored/grouped output names are checked
        _verifyNoTypeIdPropertyConflict(ctxt, beanDescRef, props);

        Object filterId = findFilterId(config, beanDescRef);

        builder.setProperties(props);
        builder.setFilterId(filterId);

        AnnotatedMember anyGetter = beanDescRef.get().findAnyGetter();
        if (anyGetter != null) {
            JavaType anyType = anyGetter.getType();
            // 23-Feb-2015, tatu: As per [databind#705], need to support custom serializers
            ValueSerializer<?> anySer = findSerializerFromAnnotation(ctxt, anyGetter);
            JavaType valueType;

            // [databind#3604]: Support ObjectNode/JsonNode for @JsonAnyGetter
            if (JsonNode.class.isAssignableFrom(anyType.getRawClass())) {
                // For JsonNode-valued any-getters, value type is JsonNode;
                // no default serializer needed since AnyGetterWriter handles
                // ObjectNode entries directly (anySer may still be non-null
                // from custom @JsonSerialize annotation above)
                valueType = ctxt.constructType(JsonNode.class);
            } else {
                // copied from BasicSerializerFactory.buildMapSerializer():
                valueType = anyType.getContentType();
                if (anySer == null) {
                    TypeSerializer typeSer = ctxt.findTypeSerializer(valueType);
                    // TODO: support '@JsonIgnoreProperties' with any setter?
                    anySer = MapSerializer.construct(
                            anyType, config.isEnabled(MapperFeature.USE_STATIC_TYPING),
                            typeSer, null, null, /*filterId*/ null,
                            /* ignored props*/ (Set<String>) null,
                            /* included props*/ (Set<String>) null);
                }
            }
            // TODO: can we find full PropertyName?
            PropertyName name = PropertyName.construct(anyGetter.getName());
            BeanProperty.Std anyProp = new BeanProperty.Std(name, valueType, null,
                    anyGetter, PropertyMetadata.STD_OPTIONAL);
            // Built for all any-getters, not just `JsonNode`-typed ones: values are checked
            // for `ObjectNode` at runtime (also with a custom `@JsonSerialize`), and
            // their entries are written directly, applying these rules
            final IgnorePropertiesUtil.Checker anyChecker = IgnorePropertiesUtil.buildCheckerFor(
                    config, anyGetter, true);

            // Check if there is an accessor exposed for the anyGetter.
            final int propCount = props.size();
            int anyGetterIndex = -1;

            // First: by physical accessor (same Getter method or Field)
            for (int i = 0; i < propCount; i++) {
                AnnotatedMember propMember = props.get(i).getMember();
                if (propMember != null) {
                    if (Objects.equals(propMember.getMember(), anyGetter.getMember())) {
                        anyGetterIndex = i;
                        break;
                    }
                }
            }
            // If that doesn't work, try match by logical property name
            if (anyGetterIndex < 0) {
                final String anyName = anyGetter.getName();
                for (int i = 0; i < propCount; i++) {
                    // 08-Dec-2025, tatu: Alas, we don't know if names are explicit
                    //   or implicit (could differentiate if we did)
                    if (Objects.equals(anyName, props.get(i).getName())) {
                        anyGetterIndex = i;
                        break;
                    }
                }
            }
            if (anyGetterIndex >= 0) {
                BeanPropertyWriter anyGetterProp = props.get(anyGetterIndex);
                // There is prop already in place, just need to replace it
                props.set(anyGetterIndex, new AnyGetterWriter(anyGetterProp, anyProp, anyGetter, anySer,
                        anyChecker));
            } else {
                // Otherwise just add it at the end, but won't be sorted...
                // This is case where JsonAnyGetter is private/protected,
                BeanPropertyDefinition anyGetterPropDef = SimpleBeanPropertyDefinition.construct(config, anyGetter, name);
                BeanPropertyWriter anyPropWriter = _constructWriter(ctxt,
                        anyGetterPropDef, new PropertyBuilder(config, beanDescRef.get()),
                        staticTyping, anyGetter);
                props.add(new AnyGetterWriter(anyPropWriter, anyProp, anyGetter, anySer,
                        anyChecker));
            }
        }
        // Next: need to gather view information, if any:
        processViews(config, builder);

        // Finally: let interested parties mess with the result bit more...
        if (_factoryConfig.hasSerializerModifiers()) {
            for (ValueSerializerModifier mod : _factoryConfig.serializerModifiers()) {
                builder = mod.updateBuilder(config, beanDescRef, builder);
            }
        }

        try {
            ser = builder.build();
        } catch (RuntimeException e) {
            ctxt.reportBadTypeDefinition(beanDescRef, "Failed to construct BeanSerializer for %s: (%s) %s",
                    beanDescRef.getType(), e.getClass().getName(), e.getMessage());
        }
        if (ser == null) {
            // 21-Aug-2020, tatu: Empty Records should be fine tho
            // 18-Mar-2022, yawkat: [databind#3417] Record will also appear empty when missing
            // reflection info. needsReflectionConfiguration will check that a constructor is present,
            // else we fall back to the empty bean error msg
            if (type.isRecordType() && !NativeImageUtil.needsReflectionConfiguration(type.getRawClass())) {
                return builder.createDummy();
            }
            // [databind#2390]: Need to consider add-ons before fallback "empty" serializer
            ser = (ValueSerializer<Object>) findSerializerByAddonType(ctxt, type, beanDescRef, format, staticTyping);
            if (ser == null) {
                // If we get this far, there were no properties found, so no regular BeanSerializer
                // would be constructed. But, couple of exceptions.
                // First: if there are known annotations, just create 'empty bean' serializer
                if (beanDescRef.get().hasKnownClassAnnotations()) {
                    return builder.createDummy();
                }
            }
        }
        return (ValueSerializer<Object>) ser;
    }

    protected ObjectIdWriter constructObjectIdHandler(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef, List<BeanPropertyWriter> props)
    {
        ObjectIdInfo objectIdInfo = beanDescRef.get().getObjectIdInfo();
        if (objectIdInfo == null) {
            return null;
        }
        ObjectIdGenerator<?> gen;
        Class<?> implClass = objectIdInfo.getGeneratorType();

        // Just one special case: Property-based generator is trickier
        if (implClass == ObjectIdGenerators.PropertyGenerator.class) { // most special one, needs extra work
            String propName = objectIdInfo.getPropertyName().getSimpleName();
            BeanPropertyWriter idProp = null;

            for (int i = 0, len = props.size() ;; ++i) {
                if (i == len) {
                    throw new IllegalArgumentException("Invalid Object Id definition for %s: cannot find property with name %s".formatted(
                            ClassUtil.getTypeDescription(beanDescRef.getType()), ClassUtil.name(propName)));
                }
                BeanPropertyWriter prop = props.get(i);
                if (propName.equals(prop.getName())) {
                    AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
                    if (intr != null && prop.getMember() != null) {
                        String wrappedGroup = intr.findWrappedGroupName(ctxt.getConfig(), prop.getMember());
                        if (wrappedGroup != null && !wrappedGroup.isEmpty()) {
                            ctxt.reportBadTypeDefinition(beanDescRef,
                                "@JsonWrapped property '%s' cannot be used as Object Id property",
                                propName);
                        }
                    }
                    idProp = prop;
                    // Let's force it to be the first property to output
                    // (although it may still get rearranged etc)
                    if (i > 0) {
                        props.remove(i);
                        props.add(0, idProp);
                    }
                    break;
                }
            }
            JavaType idType = idProp.getType();
            gen = new PropertyBasedObjectIdGenerator(objectIdInfo, idProp);
            // one more thing: must ensure that ObjectIdWriter does not actually write the value:
            return ObjectIdWriter.construct(idType, (PropertyName) null, gen, objectIdInfo.getAlwaysAsId());

        }
        // other types are simpler
        JavaType type = ctxt.constructType(implClass);
        // Could require type to be passed explicitly, but we should be able to find it too:
        JavaType idType = ctxt.getTypeFactory().findTypeParameters(type, ObjectIdGenerator.class)[0];
        gen = ctxt.objectIdGeneratorInstance(beanDescRef.getClassInfo(), objectIdInfo);
        return ObjectIdWriter.construct(idType, objectIdInfo.getPropertyName(), gen,
                objectIdInfo.getAlwaysAsId());
    }

    /**
     * Method called to construct a filtered writer, for given view
     * definitions. Default implementation constructs filter that checks
     * active view type to views property is to be included in.
     */
    protected BeanPropertyWriter constructFilteredBeanWriter(BeanPropertyWriter writer,
            Class<?>[] inViews)
    {
        return FilteredBeanPropertyWriter.constructViewBased(writer, inViews);
    }

    protected PropertyBuilder constructPropertyBuilder(SerializationConfig config,
            BeanDescription.Supplier beanDescRef)
    {
        return new PropertyBuilder(config, beanDescRef.get());
    }

    protected BeanSerializerBuilder constructBeanSerializerBuilder(SerializationConfig config,
            BeanDescription.Supplier beanDescRef) {
        return new BeanSerializerBuilder(config, beanDescRef);
    }

    /*
    /**********************************************************************
    /* Overridable non-public introspection methods
    /**********************************************************************
     */

    /**
     * Helper method used to skip processing for types that we know
     * cannot be (i.e. are never consider to be) beans:
     * things like primitives, Arrays, Enums, and proxy types.
     *<p>
     * Note that usually we shouldn't really be getting these sort of
     * types anyway; but better safe than sorry.
     */
    protected boolean isPotentialBeanType(Class<?> type)
    {
        return (ClassUtil.canBeABeanType(type) == null) && !ClassUtil.isProxyType(type);
    }

    /**
     * Method used to collect all actual serializable properties.
     * Can be overridden to implement custom detection schemes.
     */
    protected List<BeanPropertyWriter> findBeanProperties(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef, BeanSerializerBuilder builder)
    {
        List<BeanPropertyDefinition> properties = beanDescRef.get().findProperties();
        final SerializationConfig config = ctxt.getConfig();

        // ignore specified types
        removeIgnorableTypes(ctxt, beanDescRef, properties);

        // and possibly remove ones without matching mutator...
        if (config.isEnabled(MapperFeature.REQUIRE_SETTERS_FOR_GETTERS)) {
            removeSetterlessGetters(config, beanDescRef, properties);
        }

        // nothing? can't proceed (caller may or may not throw an exception)
        if (properties.isEmpty()) {
            return null;
        }
        // null is for value type serializer, which we don't have access to from here (ditto for bean prop)
        boolean staticTyping = usesStaticTyping(config, beanDescRef);
        PropertyBuilder pb = constructPropertyBuilder(config, beanDescRef);

        ArrayList<BeanPropertyWriter> result = new ArrayList<>(properties.size());
        for (BeanPropertyDefinition property : properties) {
            final AnnotatedMember accessor = property.getAccessor();
            // Type id? Requires special handling:
            if (property.isTypeId()) {
                if (accessor != null) {
                    builder.setTypeId(accessor);
                }
                continue;
            }
            // suppress writing of back references
            AnnotationIntrospector.ReferenceProperty refType = property.findReferenceType();
            if (refType != null) {
                // [databind#5188]: Cannot use managed/back references with Records
                if (beanDescRef.isRecordType()) {
                    ctxt.reportBadTypeDefinition(beanDescRef,
                            "Cannot use `@JsonManagedReference`/`@JsonBackReference` with `java.lang.Record` type (property '%s')",
                            property.getName());
                }
                if (refType.isBackReference()) {
                    continue;
                }
            }
            if (accessor instanceof AnnotatedMethod method) {
                result.add(_constructWriter(ctxt, property, pb, staticTyping, method));
            } else {
                result.add(_constructWriter(ctxt, property, pb, staticTyping, (AnnotatedField) accessor));
            }
        }
        return result;
    }

    /*
    /**********************************************************************
    /* Overridable non-public methods for manipulating bean properties
    /**********************************************************************
     */

    /**
     * Overridable method that filters out properties based on class-level
     * {@code @JsonIgnoreProperties} / config overrides and {@code @JsonIncludeProperties}.
     * Ignorals are read from the pre-computed {@link BeanDescription#getPropertyIgnorals()}
     * rather than re-introspecting the class annotation.
     */
    protected List<BeanPropertyWriter> filterBeanProperties(SerializationConfig config,
            BeanDescription.Supplier beanDescRef, List<BeanPropertyWriter> props)
    {
        final Class<?> beanClass = beanDescRef.getBeanClass();
        final AnnotatedClass classInfo = beanDescRef.getClassInfo();
        JsonIgnoreProperties.Value ignorals = beanDescRef.get().getPropertyIgnorals();
        Set<String> ignored = null;
        if (ignorals != null) {
            ignored = ignorals.findIgnoredForSerialization();
        }
        JsonIncludeProperties.Value inclusions = config.getDefaultPropertyInclusions(beanClass, classInfo);
        Set<String> included = null;
        if (inclusions != null) {
            included = inclusions.getIncluded();
        }
        if (included != null || (ignored != null && !ignored.isEmpty())) {
            Iterator<BeanPropertyWriter> it = props.iterator();
            while (it.hasNext()) {
                if (IgnorePropertiesUtil.shouldIgnore(it.next().getName(), ignored, included)) {
                    it.remove();
                }
            }
        }
        return props;
    }

    /**
     * Overridable method used to filter out specifically problematic JDK provided
     * properties.
     *<p>
     * See issue <a href="https://github.com/FasterXML/jackson-databind/issues/3305">
     * databind-3305</a> for details.
     */
    protected List<BeanPropertyWriter> filterUnwantedJDKProperties(SerializationConfig config,
            BeanDescription.Supplier beanDescRef, List<BeanPropertyWriter> props)
    {
        // First, only consider something that implements `CharSequence`
        if (beanDescRef.getType().isTypeOrSubTypeOf(CharSequence.class)) {
            // And only has a single property from "isEmpty()" default method
            if (props.size() == 1) {
                BeanPropertyWriter prop = props.get(0);
                // And only remove property induced by `isEmpty()` method declared
                // in `CharSequence` (default implementation)
                // (could in theory relax this limit, probably but... should be fine)
                AnnotatedMember m = prop.getMember();
                if ((m instanceof AnnotatedMethod)
                        && "isEmpty".equals(m.getName())
                        && m.getDeclaringClass() == CharSequence.class) {
                    props.remove(0);
                }
            }
        }
        return props;
    }

    /**
     * Method called to handle view information for constructed serializer,
     * based on bean property writers.
     *<p>
     * Note that this method is designed to be overridden by sub-classes
     * if they want to provide custom view handling. As such it is not
     * considered an internal implementation detail, and will be supported
     * as part of API going forward.
     */
    protected void processViews(SerializationConfig config, BeanSerializerBuilder builder)
    {
        // whether non-annotated fields are included by default or not is configurable
        List<BeanPropertyWriter> props = builder.getProperties();
        boolean includeByDefault = config.isEnabled(MapperFeature.DEFAULT_VIEW_INCLUSION);
        final int propCount = props.size();
        int viewsFound = 0;
        BeanPropertyWriter[] filtered = new BeanPropertyWriter[propCount];
        // [databind#6410]: Object Id property is metadata, not affected by Views
        final BeanPropertyWriter idProp = PropertyBasedObjectIdGenerator.findIdProperty(
                builder.getObjectIdWriter());
        // Simple: view information is stored within individual writers, need to combine:
        for (int i = 0; i < propCount; ++i) {
            BeanPropertyWriter bpw = props.get(i);
            if (bpw == idProp) {
                filtered[i] = bpw;
                continue;
            }
            Class<?>[] views = bpw.getViews();
            if (views == null
                    // [databind#2311]: sometimes we add empty array
                    || views.length == 0) { // no view info? include or exclude by default?
                if (includeByDefault) {
                    filtered[i] = bpw;
                }
            } else {
                ++viewsFound;
                filtered[i] = constructFilteredBeanWriter(bpw, views);
            }
        }
        // minor optimization: if no view info, include-by-default, can leave out filtering info altogether:
        if (includeByDefault && viewsFound == 0) {
            return;
        }
        builder.setFilteredProperties(filtered);
    }

    /**
     * Method that will apply by-type limitations (as per [JACKSON-429]);
     * by default this is based on {@link com.fasterxml.jackson.annotation.JsonIgnoreType}
     * annotation but can be supplied by module-provided introspectors too.
     * Starting with 2.8 there are also "Config overrides" to consider.
     */
    protected void removeIgnorableTypes(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef,
            List<BeanPropertyDefinition> properties)
    {
        AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
        HashMap<Class<?>,Boolean> ignores = new HashMap<Class<?>,Boolean>();
        Iterator<BeanPropertyDefinition> it = properties.iterator();
        while (it.hasNext()) {
            BeanPropertyDefinition property = it.next();
            AnnotatedMember accessor = property.getAccessor();
            // 22-Oct-2016, tatu: Looks like this removal is an important part of
            //    processing, as taking it out will result in a few test failures...
            //    But should probably be done somewhere else, not here?
            if (accessor == null) {
                it.remove();
                continue;
            }
            Class<?> type = property.getRawPrimaryType();
            Boolean result = ignores.get(type);
            if (result == null) {
                final SerializationConfig config = ctxt.getConfig();
                result = config.getConfigOverride(type).getIsIgnoredType();
                if (result == null) {
                    AnnotatedClass ac = ctxt.introspectClassAnnotations(type);
                    result = intr.isIgnorableType(config, ac);
                    // default to false, non-ignorable
                    if (result == null) {
                        result = Boolean.FALSE;
                    }
                }
                ignores.put(type, result);
            }
            // lotsa work, and yes, it is ignorable type, so:
            if (result) {
                it.remove();
            }
        }
    }

    /**
     * Helper method that will remove all properties that do not have a mutator.
     */
    protected void removeSetterlessGetters(SerializationConfig config,
            BeanDescription.Supplier beanDescRef,
            List<BeanPropertyDefinition> properties)
    {
        // one caveat: only remove implicit properties;
        // explicitly annotated ones should remain
        properties.removeIf(property -> !property.couldDeserialize() && !property.isExplicitlyIncluded());
    }

    /**
     * Helper method called to ensure that we do not have "duplicate" type ids.
     * Added to resolve [databind#222].
     */
    protected List<BeanPropertyWriter> removeOverlappingExternalTypeIds(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef, BeanSerializerBuilder builder,
            List<BeanPropertyWriter> props)
    {
        for (int i = 0, end = props.size(); i < end; ++i) {
            BeanPropertyWriter bpw = props.get(i);
            TypeSerializer td = bpw.getTypeSerializer();
            if ((td == null) || (td.getTypeInclusion() != As.EXTERNAL_PROPERTY)) {
                continue;
            }
            String n = td.getPropertyName();
            PropertyName typePropName = PropertyName.construct(n);

            for (BeanPropertyWriter w2 : props) {
                if ((w2 != bpw) && w2.wouldConflictWithName(typePropName)) {
                    bpw.assignTypeSerializer(null);
                    break;
                }
            }
        }
        return props;
    }

    /**
     * Helper method that verifies that no bean property has the same name as
     * the class-level {@code @JsonTypeInfo(include = As.PROPERTY)} type id property:
     * if so, throws {@link InvalidDefinitionException} to indicate that
     * {@code As.EXISTING_PROPERTY} should be used instead.
     *<p>
     * Added to resolve [databind#1410].
     *
     * @since 3.2
     */
    protected void _verifyNoTypeIdPropertyConflict(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef,
            List<BeanPropertyWriter> props)
    {
        JsonTypeInfo.Value typeInfo =
                ctxt.getAnnotationIntrospector().findPolymorphicTypeInfo(
                        ctxt.getConfig(), beanDescRef.getClassInfo());
        if ((typeInfo == null) || (typeInfo.getInclusionType() != As.PROPERTY)) {
            return;
        }
        String n = typeInfo.getPropertyName();
        if (n == null || n.isEmpty()) {
            n = typeInfo.getIdType().getDefaultPropertyName();
        }
        if (n == null) {
            return;
        }
        final PropertyName typeIdPropName = PropertyName.construct(n);
        for (BeanPropertyWriter bpw : props) {
            if (bpw.wouldConflictWithName(typeIdPropName)) {
                ctxt.reportBadDefinition(beanDescRef.getType(), String.format(
"Conflict between type id property '%s' and bean property with same name; "
+"consider using `JsonTypeInfo.As.EXISTING_PROPERTY` to avoid duplication",
                        n));
            }
        }
    }

    /*
    /**********************************************************************
    /* Internal helper methods
    /**********************************************************************
     */

    /**
     * Secondary helper method for constructing {@link BeanPropertyWriter} for
     * given member (field or method).
     */
    protected BeanPropertyWriter _constructWriter(SerializationContext ctxt,
            BeanPropertyDefinition propDef,
            PropertyBuilder pb, boolean staticTyping, AnnotatedMember accessor)
    {
        final PropertyName name = propDef.getFullName();
        JavaType type = accessor.getType();
        BeanProperty.Std property = new BeanProperty.Std(name, type, propDef.getWrapperName(),
                accessor, propDef.getMetadata());

        // Does member specify a serializer? If so, let's use it.
        ValueSerializer<?> annotatedSerializer = findSerializerFromAnnotation(ctxt,
                accessor);
        // Unlike most other code paths, serializer produced
        // here will NOT be resolved or contextualized, unless done here, so:
        if (annotatedSerializer != null) {
            annotatedSerializer.resolve(ctxt);
            // 05-Sep-2013, tatu: should be primary property serializer so:
            annotatedSerializer = ctxt.handlePrimaryContextualization(annotatedSerializer, property);
        }
        // And how about polymorphic typing? First special to cover JAXB per-field settings:
        TypeSerializer contentTypeSer = null;
        // 16-Feb-2014, cgc: contentType serializers for collection-like and map-like types
        if (type.isContainerType() || type.isReferenceType()) {
            contentTypeSer = findPropertyContentTypeSerializer(ctxt, type, accessor);
        }
        // and if not JAXB collection/array with annotations, maybe regular type info?
        TypeSerializer typeSer = ctxt.findPropertyTypeSerializer(type, accessor);
        return pb.buildWriter(ctxt, propDef, type, annotatedSerializer,
                        typeSer, contentTypeSer, accessor, staticTyping);
    }

    protected ValueSerializer<?> _findUnsupportedTypeSerializer(SerializationContext ctxt,
            JavaType type, BeanDescription.Supplier beanDescRef)
    {
        // 05-May-2020, tatu: Should we check for possible Shape override to "POJO"?
        //   (to let users force 'serialize-as-POJO'?
        final String errorMsg = BeanUtil.checkUnsupportedType(ctxt.getConfig(), type);
        if (errorMsg != null) {
            // 30-Sep-2020, tatu: [databind#2867] Avoid checks if there is a mix-in
            //    which likely providers a handler...
            if (ctxt.getConfig().findMixInClassFor(type.getRawClass()) == null) {
                return new UnsupportedTypeSerializer(type, errorMsg);
            }
        }
        return null;
    }

    /* Helper method used for preventing attempts to serialize various Jackson
     * processor things which are not generally serializable.
     */
    protected boolean _isUnserializableJacksonType(SerializationContext ctxt,
            JavaType type)
    {
        final Class<?> raw = type.getRawClass();
        return ObjectMapper.class.isAssignableFrom(raw)
                || ObjectReader.class.isAssignableFrom(raw)
                || ObjectWriter.class.isAssignableFrom(raw)
                || DatabindContext.class.isAssignableFrom(raw)
                || TokenStreamFactory.class.isAssignableFrom(raw)
                || JsonParser.class.isAssignableFrom(raw)
                || JsonGenerator.class.isAssignableFrom(raw)
                ;
    }

    /**
     * Method called to group properties by their {@code @JsonWrapped} group name.
     * Properties with the same non-null group name will be replaced by a single
     * {@link WrappedPropertyGroupWriter}.
     * Properties without a group name are left unchanged.
     */
    protected List<BeanPropertyWriter> _groupWrappedProperties(SerializationContext ctxt,
            BeanDescription.Supplier beanDescRef, List<BeanPropertyWriter> props)
    {
        final SerializationConfig config = ctxt.getConfig();
        AnnotationIntrospector intr = ctxt.getAnnotationIntrospector();
        if (intr == null) {
            return props;
        }

        // 1. Scan for @JsonWrapped, group by wrapper name (LinkedHashMap keeps
        // first-occurrence order); remember each wrapped property's name
        LinkedHashMap<String, List<BeanPropertyWriter>> groups = null;
        Map<BeanPropertyWriter, String> wrapperNames = new HashMap<>();
        boolean hasUnwrapped = false;

        for (BeanPropertyWriter prop : props) {
            AnnotatedMember member = (prop == null) ? null : prop.getMember();
            if (member == null) {
                continue;
            }
            if (intr.findUnwrappingNameTransformer(config, member) != null) {
                hasUnwrapped = true;
            }
            String wrapperName = intr.findWrappedGroupName(config, member);
            if (wrapperName == null || wrapperName.isEmpty()) {
                continue;  // not wrapped, or explicitly disabled via @JsonWrapped("")
            }
            wrapperNames.put(prop, wrapperName);
            if (groups == null) {
                groups = new LinkedHashMap<>();
            }
            groups.computeIfAbsent(wrapperName, k -> new ArrayList<>()).add(prop);
        }

        if (groups == null) {
            return props;  // no wrapped properties
        }

        // 2. Validate: @JsonWrapped + @JsonUnwrapped cannot be mixed on the same bean
        if (hasUnwrapped) {
            ctxt.reportBadTypeDefinition(beanDescRef,
                "Cannot use both @JsonWrapped and @JsonUnwrapped on the same bean '%s': " +
                "combined serialization is not supported. Use one or the other.",
                beanDescRef.get().getBeanClass().getName());
        }

        // 3. Validate: name conflicts (wrapper name vs any property name, flat or wrapped)
        for (BeanPropertyWriter prop : props) {
            if (prop != null && groups.containsKey(prop.getName())) {
                ctxt.reportBadTypeDefinition(beanDescRef,
                    "Wrapper name '%s' from @JsonWrapped conflicts with existing property '%s'",
                    prop.getName(), prop.getName());
            }
        }

        // 4. Build new property list: replace first occurrence of each group
        //    with a WrappedPropertyGroupWriter, drop the other members
        List<BeanPropertyWriter> result = new ArrayList<>(props.size());
        Set<String> emittedGroups = new HashSet<>();
        for (BeanPropertyWriter prop : props) {
            if (prop == null) {
                continue;
            }
            String wrapperName = wrapperNames.get(prop);
            if (wrapperName == null) {
                result.add(prop);  // non-wrapped, keep as-is
                continue;
            }
            if (!emittedGroups.add(wrapperName)) {
                continue;  // already emitted via the group writer
            }
            BeanPropertyWriter[] innerWriters = groups.get(wrapperName)
                .toArray(BeanPropertyWriter[]::new);
            result.add(new WrappedPropertyGroupWriter(wrapperName, innerWriters,
                ctxt.getTypeFactory(), config.isEnabled(MapperFeature.DEFAULT_VIEW_INCLUSION)));
        }

        // 5. Honor explicit @JsonPropertyOrder if it mentions any wrapper group name
        String[] explicitOrder = intr.findSerializationPropertyOrder(config, beanDescRef.getClassInfo());
        if (explicitOrder != null && explicitOrder.length > 0) {
            boolean mentionsWrapper = false;
            for (String name : explicitOrder) {
                if (groups.containsKey(name)) {
                    mentionsWrapper = true;
                    break;
                }
            }
            if (mentionsWrapper) {
                Map<String, BeanPropertyWriter> byName = new LinkedHashMap<>();
                for (BeanPropertyWriter w : result) {
                    byName.put(w.getName(), w);
                }
                List<BeanPropertyWriter> ordered = new ArrayList<>(result.size());
                for (String name : explicitOrder) {
                    BeanPropertyWriter w = byName.remove(name);
                    if (w != null) {
                        ordered.add(w);
                    }
                }
                ordered.addAll(byName.values());
                result = ordered;
            }
        }

        return result;
    }

}
