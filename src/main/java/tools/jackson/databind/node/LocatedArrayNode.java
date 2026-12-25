package tools.jackson.databind.node;

import java.util.*;

import tools.jackson.core.TokenStreamLocation;
import tools.jackson.databind.JsonNode;

/**
 * Array node that retains source locations for its tokens.
 * Used internally by tree deserializers when location tracking is enabled.
 *
 * @since 3.4
 */
public final class LocatedArrayNode extends ArrayNode
{
    private final LocatedElements _elements;
    private TokenStreamLocation _startLocation = TokenStreamLocation.NA;
    private TokenStreamLocation _endLocation = TokenStreamLocation.NA;

    public LocatedArrayNode(JsonNodeFactory factory) {
        this(factory, new LocatedElements());
    }

    private LocatedArrayNode(JsonNodeFactory factory, LocatedElements elements) {
        super(factory, elements);
        _elements = elements;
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

    public TokenStreamLocation elementLocation(int index) {
        return (index < 0 || index >= size()) ? TokenStreamLocation.NA : _elements.locations.get(index);
    }

    public void setElementLocation(int index, TokenStreamLocation location) {
        if (index >= 0 && index < size()) {
            _elements.locations.set(index, (location == null) ? TokenStreamLocation.NA : location);
        }
    }

    @Override
    public LocatedArrayNode deepCopy() {
        LocatedArrayNode copy = new LocatedArrayNode(_nodeFactory);
        copy._startLocation = _startLocation;
        copy._endLocation = _endLocation;
        for (int i = 0; i < size(); ++i) {
            copy.add(get(i).deepCopy());
            copy.setElementLocation(i, elementLocation(i));
        }
        return copy;
    }

    // All array operations, including mutations through the values() view,
    // go through this list so that locations always follow element indices.
    private static final class LocatedElements extends AbstractList<JsonNode>
            implements RandomAccess
    {
        private final ArrayList<JsonNode> values = new ArrayList<>();
        private final ArrayList<TokenStreamLocation> locations = new ArrayList<>();

        @Override
        public int size() {
            return values.size();
        }

        @Override
        public JsonNode get(int index) {
            return values.get(index);
        }

        @Override
        public JsonNode set(int index, JsonNode value) {
            JsonNode old = values.set(index, value);
            locations.set(index, TokenStreamLocation.NA);
            return old;
        }

        @Override
        public void add(int index, JsonNode value) {
            values.add(index, value);
            locations.add(index, TokenStreamLocation.NA);
            ++modCount;
        }

        @Override
        public JsonNode remove(int index) {
            JsonNode old = values.remove(index);
            locations.remove(index);
            ++modCount;
            return old;
        }

        @Override
        public boolean addAll(Collection<? extends JsonNode> elements) {
            int oldSize = size();
            if (!values.addAll(elements)) {
                return false;
            }
            locations.addAll(Collections.nCopies(size() - oldSize, TokenStreamLocation.NA));
            ++modCount;
            return true;
        }

        @Override
        public void clear() {
            values.clear();
            locations.clear();
            ++modCount;
        }
    }
}
