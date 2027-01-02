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
     * "any setter" (see {@link com.fasterxml.jackson.annotation.JsonAnySetter}) and is
     * not one of {@link #_anySetterDeserializers}, or is "opaque" -- declares no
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
     * Unwrapped deserializers that have an "any setter": these need to be asked which
     * names they accept, since the rest belong to the enclosing bean (its "any setter",
     * or handling of unknown properties) ([databind#6689]).
     *
     * @since 3.4
     */
    protected final List<ValueDeserializer<?>> _anySetterDeserializers;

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
        _acceptsAllUnwrapped = false;
        _caseInsensitivePropertyNames = Collections.emptySet();
        // placeholder as well: not used since there are no case-insensitive names
        _caseInsensitiveLocale = Locale.ROOT;
        _anySetterDeserializers = Collections.emptyList();
    }

    protected UnwrappedPropertyHandler(List<SettableBeanProperty> creatorProps,
            List<SettableBeanProperty> props,
            Set<String> unwrappedPropertyNames,
            boolean acceptsAllUnwrapped) {
        this(creatorProps, props, unwrappedPropertyNames, acceptsAllUnwrapped,
                // no case-insensitive names, so Locale is not used: just a placeholder
                Collections.emptySet(), Locale.ROOT, Collections.emptyList());
    }

    /**
     * @since 3.4
     */
    protected UnwrappedPropertyHandler(List<SettableBeanProperty> creatorProps,
            List<SettableBeanProperty> props,
            Set<String> unwrappedPropertyNames,
            boolean acceptsAllUnwrapped,
            Set<String> caseInsensitivePropertyNames, Locale caseInsensitiveLocale,
            List<ValueDeserializer<?>> anySetterDeserializers) {
        _creatorProperties = creatorProps;
        _properties = props;
        _unwrappedPropertyNames = unwrappedPropertyNames;
        _acceptsAllUnwrapped = acceptsAllUnwrapped;
        _caseInsensitivePropertyNames = caseInsensitivePropertyNames;
        _caseInsensitiveLocale = caseInsensitiveLocale;
        _anySetterDeserializers = anySetterDeserializers;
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
        boolean acceptsAll = _collectUnwrappedPropertyNames(_properties, _creatorProperties,
                unwrappedNames, null, null, null);
        return new UnwrappedPropertyHandler(_creatorProperties, _properties, unwrappedNames, acceptsAll);
    }

    /**
     * Creates a new UnwrappedPropertyHandler with initialized unwrapped property names cache.
     *
     * @since 3.4
     */
    public UnwrappedPropertyHandler initializeUnwrappedPropertyNames(DeserializationContext ctxt) {
        Set<String> unwrappedNames = new HashSet<>();
        Set<String> ciNames = new HashSet<>();
        List<ValueDeserializer<?>> anySetterDesers = new ArrayList<>();
        final Locale nameLocale = ctxt.getConfig().getPropertyNameLocale();
        boolean acceptsAll = _collectUnwrappedPropertyNames(_properties, _creatorProperties,
                unwrappedNames, ciNames, _caseInsensitiveTypeIds(ctxt) ? nameLocale : null,
                anySetterDesers);
        return new UnwrappedPropertyHandler(_creatorProperties, _properties, unwrappedNames,
                acceptsAll, ciNames, nameLocale, anySetterDesers);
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

        return new UnwrappedPropertyHandler(renamedCreatorProps, renamedProps,
                Collections.emptySet(), false)
                .initializeUnwrappedPropertyNames(ctxt);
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
        // Only scan the buffer when the feature is enabled; otherwise the
        // names are never consulted.
        final Set<String> bufferedNames =
                ctxt.isEnabled(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED)
                        ? _bufferedPropertyNames(ctxt, buffered)
                        : Collections.emptySet();
        for (SettableBeanProperty prop : _creatorProperties) {
            if ((activeView != null) && !prop.visibleInView(activeView)) {
                continue;
            }
            // [databind#6672]: USE_NULL_FOR_EMPTY_UNWRAPPED applies to creator
            // parameters too, not only to fields/setters.
            if (!_hasUnwrappedContent(ctxt, prop, bufferedNames)) {
                values.assignParameter(prop, null);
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
        final boolean nullForEmpty =
                ctxt.isEnabled(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED);
        if (hasUnwrappedContent
                || _unwrappedPropertyNames.isEmpty()
                // [databind#1709]: Skip deserialization if no unwrapped content
                // at all, so empty any-setter/opaque properties stay null too.
                || !nullForEmpty) {
            // [databind#6671]: when some unwrapped content exists, emptiness
            // is decided per unwrapped property, not once for the whole bean:
            // one populated unwrapped property must not force empty instances
            // for the others. The buffer is only scanned when the feature is
            // enabled, since the names are otherwise never consulted.
            final Set<String> bufferedNames = (hasUnwrappedContent && nullForEmpty)
                    ? _bufferedPropertyNames(ctxt, buffered) : Collections.emptySet();
            // [databind#6060]: honor active @JsonView -- skip Field/Setter properties not
            // visible in the active view rather than populating them from buffered input.
            final Class<?> activeView = ctxt.getActiveView();
            for (SettableBeanProperty prop : _properties) {
                if ((activeView != null) && !prop.visibleInView(activeView)) {
                    continue;
                }
                // Per-property check only when some unwrapped content was
                // seen; with none, the guard above has already decided
                // (any-setter/opaque properties still deserialize as before).
                if (hasUnwrappedContent && !_hasUnwrappedContent(ctxt, prop, bufferedNames)) {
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

    /**
     * Whether the buffered input contains any property belonging to the given
     * unwrapped property. Returns {@code true} (deserialize as before) when
     * {@link DeserializationFeature#USE_NULL_FOR_EMPTY_UNWRAPPED} is disabled,
     * or when the property's deserializer accepts arbitrary names (any-setter
     * or opaque) so emptiness cannot be told from property names alone.
     *
     * @since 3.4
     */
    private boolean _hasUnwrappedContent(DeserializationContext ctxt,
            SettableBeanProperty prop, Set<String> bufferedNames)
    {
        if (!ctxt.isEnabled(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED)) {
            return true;
        }
        if (bufferedNames.isEmpty()) {
            // No unwrapped input at all: empty regardless of whether the
            // property's names can be enumerated.
            return false;
        }
        Set<String> ownNames = new HashSet<>();
        boolean acceptsAll = prop.collectValuePropertyNamesTo(ownNames);
        if (acceptsAll || ownNames.isEmpty()) {
            return true;
        }
        for (String name : ownNames) {
            if (name != null && bufferedNames.contains(name)) {
                return true;
            }
        }
        // Names matched case-insensitively (see [databind#6247]) also count.
        Set<String> ciNames = new HashSet<>();
        _collectCaseInsensitivePropertyNames(prop, ciNames,
                _caseInsensitiveTypeIds(ctxt) ? _caseInsensitiveLocale : null);
        if (!ciNames.isEmpty()) {
            for (String bufferedName : bufferedNames) {
                if (ciNames.contains(bufferedName.toLowerCase(_caseInsensitiveLocale))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Top-level property names present in the buffered unwrapped input.
     *
     * @since 3.4
     */
    private Set<String> _bufferedPropertyNames(DeserializationContext ctxt, TokenBuffer buffered)
    {
        Set<String> names = new HashSet<>();
        try (JsonParser p = buffered.asParserOnFirstToken(ctxt)) {
            // asParserOnFirstToken() has already consumed the buffer's
            // leading START_OBJECT, so top-level property names appear at
            // depth 1.
            int depth = 1;
            JsonToken token;
            while ((token = p.nextToken()) != null) {
                if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
                    depth++;
                } else if (token == JsonToken.END_OBJECT || token == JsonToken.END_ARRAY) {
                    depth--;
                } else if (token == JsonToken.PROPERTY_NAME && depth == 1) {
                    names.add(p.currentName());
                }
            }
        }
        return names;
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
        // [databind#6001]: an "any setter" (unless checked below) or opaque
        //   (non-introspectable) unwrapper means we cannot tell which properties are
        //   unwrapped, so accept all.
        if (_acceptsAllUnwrapped) {
            return true;
        }
        if (_unwrappedPropertyNames.contains(propName)) {
            return true;
        }
        for (ValueDeserializer<?> deser : _anySetterDeserializers) {
            if (deser.acceptsUnwrappedProperty(propName)) {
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
        _collectUnwrappedPropertyNames(_properties, _creatorProperties, names, null, null, null);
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
     * @param ciNames If not {@code null}, set to which lower-cased names of properties
     *    matched case-insensitively are added (see {@link #_caseInsensitivePropertyNames})
     * @param typeIdLocale Locale for lower-casing type id property names, if they are
     *    matched case-insensitively; {@code null} if not
     * @param anySetterDesers If not {@code null}, list to which deserializers with
     *    "any setter" are added, instead of accepting all properties because of them
     *
     * @return {@code true} if all otherwise-unrecognized properties must be accepted
     *    as unwrapped (some deserializer has an "any setter", and was not added to
     *    {@code anySetterDesers}; or is "opaque").
     *
     * @since 3.1
     */
    private boolean _collectUnwrappedPropertyNames(List<SettableBeanProperty> properties,
            List<SettableBeanProperty> creatorProperties,
            Set<String> names, Set<String> ciNames, Locale typeIdLocale,
            List<ValueDeserializer<?>> anySetterDesers) {
        boolean acceptsAll = false;
        for (SettableBeanProperty prop : properties) {
            if (prop != null) {
                acceptsAll |= _collectPropertyNames(prop, names, anySetterDesers);
                _collectCaseInsensitivePropertyNames(prop, ciNames, typeIdLocale);
            }
        }
        for (SettableBeanProperty prop : creatorProperties) {
            if (prop != null) {
                acceptsAll |= _collectPropertyNames(prop, names, anySetterDesers);
                _collectCaseInsensitivePropertyNames(prop, ciNames, typeIdLocale);
            }
        }
        return acceptsAll;
    }

    // @since 3.4
    private static boolean _collectPropertyNames(SettableBeanProperty prop,
            Set<String> names, List<ValueDeserializer<?>> anySetterDesers) {
        if (!prop.collectValuePropertyNamesTo(names)) {
            return false;
        }
        // Prefix/suffix is not (yet) applied to polymorphic subtypes: must accept all
        if ((anySetterDesers == null) || prop.hasValueTypeDeserializer()
                || !prop.getValueDeserializer().hasAnySetter()) {
            return true;
        }
        anySetterDesers.add(prop.getValueDeserializer());
        return false;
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
