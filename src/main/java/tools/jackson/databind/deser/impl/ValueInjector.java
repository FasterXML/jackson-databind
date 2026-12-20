package tools.jackson.databind.deser.impl;

import java.io.Serial;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.*;
import tools.jackson.databind.introspect.AnnotatedMember;

/**
 * Class that encapsulates details of value injection that occurs before
 * deserialization of a POJO. Details include information needed to find
 * injectable value (logical id) as well as method used for assigning
 * value (setter or field)
 */
public class ValueInjector
    extends BeanProperty.Std
{
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Identifier used for looking up value to inject
     */
    protected final Object _valueId;

    /**
     * Flag used for configuring the behavior when the value to inject is not found.
     */
    protected final Boolean _optional;

    /**
     * Flag used for configuring the behavior when the input value should be preferred
     * over the value to inject.
     */
    protected final Boolean _useInput;

    public ValueInjector(PropertyName propName, JavaType type,
            AnnotatedMember mutator, Object valueId, Boolean optional, Boolean useInput)
    {
        super(propName, type, null, mutator, PropertyMetadata.STD_OPTIONAL);
        _valueId = valueId;
        _optional = optional;
        _useInput = useInput;
    }

    public Object findValue(DeserializationContext context, Object beanInstance)
        throws JacksonException
    {
        return context.findInjectableValue(_valueId, this, beanInstance, _optional, _useInput);
    }

    public void inject(DeserializationContext context, Object beanInstance)
        throws JacksonException
    {
        inject(context, beanInstance, false);
    }

    /**
     * @param beforeInput Whether injection is done before any of values from input
     *    are assigned ({@code true}) or not (or not known): if so, with {@code useInput}
     *    of {@code TRUE} value can be injected, to be overwritten by value from input,
     *    if any. If not, injection is skipped in that case, to avoid overwriting
     *    value from input.
     *
     * @since 3.4
     */
    public void inject(DeserializationContext context, Object beanInstance,
            boolean beforeInput)
        throws JacksonException
    {
        final Object value = findValue(context, beanInstance);

        if (value == null) {
            if (Boolean.FALSE.equals(_optional)) {
                throw context.missingInjectableValueException(
                        "No injectable value with id '%s' found (for property '%s')".formatted(
                                _valueId, getName()),
                        _valueId, null, beanInstance);
            }
        } else if (beforeInput || !Boolean.TRUE.equals(_useInput)) {
            _member.setValue(beanInstance, value);
        }
    }
}
