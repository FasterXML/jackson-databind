package tools.jackson.databind.deser.impl;

import java.util.*;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.*;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.PropertyName;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.bean.PropertyValueBuffer;
import tools.jackson.databind.jsontype.TypeDeserializer;
import tools.jackson.databind.util.NameTransformer;
import tools.jackson.databind.util.TokenBuffer;

/**
 * Object that is responsible for handling acrobatics related to
 * deserializing "unwrapped" values; sets of properties that are
 * embedded (inlined) as properties of parent JSON object.
 */
public class UnwrappedPropertyHandler
{
    /**
     * @since 2.19
     */
    public static final String JSON_UNWRAPPED_NAME_PREFIX = "@JsonUnwrapped/";

    /**
     * @since 2.19
     */
    protected final List<SettableBeanProperty> _creatorProperties;
    protected final List<SettableBeanProperty> _properties;

    /**
     * Set of all unwrapped property names from unwrapped deserializers.
     *
     * @since 3.1
     */
    protected final Set<String> _unwrappedPropertyNames;

    /**
     * Flag that indicates that we cannot tell from property names alone whether an
     * incoming property is "unwrapped": either some unwrapped deserializer has an
     * "any setter" (see {@link com.fasterxml.jackson.annotation.JsonAnySetter}) that
     * is not covered by {@link #_anySetterTransformers}, or is "opaque" -- declares no
     * property names (via
     * {@link ValueDeserializer#collectAllPropertyNamesTo}), as is the case for custom
     * unwrapping deserializers that capture arbitrary fields. When set, all
     * otherwise-unrecognized properties are routed to the unwrapped deserializers --
     * as was the case before [databind#650].
     *
     * @since 3.1
     */
    protected final boolean _acceptsAllUnwrapped;

    /**
     * Transformers of unwrapped deserializers that have an "any setter" and were
     * unwrapped with a prefix/suffix: unlike with {@link #_acceptsAllUnwrapped}, only
     * names with that prefix/suffix belong to them.
     *
     * @since 3.4
     */
    protected final List<NameTransformer> _anySetterTransformers;

    /**
     * Transformer enclosing bean was itself unwrapped with, if any;
     * {@link NameTransformer#NOP} if not.
     *
     * @since 3.4
     */
    protected final NameTransformer _outerTransformer;

    /**
     * Whether enclosing bean has an "any setter": only if so do names that unwrapped
     * any-setters do not accept need to be told apart (see {@link #_anySetterTransformers}).
     *
     * @since 3.4
     */
    protected final boolean _enclosingHasAnySetter;

    /**
     * Lower-cased names of unwrapped properties whose deserializers match names
     * case-insensitively (see
     * {@link tools.jackson.databind.MapperFeature#ACCEPT_CASE_INSENSITIVE_PROPERTIES}
     * and {@link ValueDeserializer#collectCaseInsensitivePropertyNamesTo}).
     * Also includes type id property names of polymorphic unwrapped values, if
     * matched case-insensitively.
     * Empty if no names are matched case-insensitively.
     *
     * @since 3.4
     */
    protected final Set<String> _caseInsensitivePropertyNames;

    /**
     * Locale used for lower-casing incoming property names to match against
     * {@link #_caseInsensitivePropertyNames}: one configured for property names
     * (see {@link tools.jackson.databind.cfg.MapperConfig#getPropertyNameLocale()}).
     *
     * @since 3.4
     */
    protected final Locale _caseInsensitiveLocale;

    public UnwrappedPropertyHandler() {
        // name set is a placeholder: won't be modified in-place
        this(new ArrayList<>(), new ArrayList<>(), Collections.emptySet(), false);
    }

    protected UnwrappedPropertyHandler(List<SettableBeanProperty> creatorProps,
            List<SettableBeanProperty> props,
            Set<String> unwrappedPropertyNames,
            boolean acceptsAllUnwrapped) {
        this(creatorProps, props, unwrappedPropertyNames, acceptsAllUnwrapped,
                // no case-insensitive names, so Locale is not used: just a placeholder
                Collections.emptySet(), Locale.ROOT,
                Collections.emptyList(), NameTransformer.NOP, false);
    }

    /**
     * @since 3.4
     */
    protected UnwrappedPropertyHandler(List<SettableBeanProperty> creatorProps,
            List<SettableBeanProperty> props,
            Set<String> unwrappedPropertyNames,
            boolean acceptsAllUnwrapped,
            Set<String> caseInsensitivePropertyNames, Locale caseInsensitiveLocale,
            List<NameTransformer> anySetterTransformers, NameTransformer outerTransformer,
            boolean enclosingHasAnySetter) {
        _creatorProperties = creatorProps;
        _properties = props;
        _unwrappedPropertyNames = unwrappedPropertyNames;
        _acceptsAllUnwrapped = acceptsAllUnwrapped;
        _caseInsensitivePropertyNames = caseInsensitivePropertyNames;
        _caseInsensitiveLocale = caseInsensitiveLocale;
        _anySetterTransformers = anySetterTransformers;
        _outerTransformer = outerTransformer;
        _enclosingHasAnySetter = enclosingHasAnySetter;
    }

    /**
     * Creates a new UnwrappedPropertyHandler with initialized unwrapped property names cache.
     *<p>
     * NOTE: does not support case-insensitive matching of names.
     *
     * @since 3.1
     *
     * @deprecated Since 3.4 use {@link #initializeUnwrappedPropertyNames(DeserializationContext, boolean)}
     */
    @Deprecated // since 3.4
    public UnwrappedPropertyHandler initializeUnwrappedPropertyNames() {
        Set<String> unwrappedNames = new HashSet<>();
        boolean acceptsAll = _collectUnwrappedPropertyNames(unwrappedNames);
        return new UnwrappedPropertyHandler(_creatorProperties, _properties, unwrappedNames, acceptsAll);
    }

    /**
     * Creates a new UnwrappedPropertyHandler with initialized unwrapped property names cache.
     *
     * @param enclosingHasAnySetter Whether enclosing bean has an "any setter"
     *
     * @since 3.4
     */
    public UnwrappedPropertyHandler initializeUnwrappedPropertyNames(DeserializationContext ctxt,
            boolean enclosingHasAnySetter) {
        return _withCollectedNames(ctxt, _creatorProperties, _properties, _outerTransformer,
                enclosingHasAnySetter);
    }

    /**
     * @since 2.19
     */
    public void addCreatorProperty(SettableBeanProperty property) {
        _creatorProperties.add(property);
    }

    public void addProperty(SettableBeanProperty property) {
        _properties.add(property);
    }

    public UnwrappedPropertyHandler renameAll(DeserializationContext ctxt,
            NameTransformer transformer)
    {
        List<SettableBeanProperty> renamedCreatorProps = renameProperties(ctxt, _creatorProperties, transformer);
        List<SettableBeanProperty> renamedProps = renameProperties(ctxt, _properties, transformer);

        return _withCollectedNames(ctxt, renamedCreatorProps, renamedProps,
                NameTransformer.chainedTransformer(transformer, _outerTransformer),
                _enclosingHasAnySetter);
    }

    /**
     * Helper method for constructing handler with information on names that
     * given properties accept.
     *
     * @since 3.4
     */
    private static UnwrappedPropertyHandler _withCollectedNames(DeserializationContext ctxt,
            List<SettableBeanProperty> creatorProps, List<SettableBeanProperty> props,
            NameTransformer outerTransformer, boolean enclosingHasAnySetter)
    {
        Set<String> names = new HashSet<>();
        Set<String> ciNames = new HashSet<>();
        List<NameTransformer> anySetterTransformers = new ArrayList<>();
        boolean acceptsAll = false;
        final Locale nameLocale = ctxt.getConfig().getPropertyNameLocale();
        // Type id is matched case-insensitively only if enabled for mapper:
        // see `AsPropertyTypeDeserializer`
        final boolean ciTypeIds = ctxt.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES);

        List<SettableBeanProperty> allProps = new ArrayList<>(props);
        allProps.addAll(creatorProps);
        for (SettableBeanProperty prop : allProps) {
            if (prop == null) {
                continue;
            }
            final ValueDeserializer<Object> deser = prop.getValueDeserializer();
            final String typeIdName = _typeIdPropertyName(prop);
            if (prop.collectValuePropertyNamesTo(names)) {
                // Unwrapped value may also expect names we do not know of (like ones for
                // polymorphic subtypes), so be selective only if enclosing any-setter needs
                // the rest; otherwise unwrapped any-setter can just skip what is not for it
                NameTransformer xform = enclosingHasAnySetter
                        ? _anySetterTransformer(ctxt, prop, outerTransformer)
                        : NameTransformer.NOP;
                if (xform == NameTransformer.NOP) {
                    acceptsAll = true;
                } else {
                    anySetterTransformers.add(xform);
                    // Aliases and type id have no prefix/suffix: need to be matched by name
                    deser.collectAllPropertyNamesTo(names);
                    if (typeIdName != null) {
                        names.add(typeIdName);
                    }
                }
            }
            // [databind#6247]: names matched case-insensitively
            deser.collectCaseInsensitivePropertyNamesTo(ciNames);
            if (ciTypeIds && (typeIdName != null)) {
                ciNames.add(typeIdName.toLowerCase(nameLocale));
            }
        }
        return new UnwrappedPropertyHandler(creatorProps, props, names,
                acceptsAll, ciNames, nameLocale, anySetterTransformers, outerTransformer,
                enclosingHasAnySetter);
    }

    /**
     * Helper method for finding transformer that names any-setter of unwrapped value
     * accepts must match; {@link NameTransformer#NOP} if there is no any-setter, or it
     * accepts all names.
     *
     * @since 3.4
     */
    private static NameTransformer _anySetterTransformer(DeserializationContext ctxt,
            SettableBeanProperty prop, NameTransformer outerTransformer)
    {
        if ((prop.getMember() != null) && prop.getValueDeserializer().hasAnySetter()) {
            NameTransformer xform = ctxt.getAnnotationIntrospector()
                    .findUnwrappingNameTransformer(ctxt.getConfig(), prop.getMember());
            if (xform != null) {
                return NameTransformer.chainedTransformer(outerTransformer, xform);
            }
        }
        return NameTransformer.NOP;
    }

    /**
     * Helper method for finding name of type id property of polymorphic value,
     * if any (see [databind#6332]).
     *
     * @since 3.4
     */
    private static String _typeIdPropertyName(SettableBeanProperty prop)
    {
        TypeDeserializer typeDeser = prop.getValueTypeDeserializer();
        if (typeDeser != null) {
            JsonTypeInfo.As incl = typeDeser.getTypeInclusion();
            if (incl == JsonTypeInfo.As.PROPERTY || incl == JsonTypeInfo.As.EXISTING_PROPERTY) {
                return typeDeser.getPropertyName();
            }
        }
        return null;
    }

    private List<SettableBeanProperty> renameProperties(DeserializationContext ctxt,
            Collection<SettableBeanProperty> properties,
            NameTransformer transformer
    ) {
        List<SettableBeanProperty> newProps = new ArrayList<>(properties.size());
        for (SettableBeanProperty prop : properties) {
            if (prop == null) {
                newProps.add(null);
                continue;
            }

            newProps.add(prop.unwrapped(ctxt, transformer));
        }
        return newProps;
    }

    /**
     * @since 2.19
     */
    public PropertyValueBuffer processUnwrappedCreatorProperties(JsonParser originalParser,
            DeserializationContext ctxt, PropertyValueBuffer values, TokenBuffer buffered)
    {
        // [databind#5971]: honor active @JsonView -- skip creator properties not
        // visible in the active view rather than populating them from buffered input.
        final Class<?> activeView = ctxt.getActiveView();
        for (SettableBeanProperty prop : _creatorProperties) {
            if ((activeView != null) && !prop.visibleInView(activeView)) {
                continue;
            }
            JsonParser p = buffered.asParserOnFirstToken(ctxt);
            values.assignParameter(prop, prop.deserialize(p, ctxt));
        }

        return values;
    }

    /**
     * Processes unwrapped properties from the buffered token stream.
     *
     * @param originalParser Parser from which input was originally read
     * @param ctxt Deserialization context
     * @param bean the target value object
     * @param buffered the token buffer containing the JSON tokens to deserialize
     *
     * @return the bean with unwrapped properties set
     *
     * @since 3.1
     */
    public Object processUnwrapped(JsonParser originalParser, DeserializationContext ctxt,
            Object bean, TokenBuffer buffered, boolean hasUnwrappedContent)
    {
        return _processUnwrapped(ctxt, bean, buffered, hasUnwrappedContent, false);
    }

    /**
     * Processes unwrapped builder properties, retaining the instance returned by
     * each builder method.
     *
     * @since 3.3
     */
    public Object processUnwrappedForBuilder(JsonParser originalParser, DeserializationContext ctxt,
            Object builder, TokenBuffer buffered, boolean hasUnwrappedContent)
    {
        return _processUnwrapped(ctxt, builder, buffered, hasUnwrappedContent, true);
    }

    private Object _processUnwrapped(DeserializationContext ctxt,
            Object bean, TokenBuffer buffered, boolean hasUnwrappedContent, boolean builderBased)
    {
        if (hasUnwrappedContent
                || _unwrappedPropertyNames.isEmpty()
                // [databind#1709]: Skip deserialization if no unwrapped content.
                || !ctxt.isEnabled(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED)) {
            // [databind#6060]: honor active @JsonView -- skip Field/Setter properties not
            // visible in the active view rather than populating them from buffered input.
            final Class<?> activeView = ctxt.getActiveView();
            for (SettableBeanProperty prop : _properties) {
                if ((activeView != null) && !prop.visibleInView(activeView)) {
                    continue;
                }
                try (JsonParser p = buffered.asParserOnFirstToken(ctxt)) {
                    if (builderBased) {
                        bean = prop.deserializeSetAndReturn(p, ctxt, bean);
                    } else {
                        prop.deserializeAndSet(p, ctxt, bean);
                    }
                }
            }
        }
        return bean;
    }

    // !!! TODO: remove from 3.2 or later (internal API)
    /**
     * @deprecated Since 3.1 use {@link #processUnwrapped(JsonParser, DeserializationContext, Object, TokenBuffer, boolean)}
     */
    @Deprecated // @since 3.1
    public Object processUnwrapped(JsonParser originalParser, DeserializationContext ctxt,
            Object bean, TokenBuffer buffered) {
        return processUnwrapped(originalParser, ctxt, bean, buffered, true);
    }

    /**
     * Generates a placeholder name for creator properties that don't have a name,
     * but are marked with `@JsonUnwrapped` annotation.
     *
     * @since 2.19
     */
    public static PropertyName creatorParamName(int index) {
        return new PropertyName(JSON_UNWRAPPED_NAME_PREFIX + index);
    }

    /**
     * Method that checks if the given property name belongs to any unwrapped property.
     *
     * @param propName Property name to check
     * @return {@code true} if name is recognized by an unwrapped deserializer
     *    (or may be accepted by "any setter" of one)
     *
     * @since 3.1
     */
    public boolean hasUnwrappedProperty(String propName) {
        return hasUnwrappedProperty(propName, null);
    }

    /**
     * Method that checks if the given property name belongs to any unwrapped property,
     * given names explicitly ignored for the enclosing type: name that only matches
     * an unwrapped property case-insensitively is not considered to belong to it
     * if it is one of ignored names. Name that matches exactly is, regardless
     * (see [databind#1075]).
     *
     * @param propName Property name to check
     * @param ignoredNames Names explicitly ignored for the enclosing type, if any
     *    (may be {@code null})
     *
     * @return {@code true} if name is recognized by an unwrapped deserializer
     *    (or may be accepted by "any setter" of one)
     *
     * @since 3.4
     */
    public boolean hasUnwrappedProperty(String propName, Set<String> ignoredNames) {
        // [databind#6001]: an opaque (non-introspectable) unwrapper, or an "any setter"
        //   not limited by prefix/suffix, means we cannot tell which properties are
        //   unwrapped, so accept all.
        if (_acceptsAllUnwrapped) {
            return true;
        }
        if (_unwrappedPropertyNames.contains(propName)) {
            return true;
        }
        for (NameTransformer xform : _anySetterTransformers) {
            if (xform.reverse(propName) != null) {
                return true;
            }
        }
        // [databind#6247]: name may differ in case, if unwrapped deserializer
        //   matches names case-insensitively: but not if explicitly ignored
        if (_caseInsensitivePropertyNames.isEmpty()
                || ((ignoredNames != null) && ignoredNames.contains(propName))) {
            return false;
        }
        return _caseInsensitivePropertyNames.contains(propName.toLowerCase(_caseInsensitiveLocale));
    }

    /**
     * Method for collecting property names recognized by unwrapped deserializers.
     *
     * @since 3.1
     */
    public void collectUnwrappedPropertyNamesTo(Set<String> names) {
        _collectUnwrappedPropertyNames(names);
    }

    /**
     * Method for collecting lower-cased names of properties that unwrapped
     * deserializers match case-insensitively.
     *
     * @since 3.4
     */
    public void collectCaseInsensitivePropertyNamesTo(Set<String> names) {
        names.addAll(_caseInsensitivePropertyNames);
    }

    /**
     * Helper method to collect unwrapped property names.
     *
     * @return {@code true} if all otherwise-unrecognized properties must be accepted
     *    as unwrapped (some deserializer has an "any setter" or is "opaque").
     *
     * @since 3.1
     */
    private boolean _collectUnwrappedPropertyNames(Set<String> names) {
        boolean acceptsAll = false;
        for (SettableBeanProperty prop : _properties) {
            if (prop != null) {
                acceptsAll |= prop.collectValuePropertyNamesTo(names);
            }
        }
        for (SettableBeanProperty prop : _creatorProperties) {
            if (prop != null) {
                acceptsAll |= prop.collectValuePropertyNamesTo(names);
            }
        }
        return acceptsAll;
    }
}
