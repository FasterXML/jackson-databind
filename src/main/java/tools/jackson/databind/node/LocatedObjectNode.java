package tools.jackson.databind.node;

import java.util.*;

import tools.jackson.core.TokenStreamLocation;
import tools.jackson.databind.JsonNode;

/**
 * Object node that retains source locations for its tokens.
 * Used internally by tree deserializers when location tracking is enabled.
 *
 * @since 3.4
 */
public final class LocatedObjectNode extends ObjectNode
{
    private final LocatedProperties _properties;
    private TokenStreamLocation _startLocation = TokenStreamLocation.NA;
    private TokenStreamLocation _endLocation = TokenStreamLocation.NA;

    public LocatedObjectNode(JsonNodeFactory factory) {
        this(factory, new LocatedProperties());
    }

    private LocatedObjectNode(JsonNodeFactory factory, LocatedProperties properties) {
        super(factory, properties);
        _properties = properties;
    }

    public void setStartLocation(TokenStreamLocation location) {
        _startLocation = (location == null) ? TokenStreamLocation.NA : location;
    }

    public void setEndLocation(TokenStreamLocation location) {
        _endLocation = (location == null) ? TokenStreamLocation.NA : location;
    }

    public TokenStreamLocation startLocation() {
        return _startLocation;
    }

    public TokenStreamLocation endLocation() {
        return _endLocation;
    }

    public TokenStreamLocation nameLocation(String name) {
        LocatedProperty property = _properties.entries.get(name);
        return (property == null) ? TokenStreamLocation.NA : property.nameLocation;
    }

    public TokenStreamLocation valueLocation(String name) {
        LocatedProperty property = _properties.entries.get(name);
        return (property == null) ? TokenStreamLocation.NA : property.valueLocation;
    }

    public void setPropertyLocations(String name, TokenStreamLocation nameLocation,
            TokenStreamLocation valueLocation) {
        LocatedProperty property = _properties.entries.get(name);
        if (property != null) {
            property.nameLocation = (nameLocation == null) ? TokenStreamLocation.NA : nameLocation;
            property.valueLocation = (valueLocation == null) ? TokenStreamLocation.NA : valueLocation;
        }
    }

    @Override
    public LocatedObjectNode deepCopy() {
        LocatedObjectNode copy = new LocatedObjectNode(_nodeFactory);
        copy._startLocation = _startLocation;
        copy._endLocation = _endLocation;
        for (LocatedProperty property : _properties.entries.values()) {
            String name = property.getKey();
            copy.set(name, property.getValue().deepCopy());
            copy.setPropertyLocations(name, property.nameLocation, property.valueLocation);
        }
        return copy;
    }

    // Keep the locations in the map entries themselves, so all inherited
    // mutators (including changes through properties(), values() and
    // propertyNames()) maintain the association between a value and its location.
    private static final class LocatedProperty extends AbstractMap.SimpleEntry<String, JsonNode>
    {
        TokenStreamLocation nameLocation = TokenStreamLocation.NA;
        TokenStreamLocation valueLocation = TokenStreamLocation.NA;

        LocatedProperty(String name, JsonNode value) {
            super(name, value);
        }

        @Override
        public JsonNode setValue(JsonNode value) {
            nameLocation = TokenStreamLocation.NA;
            valueLocation = TokenStreamLocation.NA;
            return super.setValue(value);
        }
    }

    private static final class LocatedProperties extends AbstractMap<String, JsonNode>
    {
        final Map<String, LocatedProperty> entries = new LinkedHashMap<>();

        @Override
        public int size() {
            return entries.size();
        }

        @Override
        public boolean containsKey(Object name) {
            return entries.containsKey(name);
        }

        @Override
        public JsonNode get(Object name) {
            LocatedProperty property = entries.get(name);
            return (property == null) ? null : property.getValue();
        }

        @Override
        public JsonNode put(String name, JsonNode value) {
            LocatedProperty property = entries.get(name);
            if (property != null) {
                return property.setValue(value);
            }
            entries.put(name, new LocatedProperty(name, value));
            return null;
        }

        @Override
        public JsonNode remove(Object name) {
            LocatedProperty property = entries.remove(name);
            return (property == null) ? null : property.getValue();
        }

        @Override
        public void clear() {
            entries.clear();
        }

        @Override
        public Set<Map.Entry<String, JsonNode>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public int size() {
                    return entries.size();
                }

                @Override
                public Iterator<Map.Entry<String, JsonNode>> iterator() {
                    Iterator<LocatedProperty> iterator = entries.values().iterator();
                    return new Iterator<>() {
                        @Override
                        public boolean hasNext() {
                            return iterator.hasNext();
                        }

                        @Override
                        public Map.Entry<String, JsonNode> next() {
                            return iterator.next();
                        }

                        @Override
                        public void remove() {
                            iterator.remove();
                        }
                    };
                }

                @Override
                public void clear() {
                    entries.clear();
                }
            };
        }
    }
}
