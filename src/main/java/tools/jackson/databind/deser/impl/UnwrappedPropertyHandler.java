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
     * Unwrapped deserializers for which we cannot tell from property names alone
     * whether an incoming property is "unwrapped": either the deserializer has an
     * "any setter" (see {@link com.fasterxml.jackson.annotation.JsonAnySetter}), or
     * is "opaque" -- declares no property names (via
     * {@link ValueDeserializer#collectAllPropertyNamesTo}), as is the case for custom
     * unwrapping deserializers that capture arbitrary fields. Otherwise-unrecognized
     * properties are routed to these deserializers -- as was the case before
     * [databind#650].
     *<p>
     * Each entry is the {@link NameTransformer} the deserializer was unwrapped with,
     * or {@code null} if it has none to expose. [databind#6118]: for a deserializer
     * unwrapped with a prefix/suffix we <i>can</i> tell after all -- only names that
     * transformation could have produced belong to it -- so the entry lets us keep
     * the remaining properties available to the enclosing bean.
     *
     * @since 3.4
     */
    protected final List<NameTransformer> _acceptAllTransformers;

    /**
     * Whether any of {@link #_acceptAllTransformers} accepts all names (is {@code null}
     * or {@link NameTransformer#NOP}), in which case there is no need to check names.
     *
     * @since 3.1
     */
    protected final boolean _acceptsAllUnwrapped;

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
        _creatorProperties = new ArrayList<>();
        _properties = new ArrayList<>();
        // placeholder: won't be modified in-place
        _unwrappedPropertyNames = Collections.emptySet();
        _acceptAllTransformers = Collections.emptyList();
        _acceptsAllUnwrapped = false;
        _caseInsensitivePropertyNames = Collections.emptySet();
        // placeholder as well: not used since there are no case-insensitive names
        _caseInsensitiveLocale = Locale.ROOT;
    }

    /**
     * @since 3.4
     */
    protected UnwrappedPropertyHandler(List<SettableBeanProperty> creatorProps,
            List<SettableBeanProperty> props,
            Set<String> unwrappedPropertyNames,
            List<NameTransformer> acceptAllTransformers,
            Set<String> caseInsensitivePropertyNames, Locale caseInsensitiveLocale) {
        _creatorProperties = creatorProps;
        _properties = props;
        _unwrappedPropertyNames = unwrappedPropertyNames;
        _acceptAllTransformers = acceptAllTransformers;
        _acceptsAllUnwrapped = acceptAllTransformers.contains(null)
                || acceptAllTransformers.contains(NameTransformer.NOP);
        _caseInsensitivePropertyNames = caseInsensitivePropertyNames;
        _caseInsensitiveLocale = caseInsensitiveLocale;
    }

    /**
     * Creates a new UnwrappedPropertyHandler with initialized unwrapped property names cache.
     *<p>
     * NOTE: does not support case-insensitive matching of names.
     *
     * @since 3.1
     *
     * @deprecated Since 3.4 use {@link #initializeUnwrappedPropertyNames(DeserializationContext)}
     */
    @Deprecated // since 3.4
    public UnwrappedPropertyHandler initializeUnwrappedPropertyNames() {
        Set<String> unwrappedNames = new HashSet<>();
        List<NameTransformer> acceptAll = new ArrayList<>();
        _collectUnwrappedPropertyNames(_properties, _creatorProperties,
                unwrappedNames, acceptAll, null, null);
        return new UnwrappedPropertyHandler(_creatorProperties, _properties, unwrappedNames, acceptAll,
                // no case-insensitive names, so Locale is not used: just a placeholder
                Collections.emptySet(), Locale.ROOT);
    }

    /**
     * Creates a new UnwrappedPropertyHandler with initialized unwrapped property names cache.
     *
     * @since 3.4
     */
    public UnwrappedPropertyHandler initializeUnwrappedPropertyNames(DeserializationContext ctxt) {
        return _withCollectedNames(ctxt, _creatorProperties, _properties);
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

        return _withCollectedNames(ctxt, renamedCreatorProps, renamedProps);
    }

    /**
     * Helper method for constructing handler for given properties, with names they
     * accept collected.
     *
     * @since 3.4
     */
    private static UnwrappedPropertyHandler _withCollectedNames(DeserializationContext ctxt,
            List<SettableBeanProperty> creatorProps, List<SettableBeanProperty> props)
    {
        Set<String> names = new HashSet<>();
        Set<String> ciNames = new HashSet<>();
        List<NameTransformer> acceptAll = new ArrayList<>();
        final Locale nameLocale = ctxt.getConfig().getPropertyNameLocale();
        _collectUnwrappedPropertyNames(props, creatorProps,
                names, acceptAll, ciNames, _caseInsensitiveTypeIds(ctxt) ? nameLocale : null);
        return new UnwrappedPropertyHandler(creatorProps, props, names,
                acceptAll, ciNames, nameLocale);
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
     *    (or if any of them has "any setter")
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
     *    (or if any of them has "any setter")
     *
     * @since 3.4
     */
    public boolean hasUnwrappedProperty(String propName, Set<String> ignoredNames) {
        // [databind#6001]: an "any setter" or opaque (non-introspectable) unwrapper
        //   means we cannot tell which properties are unwrapped, so accept all...
        if (_acceptsAllUnwrapped) {
            return true;
        }
        if (_unwrappedPropertyNames.contains(propName)) {
            return true;
        }
        for (NameTransformer xform : _acceptAllTransformers) {
            // ... except that [databind#6118] with a prefix/suffix we can: a name the
            // transformation could not have produced is not that bean's property, and
            // must stay available to the enclosing bean (its own "any setter", say)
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
        collectUnwrappedPropertyNamesTo(names, new ArrayList<>());
    }

    /**
     * Variant that also collects the {@link NameTransformer}s of unwrapped deserializers
     * that accept all otherwise-unrecognized properties, so that the information survives
     * nesting of {@code @JsonUnwrapped} values. [databind#6118]
     *
     * @since 3.4
     */
    public void collectUnwrappedPropertyNamesTo(Set<String> names,
            List<NameTransformer> acceptAllTransformers) {
        _collectUnwrappedPropertyNames(_properties, _creatorProperties, names,
                acceptAllTransformers, null, null);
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
     * Type id property is matched case-insensitively only if enabled for mapper:
     * see {@code AsPropertyTypeDeserializer}.
     *
     * @since 3.4
     */
    private static boolean _caseInsensitiveTypeIds(DeserializationContext ctxt) {
        return ctxt.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES);
    }

    /**
     * Helper method to collect unwrapped property names.
     *
     * @param acceptAllTransformers List to which transformers of deserializers that
     *    accept all otherwise-unrecognized properties are added (see
     *    {@link #_acceptAllTransformers})
     * @param ciNames If not {@code null}, set to which lower-cased names of properties
     *    matched case-insensitively are added (see {@link #_caseInsensitivePropertyNames})
     * @param typeIdLocale Locale for lower-casing type id property names, if they are
     *    matched case-insensitively; {@code null} if not
     *
     * @since 3.1
     */
    private static void _collectUnwrappedPropertyNames(List<SettableBeanProperty> properties,
            List<SettableBeanProperty> creatorProperties,
            Set<String> names, List<NameTransformer> acceptAllTransformers,
            Set<String> ciNames, Locale typeIdLocale) {
        for (SettableBeanProperty prop : properties) {
            if (prop != null) {
                prop.collectValuePropertyNamesTo(names, acceptAllTransformers);
                _collectCaseInsensitivePropertyNames(prop, ciNames, typeIdLocale);
            }
        }
        for (SettableBeanProperty prop : creatorProperties) {
            if (prop != null) {
                prop.collectValuePropertyNamesTo(names, acceptAllTransformers);
                _collectCaseInsensitivePropertyNames(prop, ciNames, typeIdLocale);
            }
        }
    }

    /**
     * Helper method to collect lower-cased names of properties of given unwrapped
     * property that its deserializer matches case-insensitively ([databind#6247]).
     *
     * @since 3.4
     */
    private static void _collectCaseInsensitivePropertyNames(SettableBeanProperty prop,
            Set<String> ciNames, Locale typeIdLocale) {
        if (ciNames == null) {
            return;
        }
        ValueDeserializer<Object> deser = prop.getValueDeserializer();
        if (deser != null) {
            deser.collectCaseInsensitivePropertyNamesTo(ciNames);
        }
        // Type id property of polymorphic unwrapped value (see [databind#6332])
        if (typeIdLocale != null) {
            TypeDeserializer typeDeser = prop.getValueTypeDeserializer();
            if (typeDeser != null) {
                JsonTypeInfo.As incl = typeDeser.getTypeInclusion();
                if (incl == JsonTypeInfo.As.PROPERTY || incl == JsonTypeInfo.As.EXISTING_PROPERTY) {
                    final String typeIdName = typeDeser.getPropertyName();
                    if (typeIdName != null) {
                        ciNames.add(typeIdName.toLowerCase(typeIdLocale));
                    }
                }
            }
        }
    }
}
