package com.fasterxml.jackson.databind.deser.std;

import java.io.IOException;
import java.util.*;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.NullValueProvider;
import com.fasterxml.jackson.databind.deser.impl.NullsConstantProvider;
import com.fasterxml.jackson.databind.jsontype.TypeDeserializer;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.databind.util.AccessPattern;

/**
 * Standard deserializer for {@link EnumSet}s.
 * <p>
 * Note: casting within this class is all messed up -- just could not figure out a way
 * to properly deal with recursive definition of "EnumSet&lt;K extends Enum&lt;K&gt;, V&gt;
 */
@SuppressWarnings("rawtypes")
public class EnumSetDeserializer
    extends StdDeserializer<EnumSet<?>>
    implements ContextualDeserializer
{
    private static final long serialVersionUID = 2L; // since 2.17

    protected final JavaType _enumType;

    protected JsonDeserializer<Enum<?>> _enumDeserializer;

    /**
     * Handler we need for dealing with nulls.
     *
     * @since 2.10.1
     */
    protected final NullValueProvider _nullProvider;

    /**
     * Marker flag set if the <code>_nullProvider</code> indicates that all null
     * content values should be skipped (instead of being possibly converted).
     *
     * @since 2.10.1
     */
    protected final boolean _skipNullValues;

    /**
     * Specific override for this instance (from proper, or global per-type overrides)
     * to indicate whether single value may be taken to mean an unwrapped one-element array
     * or not. If null, left to global defaults.
     *
     * @since 2.7
     */
    protected final Boolean _unwrapSingle;

    /**
     * Specific override for this instance (from property annotations, or per-type
     * defaults) of {@link DeserializationFeature#FAIL_ON_DUPLICATE_SET_ELEMENTS}.
     * If null, left to global defaults.
     *
     * @since 2.24
     */
    protected final Boolean _failOnDuplicates;

    /*
    /**********************************************************
    /* Life-cycle
    /**********************************************************
     */

    /**
     * Main constructor for the deserializer.
     *<p>
     * NOTE: was temporarily deprecated in 2.17 - 2.18, restored in 2.19
     */
    @SuppressWarnings("unchecked" )
    public EnumSetDeserializer(JavaType enumType, JsonDeserializer<?> deser)
    {
        super(EnumSet.class);
        _enumType = enumType;
        // sanity check
        if (!enumType.isEnumType()) {
            throw new IllegalArgumentException("Type "+enumType+" not Java Enum type");
        }
        _enumDeserializer = (JsonDeserializer<Enum<?>>) deser;
        _unwrapSingle = null;
        _failOnDuplicates = null;
        _nullProvider = null;
        _skipNullValues = false;
    }

    /**
     * @deprecated Since 2.19 (was added in 2.17)
     */
    @Deprecated
    public EnumSetDeserializer(JavaType enumType, JsonDeserializer<?> deser,
            TypeDeserializer valueTypeDeser)
    {
        this(enumType, deser);
    }

    /**
     * @since 2.10.1
     */
    protected EnumSetDeserializer(EnumSetDeserializer base,
            JsonDeserializer<?> deser, NullValueProvider nuller, Boolean unwrapSingle) {
        this(base, deser, nuller, unwrapSingle, base._failOnDuplicates);
    }

    /**
     * @since 2.24
     */
    @SuppressWarnings("unchecked" )
    protected EnumSetDeserializer(EnumSetDeserializer base,
            JsonDeserializer<?> deser, NullValueProvider nuller, Boolean unwrapSingle,
            Boolean failOnDuplicates) {
        super(base);
        _enumType = base._enumType;
        _enumDeserializer = (JsonDeserializer<Enum<?>>) deser;
        _nullProvider = nuller;
        _skipNullValues = NullsConstantProvider.isSkipper(nuller);
        _unwrapSingle = unwrapSingle;
        _failOnDuplicates = failOnDuplicates;
    }

    public EnumSetDeserializer withDeserializer(JsonDeserializer<?> deser) {
        if (_enumDeserializer == deser) {
            return this;
        }
        return new EnumSetDeserializer(this, deser, _nullProvider, _unwrapSingle);
    }

    /**
     * @since 2.19
     *
     * @deprecated Since 2.24 use (and override) overload that also takes {@code failOnDuplicates}
     */
    @Deprecated
    public EnumSetDeserializer withResolved(JsonDeserializer<?> deser,
            NullValueProvider nuller, Boolean unwrapSingle) {
        if ((Objects.equals(_unwrapSingle, unwrapSingle))
                && (_enumDeserializer == deser)
                && (_nullProvider == deser)) {
            return this;
        }
        return new EnumSetDeserializer(this, deser, nuller, unwrapSingle);
    }

    /**
     * Variant that includes override for duplicate element handling: sub-classes
     * need to override this method to support it (if not, the other
     * {@code withResolved()} method is called and the override is ignored).
     *
     * @since 2.24
     */
    public EnumSetDeserializer withResolved(JsonDeserializer<?> deser,
            NullValueProvider nuller, Boolean unwrapSingle, Boolean failOnDuplicates)
    {
        if (getClass() != EnumSetDeserializer.class) {
            return withResolved(deser, nuller, unwrapSingle);
        }
        return new EnumSetDeserializer(this, deser, nuller, unwrapSingle, failOnDuplicates);
    }

    /*
    /**********************************************************
    /* Basic metadata
    /**********************************************************
     */

    /**
     * Because of costs associated with constructing Enum resolvers,
     * let's cache instances by default.
     */
    @Override
    public boolean isCachable() {
        // One caveat: content deserializer should prevent caching
        return _enumType.getValueHandler() == null;
    }

    @Override // since 2.12
    public LogicalType logicalType() {
        return LogicalType.Collection;
    }

    @Override // since 2.9
    public Boolean supportsUpdate(DeserializationConfig config) {
        return Boolean.TRUE;
    }

    @Override // since 2.10.1
    public Object getEmptyValue(DeserializationContext ctxt) throws JsonMappingException {
        return constructSet();
    }

    @Override // since 2.10.1
    public AccessPattern getEmptyAccessPattern() {
        return AccessPattern.DYNAMIC;
    }

    /*
    /**********************************************************
    /* Contextualization
    /**********************************************************
     */

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt,
            BeanProperty property) throws JsonMappingException
    {
        // 07-May-2020, tatu: Is the argument `EnumSet.class` correct here?
        //    In a way seems like it should rather refer to value class... ?
        //    (as it's individual value of element type, not Container)...
        final JsonFormat.Value format = findFormatOverrides(ctxt, property, EnumSet.class);
        final Boolean unwrapSingle = (format == null) ? null
                : format.getFeature(JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
        final Boolean failOnDuplicates = (format == null) ? null
                : format.getFeature(JsonFormat.Feature.FAIL_ON_DUPLICATE_SET_ELEMENTS);
        JsonDeserializer<?> deser = _enumDeserializer;
        // [databind#5870]: May have a content converter
        deser = findConvertingContentDeserializer(ctxt, property, deser);
        if (deser == null) {
            deser = ctxt.findContextualValueDeserializer(_enumType, property);
        } else { // if directly assigned, probably not yet contextual, so:
            deser = ctxt.handleSecondaryContextualization(deser, property, _enumType);
        }
        return withResolved(deser,
                findContentNullProvider(ctxt, property, deser), unwrapSingle, failOnDuplicates);
    }

    /*
    /**********************************************************
    /* JsonDeserializer API
    /**********************************************************
     */

    @Override
    public EnumSet<?> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException
    {
        EnumSet result = constructSet();
        // Ok: must point to START_ARRAY (or equivalent)
        if (!p.isExpectedStartArrayToken()) {
            return handleNonArray(p, ctxt, result);
        }
        return _deserialize(p, ctxt, result);
    }

    @Override
    public EnumSet<?> deserialize(JsonParser p, DeserializationContext ctxt,
            EnumSet<?> result) throws IOException
    {
        // Ok: must point to START_ARRAY (or equivalent)
        if (!p.isExpectedStartArrayToken()) {
            return handleNonArray(p, ctxt, result);
        }
        return _deserialize(p, ctxt, result);
    }

    @SuppressWarnings("unchecked")
    protected final EnumSet<?> _deserialize(JsonParser p, DeserializationContext ctxt,
            EnumSet result) throws IOException
    {
        final boolean failOnDuplicate = CollectionDeserializer._failOnDuplicateSetElements(ctxt, result,
                _failOnDuplicates);
        int index = 0;
        try {
            JsonToken t;
            for (; (t = p.nextToken()) != JsonToken.END_ARRAY; ++index) {
                // What to do with nulls? Fail or ignore? Fail, for now (note: would fail if we
                // passed it to EnumDeserializer, too, but in general nulls should never be passed
                // to non-container deserializers)
                Enum<?> value;
                if ((t == JsonToken.VALUE_NULL)
                        // [databind#5203]: Custom deserializer may return null for non-null token
                        || (value = _enumDeserializer.deserialize(p, ctxt)) == null) {
                    value = (Enum<?>) _nullProvider.getNullValue(ctxt);
                    if (value == null) {
                        if (_skipNullValues) {
                            continue;
                        }
                        // EnumSet does not accept nulls, so we need to report an error
                        // 05-Nov-2025, tatu: In case of no explicit Nulls handling; with 2.x,
                        //   let's just skip for backward compatibility; for 3.x, FAIL
                        /*
                        ctxt.handleUnexpectedToken(_enumType, JsonToken.VALUE_NULL, p,
                                "`EnumSet` of type %s does not accept `null` values",
                                ClassUtil.getTypeDescription(_enumType));
                                */
                        continue;
                    }
                }
                if (!result.add(value) && failOnDuplicate) {
                    throw CollectionDeserializer._duplicateSetElement(p, result, index);
                }
            }
        } catch (Exception e) {
            throw JsonMappingException.wrapWithPath(e, result,
                    failOnDuplicate ? index : result.size());
        }
        return result;
    }

    @Override
    public Object deserializeWithType(JsonParser p, DeserializationContext ctxt,
            TypeDeserializer typeDeserializer)
        throws IOException
    {
        return typeDeserializer.deserializeTypedFromArray(p, ctxt);
    }

    @SuppressWarnings("unchecked")
    private EnumSet constructSet()
    {
        return EnumSet.noneOf((Class<Enum>) _enumType.getRawClass());
    }

    @SuppressWarnings("unchecked")
    protected EnumSet<?> handleNonArray(JsonParser p, DeserializationContext ctxt,
            EnumSet result)
        throws IOException
    {
        boolean canWrap = _canWrapSingle(ctxt, _unwrapSingle);

        if (!canWrap) {
            return (EnumSet<?>) ctxt.handleUnexpectedToken(EnumSet.class, p);
        }
        // First: since `null`s not allowed, slightly simpler...
        if (p.hasToken(JsonToken.VALUE_NULL)) {
            return (EnumSet<?>) ctxt.handleUnexpectedToken(_enumType, p);
        }
        final boolean failOnDuplicate = CollectionDeserializer._failOnDuplicateSetElements(ctxt, result,
                _failOnDuplicates);
        try {
            Enum<?> value = _enumDeserializer.deserialize(p, ctxt);
            if (value != null) {
                if (!result.add(value) && failOnDuplicate) {
                    throw CollectionDeserializer._duplicateSetElement(p, result, 0);
                }
            }
        } catch (Exception e) {
            throw JsonMappingException.wrapWithPath(e, result,
                    failOnDuplicate ? 0 : result.size());
        }
        return result;
    }
}
