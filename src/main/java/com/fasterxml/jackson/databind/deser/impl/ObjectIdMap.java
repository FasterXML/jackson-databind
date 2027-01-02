package com.fasterxml.jackson.databind.deser.impl;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.ObjectIdGenerator.IdKey;

/**
 * Simple mapping from {@link IdKey} to values, used for tracking Object Ids during
 * deserialization. Values are grouped by generator type and scope, and within these
 * keyed by the id itself.
 *<p>
 * Ids are used directly as keys, instead of using {@link IdKey}, to protect against
 * degenerate performance for content with (possibly maliciously crafted) ids that have
 * colliding hash codes. {@link HashMap} can only look up colliding keys efficiently
 * (<code>O(log n)</code> instead of <code>O(n)</code>) if they are {@link Comparable}:
 * most id types ({@link String}, {@link Long}, {@link java.util.UUID}) are, but
 * {@link IdKey} is not. So this should NOT be simplified into {@code Map<IdKey, V>}.
 *<p>
 * Note that custom {@link com.fasterxml.jackson.annotation.ObjectIdResolver}s,
 * including sub-classes of
 * {@link com.fasterxml.jackson.annotation.SimpleObjectIdResolver}, use their own
 * storage and do not get this protection.
 *
 * @since 2.21.11
 */
public final class ObjectIdMap<V>
{
    // Outer key is an `IdKey` with fixed id: only type and scope matter
    private final Map<IdKey, Map<Object, V>> _byTypeAndScope = new HashMap<>();

    // Most recently used group: successive ids usually have same type and scope
    private IdKey _lastTypeAndScope;
    private Map<Object, V> _lastValues;

    public V get(IdKey key) {
        return _valuesFor(key).get(key.key);
    }

    public void put(IdKey key, V value) {
        _valuesFor(key).put(key.key, value);
    }

    public V putIfAbsent(IdKey key, V value) {
        return _valuesFor(key).putIfAbsent(key.key, value);
    }

    private Map<Object, V> _valuesFor(IdKey key) {
        final IdKey last = _lastTypeAndScope;
        if ((last == null) || (last.type != key.type) || (last.scope != key.scope)) {
            _lastTypeAndScope = _typeAndScope(key);
            _lastValues = _byTypeAndScope.computeIfAbsent(_lastTypeAndScope, k -> new HashMap<>());
        }
        return _lastValues;
    }

    private static IdKey _typeAndScope(IdKey key) {
        return new IdKey(key.type, key.scope, "");
    }
}
