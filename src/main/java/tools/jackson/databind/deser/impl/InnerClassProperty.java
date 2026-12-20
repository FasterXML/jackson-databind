package tools.jackson.databind.deser.impl;

import java.lang.reflect.Constructor;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.bean.BeanAsArrayDeserializer;
import tools.jackson.databind.introspect.*;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.ClassUtil;

/**
 * This sub-class is used to handle special case of value being a
 * non-static inner class. If so, we will have to use a special
 * alternative for default constructor; but otherwise can delegate
 * to regular implementation.
 */
public final class InnerClassProperty
    extends SettableBeanProperty.Delegating
{
    /**
     * Constructor used when deserializing this property.
     * Transient since there is no need to persist; only needed during
     * construction of objects.
     */
    final protected transient Constructor<?> _creator;

    /**
     * Serializable version of single-arg constructor we use for value instantiation.
     */
    protected AnnotatedConstructor _annotated;

    public InnerClassProperty(SettableBeanProperty delegate,
            Constructor<?> ctor)
    {
        super(delegate);
        _creator = ctor;
    }

    /**
     * Constructor used with JDK Serialization; needed to handle transient
     * Constructor, wrap/unwrap in/out-of Annotated variant.
     */
    protected InnerClassProperty(SettableBeanProperty src, AnnotatedConstructor ann)
    {
        super(src);
        _annotated = ann;
        _creator = (_annotated == null) ? null : _annotated.getAnnotated();
        if (_creator == null) {
            throw new IllegalArgumentException("Missing constructor (broken JDK (de)serialization?)");
        }
    }

    @Override
    protected SettableBeanProperty withDelegate(SettableBeanProperty d) {
        if (d == this.delegate) {
            return this;
        }
        return new InnerClassProperty(d, _creator);
    }

    /*
    /**********************************************************
    /* Deserialization methods
    /**********************************************************
     */

    @Override
    public void deserializeAndSet(JsonParser p, DeserializationContext ctxt, Object bean)
        throws JacksonException
    {
        JsonToken t = p.currentToken();
        Object value;
        if (t == JsonToken.VALUE_NULL) {
            value = _valueDeserializer.getNullValue(ctxt);
        } else if (_valueTypeDeserializer != null) {
            value = _valueDeserializer.deserializeWithType(p, ctxt, _valueTypeDeserializer);
        } else if ((t != JsonToken.START_OBJECT)
                && !(_valueDeserializer instanceof BeanAsArrayDeserializer)
                && !_isEmptyStringAsEmpty(p, ctxt)) {
            // [databind#6543]: "updating" deserialization below only handles JSON Objects
            // (silently leaving other tokens unconsumed), except for "as-array" variant:
            // for anything else use regular deserialization, for usual coercion
            // and/or failure reporting
            value = _valueDeserializer.deserialize(p, ctxt);
        } else  { // the usual case
            try {
                value = _creator.newInstance(bean);
            } catch (Exception e) {
                ClassUtil.unwrapAndThrowAsIAE(e, "Failed to instantiate class %s, problem: %s".formatted(
                        _creator.getDeclaringClass().getName(), e.getMessage()));
                value = null;
            }
            _valueDeserializer.deserialize(p, ctxt, value);
        }
        set(ctxt, bean, value);
    }

    /**
     * Helper method for checking whether current token is an empty (or blank)
     * String to be coerced into "empty" value: if so, must construct instance
     * with enclosing bean, as value deserializer cannot do that.
     *
     * @since 3.1.10
     */
    private boolean _isEmptyStringAsEmpty(JsonParser p, DeserializationContext ctxt)
        throws JacksonException
    {
        if (!p.hasToken(JsonToken.VALUE_STRING)) {
            return false;
        }
        final String text = p.getString();
        // only empty or blank (all-whitespace, same as `StdDeserializer._isBlank()`)
        if ((text == null) || !text.trim().isEmpty()) {
            return false;
        }
        final LogicalType logicalType = _valueDeserializer.logicalType();
        final Class<?> rawType = getType().getRawClass();
        final CoercionAction act = text.isEmpty()
                ? ctxt.findCoercionAction(logicalType, rawType, CoercionInputShape.EmptyString)
                : ctxt.findCoercionFromBlankString(logicalType, rawType, CoercionAction.Fail);
        return act == CoercionAction.AsEmpty;
    }

    @Override
    public Object deserializeSetAndReturn(JsonParser p, DeserializationContext ctxt, Object instance)
        throws JacksonException
    {
        return setAndReturn(ctxt, instance, deserialize(p, ctxt));
    }

// these are fine with defaults
//    public final void set(DeserializationContext ctxt, Object instance, Object value) { }
//    public Object setAndReturn(DeserializationContext ctxt, Object instance, Object value) { }
}
