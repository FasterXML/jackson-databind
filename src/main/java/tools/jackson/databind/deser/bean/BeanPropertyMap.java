package tools.jackson.databind.deser.bean;

import java.util.*;

import tools.jackson.core.TokenStreamFactory;
import tools.jackson.core.sym.PropertyNameMatcher;
import tools.jackson.core.util.Named;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.PropertyName;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.util.IgnorePropertiesUtil;
import tools.jackson.databind.util.NameTransformer;

/**
 * Helper class used for storing mapping from property name to
 * {@link SettableBeanProperty} instances.
 *<p>
 * Note that this class is used instead of generic {@link java.util.HashMap}
 * for bit of performance gain (and some memory savings): although default
 * implementation is very good for generic use cases, it can be streamlined
 * a bit for specific use case we have. Even relatively small improvements
 * matter since this is directly on the critical path during deserialization,
 * as it is done for each and every POJO property deserialized.
 */
public class BeanPropertyMap
    implements Iterable<SettableBeanProperty>
{
    /*
    /**********************************************************************
    /* Configuration
    /**********************************************************************
     */

    /**
     * Array of properties in the exact order they were handed in. This is
     * used by as-array serialization, deserialization.
     * Contains both primary properties (first <code>_primaryCount</code>
     * entries) and possible aliased mappings
     */
    private SettableBeanProperty[] _propsInOrder;

    /**
     * Positions of placeholders (see {@link #withPlaceholders}), if any
     * ({@code null} if none):
     * each expressed as number of entries of {@code _propsInOrder} that precede
     * the placeholder, in ascending order.
     *
     * @since 3.4
     */
    private int[] _placeholders;

    /**
     * Names of properties that {@code _placeholders} are for, aligned with it.
     *
     * @since 3.4
     */
    private String[] _placeholderNames;

    /**
     * Properties in order that positional ("as-array") representation has, if
     * there are placeholders ({@code null} if none): entries of {@code _propsInOrder}
     * with {@code null} for each placeholder. Kept in sync with {@code _propsInOrder}
     * since array is retained by as-array deserializers.
     *
     * @since 3.4
     */
    private SettableBeanProperty[] _positionalProps;

    /**
     * Configuration of alias mappings, if any (`null` if none),
     * aligned with properties in <code>_propsInOrder</code>
     */
    private PropertyName[][] _aliasDefs;

    private final Locale _locale;

    private final boolean _caseInsensitive;

    /*
    /**********************************************************************
    /* Lookup index information constructed
    /**********************************************************************
     */

    private transient PropertyNameMatcher _nameMatcher;

    /**
     * Lazily instantiated array of properties mapped from lookup index, in which
     * first entries are same as in <code>_propsInOrder</code> followed by alias
     * mappings.
     */
    private transient SettableBeanProperty[] _propsWithAliases;

    /*
    /**********************************************************************
    /* Construction
    /**********************************************************************
     */

    /**
     * @param caseInsensitive Whether property name matching should case-insensitive or not
     * @param props Sequence of primary properties to index
     * @param aliasDefs Alias mappings, if any (null if none)
     * @param assignIndexes Whether to assign indices to property entities or not
     */
    protected BeanPropertyMap(Collection<SettableBeanProperty> props,
            PropertyName[][] aliasDefs,
            Locale locale, boolean caseInsensitive,
            boolean assignIndexes)
    {
        _locale = locale;
        _caseInsensitive = caseInsensitive;
        _aliasDefs = aliasDefs;
        _propsInOrder = props.toArray(new SettableBeanProperty[0]);
        // [databind#6324]: alias definitions must be aligned with properties
        // (see also [databind#5884]); verify here so mismatch fails fast
        if ((aliasDefs != null) && (aliasDefs.length != _propsInOrder.length)) {
            throw new IllegalArgumentException(String.format(
                    "Internal error: alias definitions (%d) not aligned with properties (%d)",
                    aliasDefs.length, _propsInOrder.length));
        }
        // Former `assignIndexes`
        // order is arbitrary, but stable:
        if (assignIndexes) {
            // note: only assign to primary entries, not to aliased (since they are dups)
            for (int i = 0, end = props.size(); i < end; ++i) {
                _propsInOrder[i].assignIndex(i);
            }
        }
    }

    protected BeanPropertyMap(BeanPropertyMap base, boolean caseInsensitive)
    {
        _locale = base._locale;
        _caseInsensitive = caseInsensitive;
        _aliasDefs = base._aliasDefs;

        // 16-May-2016, tatu: Alas, not enough to just change flag, need to re-init as well.
        _propsInOrder = Arrays.copyOf(base._propsInOrder, base._propsInOrder.length);
        _assignPlaceholders(base._placeholders, base._placeholderNames);
//        init(Arrays.asList(_propsInOrder));
    }

    public static BeanPropertyMap construct(MapperConfig<?> config,
            Collection<SettableBeanProperty> props,
            PropertyName[][] aliases,
            boolean caseInsensitive)
    {
        // [databind#6553]: use Locale for property names, not one for values
        return new BeanPropertyMap(props, aliases,
                config.getPropertyNameLocale(), caseInsensitive, true);
    }

    /*
    /**********************************************************************
    /* "Mutant factory" methods
    /**********************************************************************
     */

    /**
     * Mutant factory method that constructs a new instance if desired case-insensitivity
     * state differs from the state of this instance; if states are the same, returns
     * <code>this</code>.
     */
    public BeanPropertyMap withCaseInsensitivity(boolean state) {
        if (_caseInsensitive == state) {
            return this;
        }
        return new BeanPropertyMap(this, state);
    }

    /**
     * Mutant factory method that constructs a new instance with placeholders for
     * properties that are serialized but explicitly prevented from being
     * deserialized (like ones with {@code @JsonProperty(access = READ_ONLY)}):
     * needed when reading POJO from positional ("as-array") representation, to
     * skip values of such properties.
     *<p>
     * NOTE: internal method, to be called by {@code BeanDeserializerBuilder} only.
     *
     * @param positions Positions of placeholders: each expressed as number of
     *    properties of this map that precede the placeholder, in ascending order
     * @param names Names of properties placeholders are for, aligned with
     *    {@code positions}
     *
     * @since 3.4
     */
    public BeanPropertyMap withPlaceholders(int[] positions, String[] names) {
        return new BeanPropertyMap(this, _caseInsensitive)
                ._assignPlaceholders(positions, names);
    }

    /**
     * Mutant factory method that constructs a new instance without placeholders
     * (see {@link #withPlaceholders}) of properties with specified names (or, ones
     * not included), if any; if none, returns {@code this}.
     *
     * @since 3.4
     */
    BeanPropertyMap withoutPlaceholders(Collection<String> toExclude,
            Collection<String> toInclude)
    {
        if (_placeholders == null) {
            return this;
        }
        final int len = _placeholders.length;
        final int[] positions = new int[len];
        final String[] names = new String[len];
        int count = 0;
        for (int i = 0; i < len; ++i) {
            if (!IgnorePropertiesUtil.shouldIgnore(_placeholderNames[i], toExclude, toInclude)) {
                positions[count] = _placeholders[i];
                names[count++] = _placeholderNames[i];
            }
        }
        if (count == len) {
            return this;
        }
        return new BeanPropertyMap(this, _caseInsensitive)._assignPlaceholders(
                (count == 0) ? null : Arrays.copyOf(positions, count),
                (count == 0) ? null : Arrays.copyOf(names, count));
    }

    /**
     * Fluent copy method that creates a new instance that is a copy
     * of this instance except for one additional property that is
     * passed as the argument: if a property with the same name exists,
     * it is replaced (at the same position), otherwise new property is appended.
     * Note that method does not modify this instance but constructs
     * and returns a new one.
     */
    public BeanPropertyMap withProperty(SettableBeanProperty newProp)
    {
        // First: maybe just replace existing entry?
        // [databind#6352]: must not modify `this` (may be shared by
        // non-contextual deserializer), so replace in a copy
        final String key = newProp.getName();
        for (int i = 0, end = _propsInOrder.length; i < end; ++i) {
            if (_propsInOrder[i].getName().equals(key)) {
                ArrayList<SettableBeanProperty> newProps = new ArrayList<>(Arrays.asList(_propsInOrder));
                newProps.set(i, newProp);
                return new BeanPropertyMap(newProps, _aliasDefs,
                        _locale, _caseInsensitive, false)._assignPlaceholders(_placeholders, _placeholderNames);
            }
        }

        // If not, append
        ArrayList<SettableBeanProperty> newProps = new ArrayList<SettableBeanProperty>(Arrays.asList(_propsInOrder));
        newProps.add(newProp);
        // !!! TODO: assign index for the last entry?
        // [databind#6324]: Must also keep `_aliasDefs` aligned with `_propsInOrder`;
        // newly appended property has no aliases (yet)
        PropertyName[][] newAliases = (_aliasDefs == null) ? null
                : Arrays.copyOf(_aliasDefs, _aliasDefs.length + 1);
        return new BeanPropertyMap(newProps, newAliases, _locale, _caseInsensitive, false)
                ._assignPlaceholders(_placeholders, _placeholderNames);
    }

    /**
     * Mutant factory method for constructing a map where property <i>names</i>
     * are transformed using the given {@link NameTransformer}.
     *<p>
     * NOTE: transformer is applied to property names only; value deserializers
     * are left untouched. Non-unwrapped nested values deserialize from their
     * own JSON object (not a flattened one), so propagating a prefix/suffix
     * into their property names would be incorrect (see [databind#3178]).
     */
    public BeanPropertyMap renameAll(DeserializationContext ctxt,
            NameTransformer transformer)
    {
        if (transformer == null || (transformer == NameTransformer.NOP)) {
            return this;
        }
        // Try to retain insertion ordering as well
        final int len = _propsInOrder.length;
        ArrayList<SettableBeanProperty> newProps = new ArrayList<>(_propsInOrder.length);
        for (int i = 0; i < len; ++i) {
            SettableBeanProperty orig = _propsInOrder[i];
            if (orig == null) {
                newProps.add(null);
                continue;
            }
            String oldName = orig.getName();
            String newName = transformer.transform(oldName);
            if (oldName.equals(newName)) {
                newProps.add(orig);
                continue;
            }
            newProps.add(orig.withSimpleName(ctxt.canonicalizeString(newName)));
        }
        // 26-Feb-2017, tatu: Probably SHOULD handle renaming wrt Aliases?
        // NOTE: do NOT try reassigning indexes of properties; number doesn't change

        // !!! 18-Nov-2017, tatu: Should try recreating PropertyNameMatcher here but...
        return new BeanPropertyMap(newProps, _aliasDefs, _locale, _caseInsensitive, false)
                ._assignPlaceholders(_placeholders, _placeholderNames)
                .initMatcher(ctxt.tokenStreamFactory());
    }

    /**
     * Mutant factory method that will use this instance as the base, and
     * construct an instance that is otherwise same except for excluding
     * properties with specified names.
     */
    public BeanPropertyMap withoutProperties(Collection<String> toExclude)
    {
        return withoutProperties(toExclude, null);
    }

    /**
     * Mutant factory method that will use this instance as the base, and
     * construct an instance that is otherwise same except for excluding
     * properties with specified names, or including only the one marked
     * as included
     */
    public BeanPropertyMap withoutProperties(Collection<String> toExclude, Collection<String> toInclude)
    {
        if ((toExclude == null) || toExclude.isEmpty()) {
            if (toInclude == null) {
                return this;
            }
            toExclude = Collections.emptySet();
        }
        final int len = _propsInOrder.length;
        ArrayList<SettableBeanProperty> newProps = new ArrayList<>(len);
        // [databind#5884]: Must also filter _aliasDefs to stay aligned with properties
        List<PropertyName[]> newAliasList = (_aliasDefs != null)
                ? new ArrayList<PropertyName[]>(len) : null;
        // Placeholders are positioned by number of preceding properties: need
        // number of properties retained before each original property
        final int[] retainedBefore = new int[len + 1];

        for (int i = 0; i < len; ++i) {
            retainedBefore[i] = newProps.size();
            SettableBeanProperty prop = _propsInOrder[i];
            // 23-Jul-2020, tatu: Earlier comment from 2.x suggested `prop` could be null,
            //    checked, skipped, if so... but no more null checks
            if (!toExclude.contains(prop.getName())) {
                if (!IgnorePropertiesUtil.shouldIgnore(prop.getName(), toExclude, toInclude)) {
                    newProps.add(prop);
                    if (newAliasList != null) {
                        newAliasList.add(_keptAliases(prop, _aliasDefs[i], toExclude, toInclude));
                    }
                }
            }
        }
        PropertyName[][] newAliases = (newAliasList != null)
                ? newAliasList.toArray(new PropertyName[0][]) : _aliasDefs;
        // should we try to re-index? Apparently no need
        // 17-Nov-2017, tatu: do NOT try to change indexes since this could lead to discrepancies
        //    (unless we actually copy property instances)
        int[] newPlaceholders = null;
        if (_placeholders != null) {
            retainedBefore[len] = newProps.size();
            newPlaceholders = new int[_placeholders.length];
            for (int i = 0; i < newPlaceholders.length; ++i) {
                newPlaceholders[i] = retainedBefore[_placeholders[i]];
            }
        }
        return new BeanPropertyMap(newProps, newAliases, _locale, _caseInsensitive, false)
                ._assignPlaceholders(newPlaceholders, _placeholderNames);
    }

    // @since 3.4
    private BeanPropertyMap _assignPlaceholders(int[] positions, String[] names)
    {
        _placeholders = positions;
        _placeholderNames = names;
        if (positions == null) {
            _positionalProps = null;
            return this;
        }
        final int len = _propsInOrder.length;
        final SettableBeanProperty[] result = new SettableBeanProperty[len + positions.length];
        int placeholderIx = 0;
        int outIx = 0;
        for (int i = 0; i < len; ++i) {
            while ((placeholderIx < positions.length) && (positions[placeholderIx] <= i)) {
                ++placeholderIx;
                ++outIx;
            }
            result[outIx++] = _propsInOrder[i];
        }
        _positionalProps = result;
        return this;
    }

    /**
     * Aliases of {@code prop} to keep when filtering by name: a Creator property is not
     * found by an alias that is a name to ignore, the same as its Creator does not resolve
     * that name ([databind#6243]).
     */
    private static PropertyName[] _keptAliases(SettableBeanProperty prop, PropertyName[] aliases,
            Collection<String> toExclude, Collection<String> toInclude)
    {
        if ((aliases == null) || !prop.isCreatorProperty()) {
            return aliases;
        }
        PropertyName[] kept = Arrays.stream(aliases)
                .filter(alias -> !IgnorePropertiesUtil.shouldIgnore(alias.getSimpleName(),
                        toExclude, toInclude))
                .toArray(PropertyName[]::new);
        return (kept.length == 0) ? null : kept;
    }

    /**
     * Specialized method that can be used to replace an existing entry
     * (note: entry MUST exist; otherwise exception is thrown) with
     * specified replacement.
     */
    public void replace(SettableBeanProperty oldProp, SettableBeanProperty newProp)
    {
        for (int i = 0, end = _propsInOrder.length; i < end; ++i) {
            if (_propsInOrder[i] == oldProp) {
                _propsInOrder[i] = newProp;
                _replacePositional(oldProp, newProp, i);
                return;
            }
        }
        throw new NoSuchElementException("No entry '"+oldProp.getName()+"' found, can't replace");
    }

    // @since 3.4
    private void _replacePositional(SettableBeanProperty oldProp, SettableBeanProperty newProp,
            int fromIndex)
    {
        if (_positionalProps != null) {
            for (int i = fromIndex; i < _positionalProps.length; ++i) {
                if (_positionalProps[i] == oldProp) {
                    _positionalProps[i] = newProp;
                    return;
                }
            }
        }
    }

    /**
     * Specialized method for removing specified existing entry.
     * NOTE: entry MUST exist, otherwise an exception is thrown.
     */
    public void remove(SettableBeanProperty propToRm)
    {
        final String key = propToRm.getName();
        final int len = _propsInOrder.length;
        ArrayList<SettableBeanProperty> props = new ArrayList<>(len);
        // [databind#5884]: Must also update _aliasDefs to stay aligned with _propsInOrder
        ArrayList<PropertyName[]> aliases = (_aliasDefs != null)
                ? new ArrayList<PropertyName[]>(len) : null;
        int removedIx = -1;
        for (int i = 0; i < len; ++i) {
            if ((removedIx < 0) && _propsInOrder[i].getName().equals(key)) {
                removedIx = i;
                continue;
            }
            props.add(_propsInOrder[i]);
            if (aliases != null) {
                aliases.add(_aliasDefs[i]);
            }
        }
        if (removedIx < 0) {
            throw new NoSuchElementException("Internal error on `BeanPropertyMap.remove()`: no entry '"+propToRm.getName()+"' found, can't remove");
        }
        _propsInOrder = props.toArray(new SettableBeanProperty[0]);
        if (aliases != null) {
            _aliasDefs = aliases.toArray(new PropertyName[0][]);
        }
        if (_placeholders != null) {
            // copy since array may be shared with other instances
            final int[] positions = _placeholders.clone();
            for (int i = 0; i < positions.length; ++i) {
                if (positions[i] > removedIx) {
                    --positions[i];
                }
            }
            _assignPlaceholders(positions, _placeholderNames);
        }
    }

    /*
    /**********************************************************************
    /* Factory method(s) for helpers
    /**********************************************************************
     */

    public BeanPropertyMap initMatcher(TokenStreamFactory tsf)
    {
        List<Named> names;
        if (_aliasDefs == null) { // simple case, no aliases
            _propsWithAliases = _propsInOrder;
            names = Arrays.asList(_propsInOrder);
        } else {
            // must make an actual copy (not just array-backed) as we'll append entries:
            List<SettableBeanProperty> allProps = new ArrayList<>(Arrays.asList(_propsInOrder));
            names = new ArrayList<>(allProps);

            // map aliases
            for (int i = 0, end = _aliasDefs.length; i < end; ++i) {
                PropertyName[] aliases = _aliasDefs[i];
                if (aliases != null) {
                    SettableBeanProperty primary = _propsInOrder[i];
                    for (PropertyName alias : aliases) {
                        names.add(alias);
                        allProps.add(primary);
                    }
                }
            }
            _propsWithAliases = allProps.toArray(new SettableBeanProperty[0]);
        }
        // `true` -> yes, they are intern()ed alright
        if (_caseInsensitive) {
            _nameMatcher = tsf.constructCINameMatcher(names, true, _locale);
        } else {
            _nameMatcher = tsf.constructNameMatcher(names, true);
        }
        return this;
    }

    public PropertyNameMatcher getNameMatcher() { return _nameMatcher; }
    public SettableBeanProperty[] getNameMatcherProperties() { return _propsWithAliases; }

    /*
    /**********************************************************************
    /* Public API, simple accessors
    /**********************************************************************
     */

    public int size() { return _propsInOrder.length; }

    public boolean isCaseInsensitive() {
        return _caseInsensitive;
    }

    /**
     * Accessor for {@link Locale} used for case-insensitive matching of names
     * (if enabled).
     *
     * @since 3.4
     */
    public Locale getLocale() {
        return _locale;
    }

    public boolean hasAliases() {
        return _aliasDefs != null;
    }

    /**
     * Method for collecting all alias names defined for properties in this
     * map into given set.
     *
     * @since 3.1.3
     */
    public void collectAliasNames(Set<String> names) {
        if (_aliasDefs == null) {
            return;
        }
        for (PropertyName[] aliases : _aliasDefs) {
            if (aliases != null) {
                for (PropertyName alias : aliases) {
                    names.add(alias.getSimpleName());
                }
            }
        }
    }

    /**
     * Accessor for traversing over all contained properties.
     */
    @Override
    public Iterator<SettableBeanProperty> iterator() {
        return Arrays.asList(_propsInOrder).iterator();
    }

    /**
     * Method that will re-create initial insertion-ordering of
     * properties contained in this map. Note that if properties
     * have been removed, array may contain nulls; otherwise
     * it should be consecutive.
     */
    public SettableBeanProperty[] getPrimaryProperties() {
        return _propsInOrder;
    }

    /**
     * Method that returns properties contained in this map in order that
     * positional ("as-array") representation of POJO has: same as
     * {@link #getPrimaryProperties()} except with {@code null} at position of each
     * placeholder (see {@link #withPlaceholders}), for which value is to be skipped.
     *<p>
     * NOTE: like with {@link #getPrimaryProperties()}, array returned is not a copy:
     * caller may retain it, and entries get updated by {@link #replace}.
     *
     * @since 3.4
     */
    SettableBeanProperty[] getPositionalProperties() {
        return (_positionalProps == null) ? _propsInOrder : _positionalProps;
    }

    /*
    /**********************************************************************
    /* Public API, property definition lookup
    /**********************************************************************
     */

    public SettableBeanProperty findDefinition(int index)
    {
        for (SettableBeanProperty prop : _propsInOrder) {
            if ((prop != null) && (index == prop.getPropertyIndex())) {
                return prop;
            }
        }
        return null;
    }

    /**
     * NOTE: does NOT do case-insensitive matching -- only to be used during construction
     * and never during deserialization process -- nor alias expansion.
     */
    public SettableBeanProperty findDefinition(String key)
    {
        if (key == null) {
            throw new IllegalArgumentException("Cannot pass null property name");
        }
        for (SettableBeanProperty prop : _propsInOrder) {
            if (key.equals(prop.getName())) {
                return prop;
            }
        }
        return null;
    }

    /*
    /**********************************************************************
    /* Std method overrides
    /**********************************************************************
     */

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("Properties=[");
        int count = 0;

        Iterator<SettableBeanProperty> it = iterator();
        while (it.hasNext()) {
            SettableBeanProperty prop = it.next();
            if (count++ > 0) {
                sb.append(", ");
            }
            sb.append("%s(%s)".formatted(prop.getName(), prop.getType()));
        }
        sb.append(']');
        if (_aliasDefs != null) {
            sb.append("(aliases: %s)".formatted(_aliasDefs.length));
        }
        return sb.toString();
    }
}
