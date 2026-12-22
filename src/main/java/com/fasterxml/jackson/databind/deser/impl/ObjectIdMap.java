package com.fasterxml.jackson.databind.deser.impl;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.ObjectIdGenerator.IdKey;

/**
 * Simple mapping from {@link IdKey} to values, used for tracking Object Ids during
 * deserialization. Values are grouped by generator type and scope, and within these
 * keyed by the id itself.
 *
 * @since 2.21.11
 */
public final class ObjectIdMap<V>
{
    // Outer key is an `IdKey` with fixed id: only type and scope matter
    private final Map<IdKey, Map<Object, V>> _byTypeAndScope = new HashMap<>();

    public V get(IdKey key) {
        Map<Object, V> values = _byTypeAndScope.get(_typeAndScope(key));
        return (values == null) ? null : values.get(key.key);
    }

    public void put(IdKey key, V value) {
        _byTypeAndScope.computeIfAbsent(_typeAndScope(key), k -> new HashMap<>())
            .put(key.key, value);
    }

    private static IdKey _typeAndScope(IdKey key) {
        return new IdKey(key.type, key.scope, "");
    }
}
