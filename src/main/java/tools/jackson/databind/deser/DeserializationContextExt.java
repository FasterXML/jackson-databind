package tools.jackson.databind.deser;

import java.util.*;

import com.fasterxml.jackson.annotation.ObjectIdGenerator;
import com.fasterxml.jackson.annotation.ObjectIdGenerator.IdKey;
import com.fasterxml.jackson.annotation.ObjectIdResolver;
import com.fasterxml.jackson.annotation.SimpleObjectIdResolver;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.HandlerInstantiator;
import tools.jackson.databind.deser.ReadableObjectId.Referring;
import tools.jackson.databind.deser.impl.DefaultObjectIdResolver;
import tools.jackson.databind.deser.impl.ObjectIdMap;
import tools.jackson.databind.introspect.Annotated;
import tools.jackson.databind.util.ClassUtil;

/**
 * Complete {@link DeserializationContext} implementation that adds
 * extended API for {@link ObjectMapper} (and {@link ObjectReader})
 * to call, as well as implements certain parts that base class
 * has left abstract.
 */
public abstract class DeserializationContextExt
    extends DeserializationContext
{
    /**
     * @deprecated Since 3.1.11 not used, always {@code null}: only retained for
     *   binary compatibility.
     */
    @Deprecated
    protected transient LinkedHashMap<ObjectIdGenerator.IdKey, ReadableObjectId> _objectIds;

    /**
     * Object Ids seen so far, for lookups.
     *
     * @since 3.1.11
     */
    private transient ObjectIdMap<ReadableObjectId> _objectIdMap;

    /**
     * Same entries as in {@link #_objectIdMap}, in the order encountered.
     *
     * @since 3.1.11
     */
    private transient List<ReadableObjectId> _objectIdList;

    private List<ObjectIdResolver> _objectIdResolvers;

    /**
     * Identity-based set tracking container objects (typically builders) that have
     * unresolved forward Object Id references registered against them.
     * Populated by {@link #addPendingForwardRef} and checked by
     * {@link #hasPendingForwardRefsFor} in O(1) time, avoiding costly scans.
     *
     * @since 3.2
     */
    private Set<Object> _buildersWithForwardRefs;

    /**
     * Lookup from items bound to Object Ids that may later be rebound (Builders,
     * delegates) to their Object Id entries: lets {@link #updateObjectId} find the
     * entry directly, as scanning all Object Ids would make reading N such values
     * take O(N^2) time.
     */
    private transient IdentityHashMap<Object, ReadableObjectId> _rebindableItems;

    /**
     * Constructor that will pass specified deserializer factory and
     * cache: cache may be null (in which case default implementation
     * will be used), factory cannot be null
     */
    protected DeserializationContextExt(TokenStreamFactory tsf,
            DeserializerFactory deserializerFactory, DeserializerCache cache,
            DeserializationConfig config, FormatSchema schema,
            InjectableValues values) {
        super(tsf, deserializerFactory, cache,
                config, schema, values);
    }

    public DeserializationContextExt assignParser(JsonParser p) {
        _parser = p;
        _readCapabilities = p.streamReadCapabilities();
        return this;
    }

    public JsonParser assignAndReturnParser(JsonParser p) {
        _parser = p;
        _readCapabilities = p.streamReadCapabilities();
        return p;
    }

    /*
    /**********************************************************************
    /* Abstract methods impls, Object Id
    /**********************************************************************
     */

    @Override
    public ReadableObjectId findObjectId(Object id, ObjectIdGenerator<?> gen, ObjectIdResolver resolverType)
    {
        // 02-Apr-2015, tatu: As per [databind#742] should allow 'null', similar to how
        //   missing id already works.
        if (id == null) {
            return null;
        }

        final ObjectIdGenerator.IdKey key = gen.key(id);

        if (_objectIdMap == null) {
            _objectIdMap = new ObjectIdMap<>();
            _objectIdList = new ArrayList<>();
        } else {
            ReadableObjectId entry = _objectIdMap.get(key);
            if (entry != null) {
                return entry;
            }
        }

        // Not seen yet, must create entry and configure resolver.
        ObjectIdResolver resolver = null;

        if (_objectIdResolvers == null) {
            _objectIdResolvers = new ArrayList<ObjectIdResolver>(8);
        } else {
            for (ObjectIdResolver res : _objectIdResolvers) {
                if (res.canUseFor(resolverType)) {
                    resolver = res;
                    break;
                }
            }
        }

        if (resolver == null) {
            resolver = resolverType.newForDeserialization(this);
            // Use databind's own variant of the default resolver (but leave custom
            // resolvers, including sub-classes, as they are)
            if (resolver.getClass() == SimpleObjectIdResolver.class) {
                resolver = new DefaultObjectIdResolver();
            }
            _objectIdResolvers.add(resolver);
        }

        ReadableObjectId entry = createReadableObjectId(key);
        entry.setResolver(resolver);
        _objectIdMap.put(key, entry);
        _objectIdList.add(entry);
        return entry;
    }

    /**
     * Overridable factory method to create a new instance of ReadableObjectId or its
     * subclass. It is meant to be overridden when custom ReadableObjectId is
     * needed for {@link #tryToResolveUnresolvedObjectId}.
     * Default implementation simply constructs default {@link ReadableObjectId} with
     * given <code>key</code>.
     *
     * @param key The key to associate with the new ReadableObjectId
     * @return New ReadableObjectId instance
     */
    protected ReadableObjectId createReadableObjectId(IdKey key) {
        return new ReadableObjectId(key);
    }

    // @since 3.2
    @Override
    public void updateObjectId(Object delegate, Object newItem) throws JacksonException
    {
        if (_rebindableItems != null) {
            ReadableObjectId roid = _rebindableItems.remove(delegate);
            if ((roid != null) && roid.tryReplaceBoundItem(delegate, newItem)) {
                roid.notifyReferringsOfRebind(delegate, newItem);
                return;
            }
        }
        // Not registered as rebindable (should be rare): need to scan all Object Ids
        if (_objectIds != null) {
            for (ReadableObjectId roid : _objectIds.values()) {
                if (roid.tryReplaceBoundItem(delegate, newItem)) {
                    // [databind#5909]: forward refs already resolved to the
                    // delegate (e.g. Builder) need to be swapped to newItem too.
                    roid.notifyReferringsOfRebind(delegate, newItem);
                    return;
                }
            }
        }
        // If we get here, no ObjectId entry was bound to the delegate. This indicates
        // a problem: caller expected to rebind Object Id from delegate/builder to the
        // final object, but no matching entry was found.
        reportBadDefinition(constructType(newItem.getClass()), String.format(
                "Failed to update Object Id: no ObjectId entry found bound to delegate of type `%s`"
                + " (target type `%s`)",
                ClassUtil.classNameOf(delegate), ClassUtil.classNameOf(newItem)));
    }

    /**
     * Method called by {@link ReadableObjectId#bindItem} to register an item that may
     * later be rebound by {@link #updateObjectId}.
     *
     * @since 3.2.3
     */
    void registerRebindableItem(Object item, ReadableObjectId roid) {
        if (_rebindableItems == null) {
            _rebindableItems = new IdentityHashMap<>();
        }
        // Should there be multiple entries bound to the same item, keep the first one
        _rebindableItems.putIfAbsent(item, roid);
    }

    // @since 3.2
    @Override
    public void addPendingForwardRef(Object container) {
        if (_buildersWithForwardRefs == null) {
            _buildersWithForwardRefs = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        _buildersWithForwardRefs.add(container);
    }

    // @since 3.2
    @Override
    public void removePendingForwardRef(Object container) {
        if (_buildersWithForwardRefs != null) {
            _buildersWithForwardRefs.remove(container);
        }
    }

    // @since 3.2
    @Override
    public boolean hasPendingForwardRefsFor(Object builder) {
        return (_buildersWithForwardRefs != null) && _buildersWithForwardRefs.contains(builder);
    }

    @Override
    public void checkUnresolvedObjectId() throws UnresolvedForwardReference
    {
        if (_objectIdList == null) {
            return;
        }
        // 29-Dec-2014, tatu: As per [databind#299], may also just let unresolved refs be...
        if (!isEnabled(DeserializationFeature.FAIL_ON_UNRESOLVED_OBJECT_IDS)) {
            return;
        }
        UnresolvedForwardReference exception = null;
        for (ReadableObjectId roid : _objectIdList) {
            if (!roid.hasReferringProperties()) {
                continue;
            }
            // as per [databind#675], allow resolution at this point
            if (tryToResolveUnresolvedObjectId(roid)) {
                continue;
            }
            if (exception == null) {
                exception = new UnresolvedForwardReference(getParser(),
                        "Unresolved forward references: ")
                        .withStackTrace();
            }
            Object key = roid.getKey().key;
            for (Iterator<Referring> iterator = roid.referringProperties(); iterator.hasNext(); ) {
                Referring referring = iterator.next();
                exception.addUnresolvedId(key, referring.getBeanType(), referring.getLocation());
            }
        }
        if (exception != null) {
            throw exception;
        }
    }

    /**
     * Overridable helper method called to try to resolve otherwise unresolvable {@link ReadableObjectId};
     * and if this succeeds, return <code>true</code> to indicate problem has been resolved in
     * some way, so that caller can avoid reporting it as an error.
     *<p>
     * Default implementation simply calls {@link ReadableObjectId#tryToResolveUnresolved} and
     * returns whatever it returns.
     */
    protected boolean tryToResolveUnresolvedObjectId(ReadableObjectId roid)
    {
        return roid.tryToResolveUnresolved(this);
    }

    /*
    /**********************************************************************
    /* Abstract methods impls, other factory methods
    /**********************************************************************
     */

    @SuppressWarnings("unchecked")
    @Override
    public ValueDeserializer<Object> deserializerInstance(Annotated ann, Object deserDef)
    {
        if (deserDef == null) {
            return null;
        }
        ValueDeserializer<?> deser;

        if (deserDef instanceof ValueDeserializer valueDeserializer) {
            deser = valueDeserializer;
        } else {
            // Alas, there's no way to force return type of "either class
            // X or Y" -- need to throw an exception after the fact
            if (!(deserDef instanceof Class)) {
                throw new IllegalStateException("AnnotationIntrospector returned deserializer definition of type "
                        +deserDef.getClass().getName()
                        +"; expected type `ValueDeserializer` or `Class<ValueDeserializer>` instead");
            }
            Class<?> deserClass = (Class<?>)deserDef;
            // there are some known "no class" markers to consider too:
            if (deserClass == ValueDeserializer.None.class || ClassUtil.isBogusClass(deserClass)) {
                return null;
            }
            if (!ValueDeserializer.class.isAssignableFrom(deserClass)) {
                throw new IllegalStateException("AnnotationIntrospector returned `Class<"+deserClass.getName()+">`; expected `Class<ValueDeserializer>`");
            }
            HandlerInstantiator hi = _config.getHandlerInstantiator();
            deser = (hi == null) ? null : hi.deserializerInstance(_config, ann, deserClass);
            if (deser == null) {
                deser = (ValueDeserializer<?>) ClassUtil.createInstance(deserClass,
                        _config.canOverrideAccessModifiers());
            }
        }
        // First: need to resolve
        deser.resolve(this);
        return (ValueDeserializer<Object>) deser;
    }

    @Override
    public final KeyDeserializer keyDeserializerInstance(Annotated ann, Object deserDef)
    {
        if (deserDef == null) {
            return null;
        }

        KeyDeserializer deser;

        if (deserDef instanceof KeyDeserializer keyDeserializer) {
            deser = keyDeserializer;
        } else {
            if (!(deserDef instanceof Class)) {
                throw new IllegalStateException("AnnotationIntrospector returned key deserializer definition of type "
                        +deserDef.getClass().getName()
                        +"; expected type KeyDeserializer or Class<KeyDeserializer> instead");
            }
            Class<?> deserClass = (Class<?>)deserDef;
            // there are some known "no class" markers to consider too:
            if (deserClass == KeyDeserializer.None.class || ClassUtil.isBogusClass(deserClass)) {
                return null;
            }
            if (!KeyDeserializer.class.isAssignableFrom(deserClass)) {
                throw new IllegalStateException("AnnotationIntrospector returned Class "+deserClass.getName()
                        +"; expected Class<KeyDeserializer>");
            }
            HandlerInstantiator hi = _config.getHandlerInstantiator();
            deser = (hi == null) ? null : hi.keyDeserializerInstance(_config, ann, deserClass);
            if (deser == null) {
                deser = (KeyDeserializer) ClassUtil.createInstance(deserClass,
                        _config.canOverrideAccessModifiers());
            }
        }
        // First: need to resolve
        deser.resolve(this);
        return deser;
    }

    /*
    /**********************************************************************
    /* Extended API, read methods
    /**********************************************************************
     */

    public Object readRootValue(JsonParser p, JavaType valueType,
            ValueDeserializer<Object> deser, Object valueToUpdate)
        throws JacksonException
    {
        if (_config.useRootWrapping()) {
            return _unwrapAndDeserialize(p, valueType, deser, valueToUpdate);
        }
        if (valueToUpdate == null) {
            return deser.deserialize(p, this);
        }
        return deser.deserialize(p, this, valueToUpdate);
    }

    protected Object _unwrapAndDeserialize(JsonParser p,
            JavaType rootType, ValueDeserializer<Object> deser,
            Object valueToUpdate)
        throws JacksonException
    {
        PropertyName expRootName = findRootName(rootType);
        // 12-Jun-2015, tatu: Should try to support namespaces etc but...
        String expSimpleName = expRootName.getSimpleName();
        if (p.currentToken() != JsonToken.START_OBJECT) {
            reportWrongTokenException(rootType, JsonToken.START_OBJECT,
                    "Current token not `JsonToken.START_OBJECT` (needed to unwrap root name %s), but %s",
                    ClassUtil.name(expSimpleName), p.currentToken());
        }
        if (p.nextToken() != JsonToken.PROPERTY_NAME) {
            reportWrongTokenException(rootType, JsonToken.PROPERTY_NAME,
                    "Current token not `JsonToken.PROPERTY_NAME` (to contain expected root name %s), but %s",
                    ClassUtil.name(expSimpleName), p.currentToken());
        }
        String actualName = p.currentName();
        if (!expSimpleName.equals(actualName)) {
            reportPropertyInputMismatch(rootType, actualName,
"Root name (%s) does not match expected (%s) for type %s",
ClassUtil.name(actualName), ClassUtil.name(expSimpleName), ClassUtil.getTypeDescription(rootType));
        }
        // ok, then move to value itself....
        p.nextToken();
        final Object result;
        if (valueToUpdate == null) {
            result = deser.deserialize(p, this);
        } else {
            result = deser.deserialize(p, this, valueToUpdate);
        }
        // and last, verify that we now get matching END_OBJECT
        if (p.nextToken() != JsonToken.END_OBJECT) {
            reportWrongTokenException(rootType, JsonToken.END_OBJECT,
"Current token not `JsonToken.END_OBJECT` (to match wrapper object with root name %s), but %s",
ClassUtil.name(expSimpleName), p.currentToken());
        }
        return result;
    }

    /*
    /**********************************************************************
    /* And then the concrete implementation class
    /**********************************************************************
     */

    /**
     * Actual full concrete implementation
     */
    public final static class Impl extends DeserializationContextExt
    {
        public Impl(TokenStreamFactory tsf,
                DeserializerFactory deserializerFactory, DeserializerCache cache,
                DeserializationConfig config, FormatSchema schema,
                InjectableValues values) {
            super(tsf, deserializerFactory, cache,
                    config, schema, values);
        }
    }
}
