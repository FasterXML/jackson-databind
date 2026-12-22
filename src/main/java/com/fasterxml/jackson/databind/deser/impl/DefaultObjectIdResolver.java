package com.fasterxml.jackson.databind.deser.impl;

import com.fasterxml.jackson.annotation.ObjectIdGenerator.IdKey;
import com.fasterxml.jackson.annotation.ObjectIdResolver;
import com.fasterxml.jackson.annotation.SimpleObjectIdResolver;

/**
 * Replacement used by databind for the default {@link SimpleObjectIdResolver} (but not
 * for its sub-classes): works the same way but keeps bound items in {@link ObjectIdMap}.
 *
 * @since 2.21.11
 */
public class DefaultObjectIdResolver extends SimpleObjectIdResolver
{
    // NOTE: `_items` of super class is not used
    private final ObjectIdMap<Object> _boundItems = new ObjectIdMap<>();

    @Override
    public void bindItem(IdKey id, Object ob)
    {
        final Object old = _boundItems.get(id);
        if (old == null) {
            _boundItems.put(id, ob);
        } else if (old != ob) {
            // Conflict: let the standard implementation report it
            SimpleObjectIdResolver resolver = new SimpleObjectIdResolver();
            resolver.bindItem(id, old);
            resolver.bindItem(id, ob);
        }
    }

    @Override
    public Object resolveId(IdKey id) {
        return _boundItems.get(id);
    }

    @Override
    public boolean canUseFor(ObjectIdResolver resolverType) {
        final Class<?> cls = resolverType.getClass();
        return (cls == SimpleObjectIdResolver.class) || (cls == getClass());
    }

    @Override
    public ObjectIdResolver newForDeserialization(Object context) {
        return new DefaultObjectIdResolver();
    }
}
