package tools.jackson.databind.deser.impl;

import java.util.*;

import tools.jackson.databind.*;
import tools.jackson.databind.deser.SettableBeanProperty;

/**
 * Lookup handler for deserializing properties annotated with {@code @JsonWrapped}.
 * Maps wrapper names to their inner {@link SettableBeanProperty} lookup tables,
 * supporting {@code @JsonAlias} on inner properties and case-insensitive matching.
 *
 * @since 3.4
 */
public class WrappedPropertyHandler implements java.io.Serializable
{
    @java.io.Serial
    private static final long serialVersionUID = 1L;

    protected final Map<String, List<SettableBeanProperty>> _wrappedProperties;
    protected final Map<String, Map<String, SettableBeanProperty>> _innerLookups;
    protected final boolean _caseInsensitive;
    protected final Locale _locale;

    public WrappedPropertyHandler(boolean caseInsensitive, Locale locale) {
        _wrappedProperties = new LinkedHashMap<>();
        _innerLookups = new LinkedHashMap<>();
        _caseInsensitive = caseInsensitive;
        _locale = (locale != null) ? locale : Locale.getDefault();
    }

    protected WrappedPropertyHandler(
            Map<String, List<SettableBeanProperty>> wrappedProperties,
            boolean caseInsensitive, Locale locale,
            DeserializationConfig config)
    {
        _wrappedProperties = wrappedProperties;
        _caseInsensitive = caseInsensitive;
        _locale = (locale != null) ? locale : Locale.getDefault();
        _innerLookups = new LinkedHashMap<>();
        for (Map.Entry<String, List<SettableBeanProperty>> entry : wrappedProperties.entrySet()) {
            String wrapperKey = _normalize(entry.getKey());
            Map<String, SettableBeanProperty> lookup = _innerLookups
                    .computeIfAbsent(wrapperKey, k -> new HashMap<>());
            for (SettableBeanProperty prop : entry.getValue()) {
                _addToLookup(lookup, prop, config);
            }
        }
    }

    public void addProperty(String wrapperName, SettableBeanProperty prop,
            DeserializationConfig config)
    {
        _wrappedProperties.computeIfAbsent(wrapperName, k -> new ArrayList<>())
                .add(prop);
        Map<String, SettableBeanProperty> lookup = _innerLookups
                .computeIfAbsent(_normalize(wrapperName), k -> new HashMap<>());
        _addToLookup(lookup, prop, config);
    }

    public WrappedPropertyHandler withCaseInsensitivity(boolean caseInsensitive,
            DeserializationConfig config)
    {
        if (caseInsensitive == _caseInsensitive) {
            return this;
        }
        return new WrappedPropertyHandler(_wrappedProperties, caseInsensitive, _locale, config);
    }

    /**
     * Returns the inner-property lookup map for the given wrapper field name,
     * or {@code null} if {@code wrapperName} is not a known wrapper group.
     */
    public Map<String, SettableBeanProperty> findGroup(String wrapperName) {
        return _innerLookups.get(_normalize(wrapperName));
    }

    /**
     * Finds an inner property within the given group map, honoring case-insensitivity.
     */
    public SettableBeanProperty findInnerProperty(Map<String, SettableBeanProperty> group,
            String innerName)
    {
        return group.get(_normalize(innerName));
    }

    private void _addToLookup(Map<String, SettableBeanProperty> lookup,
            SettableBeanProperty prop, DeserializationConfig config)
    {
        lookup.put(_normalize(prop.getName()), prop);
        if (config != null) {
            List<PropertyName> aliases = prop.findAliases(config);
            if (!aliases.isEmpty()) {
                for (PropertyName alias : aliases) {
                    lookup.putIfAbsent(_normalize(alias.getSimpleName()), prop);
                }
            }
        }
    }

    private String _normalize(String name) {
        return _caseInsensitive ? name.toLowerCase(_locale) : name;
    }
}
