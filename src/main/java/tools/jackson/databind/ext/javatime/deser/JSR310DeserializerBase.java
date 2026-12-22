/*
 * Copyright 2013 FasterXML.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may
 * not use this file except in compliance with the License. You may obtain
 * a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the license for the specific language governing permissions and
 * limitations under the license.
 */

package tools.jackson.databind.ext.javatime.deser;

import java.time.DateTimeException;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.io.NumberInput;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.jsontype.TypeDeserializer;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.util.NumberUtil;

/**
 * Base class that indicates that all JSR310 datatypes are deserialized from scalar JSON types.
 *
 * @author Nick Williams
 */
abstract class JSR310DeserializerBase<T> extends StdScalarDeserializer<T>
{
    // @since 3.4
    @FunctionalInterface
    interface TextBufferParser<V> {
        V parse(char[] buf, int offset, int len);
    }

    /**
     * Flag that indicates what leniency setting is enabled for this deserializer (either
     * due {@link com.fasterxml.jackson.annotation.JsonFormat.Shape} annotation on property or class, or due to per-type
     * "config override", or from global settings): leniency/strictness has effect
     * on accepting some non-default input value representations (such as integer values
     * for dates).
     *<p>
     * Note that global default setting is for leniency to be enabled, for Jackson 2.x,
     * and has to be explicitly change to force strict handling: this is to keep backwards
     * compatibility with earlier versions.
     */
    protected final boolean _isLenient;

    protected JSR310DeserializerBase(Class<T> supportedType) {
        super(supportedType);
        _isLenient = true;
    }

    protected JSR310DeserializerBase(Class<T> supportedType,
                                     Boolean leniency) {
        super(supportedType);
        _isLenient = !Boolean.FALSE.equals(leniency);
    }

    protected JSR310DeserializerBase(JSR310DeserializerBase<T> base) {
        super(base);
        _isLenient = base._isLenient;
    }

    protected JSR310DeserializerBase(JSR310DeserializerBase<T> base, Boolean leniency) {
        super(base);
        _isLenient = !Boolean.FALSE.equals(leniency);
    }

    protected abstract JSR310DeserializerBase<T> withLeniency(Boolean leniency);

    /**
     * Helper method for resolving per-property override for reading numeric timestamps
     * as nanoseconds (or not): explicit
     * {@link JsonFormat.Feature#READ_DATE_TIMESTAMPS_AS_NANOSECONDS} has precedence;
     * if not defined, explicit numeric shape is used ({@link JsonFormat.Shape#NUMBER_INT}
     * meaning "not as nanoseconds", {@link JsonFormat.Shape#NUMBER_FLOAT} "as nanoseconds")
     * to match handling on serialization side.
     * Returns {@code null} if neither is defined (to use global default).
     *
     * @since 3.3
     */
    protected static Boolean _findReadTimestampsAsNanosOverride(JsonFormat.Value format) {
        Boolean b = format.getFeature(JsonFormat.Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        if (b == null) {
            // [databind#6239]: match `JSR310FormattedSerializerBase.useNanoseconds()`
            switch (format.getShape()) {
            case NUMBER_INT:
                return Boolean.FALSE;
            case NUMBER_FLOAT:
                return Boolean.TRUE;
            default:
            }
        }
        return b;
    }

    /**
     * @return {@code true} if lenient handling is enabled; {code false} if not (strict mode)
     */
    protected boolean isLenient() {
        return _isLenient;
    }

    /**
     * Optimized handling of the default format, directly from parser's text buffer
     * (to avoid constructing a {@code String}). Only used for the standard
     * deserializer class: sub-classes may override {@code _fromString()}.
     *
     * @param stdImpl Standard deserializer class calling this method
     *
     * @return Value parsed; or {@code null} if not handled, in which case regular
     *    handling via {@code _fromString()} is to be used
     *
     * @since 3.4
     */
    final T _fromTextBuffer(JsonParser p, Class<?> stdImpl,
            TextBufferParser<? extends T> parser)
    {
        if ((getClass() == stdImpl) && p.hasStringCharacters()) {
            return parser.parse(p.getStringCharacters(),
                    p.getStringOffset(), p.getStringLength());
        }
        return null;
    }

    /**
     * Replacement for {@code isLenient()} for specific case of deserialization
     * from empty or blank String.
     *
     * @since 2.12
     */
    @SuppressWarnings("unchecked")
    protected T _fromEmptyString(JsonParser p, DeserializationContext ctxt,
            String str)
        throws JacksonException
    {
        final CoercionAction act = _checkFromStringCoercion(ctxt, str);
        switch (act) { // note: Fail handled above
        case AsEmpty:
            return (T) getEmptyValue(ctxt);
        case TryConvert:
        case AsNull:
        default:
        }
        // 22-Oct-2020, tatu: Although we should probably just accept this,
        //   for backwards compatibility let's for now allow override by
        //   "Strict" checks
        if (!_isLenient) {
            return _failForNotLenient(p, ctxt, JsonToken.VALUE_STRING);            
        }
        
        return null;
    }

    // Presumably all types here are Date/Time oriented ones?
    @Override
    public LogicalType logicalType() { return LogicalType.DateTime; }
    
    @Override
    public Object deserializeWithType(JsonParser parser, DeserializationContext context,
            TypeDeserializer typeDeserializer)
        throws JacksonException
    {
        return typeDeserializer.deserializeTypedFromAny(parser, context);
    }

    // @since 2.12
    protected boolean _isValidTimestampString(String str) {
        // 30-Sep-2020, tatu: Need to support "numbers as Strings" for data formats
        //    that only have String values for scalars (CSV, Properties, XML)
        // NOTE: we do allow negative values, but has to fit in 64-bits:
        return NumberUtil.isValidJDKIntNumber(str)
                && NumberInput.inLongRange(str, (str.charAt(0) == '-'));
    }

    protected <BOGUS> BOGUS _reportWrongToken(DeserializationContext context,
            JsonToken exp, String unit)
        throws JacksonException
    {
        context.reportWrongTokenException((ValueDeserializer<?>)this, exp,
                "Expected %s for '%s' of %s value",
                        exp.name(), unit, ClassUtil.getClassDescription(handledType()));
        return null;
    }

    protected <BOGUS> BOGUS _reportWrongToken(JsonParser parser, DeserializationContext context,
            JsonToken... expTypes)
        throws JacksonException
    {
        // 20-Apr-2016, tatu: No multiple-expected-types handler yet, construct message here
        return context.reportInputMismatch(handledType(),
                "Unexpected token (%s), expected one of %s for %s value",
                parser.currentToken(),
                Arrays.asList(expTypes).toString(),
                ClassUtil.getClassDescription(handledType()));
    }

    @SuppressWarnings("unchecked")
    protected <R> R _handleDateTimeException(DeserializationContext context,
              DateTimeException e0, String value)
          throws JacksonException
    {
        try {
            return (R) context.handleWeirdStringValue(handledType(), value,
                    "Failed to deserialize %s: (%s) %s",
                    ClassUtil.getClassDescription(handledType()), e0.getClass().getName(), e0.getMessage());
        } catch (JacksonException e) {
            e.initCause(e0);
            throw e;
        }
    }

    // @since 3.0
    @SuppressWarnings("unchecked")
    protected <R> R _handleDateTimeFormatException(DeserializationContext context,
              DateTimeException e0, DateTimeFormatter format, String value)
          throws JacksonException
    {
        final String formatterDesc = (format == null) ? "[default format]" : format.toString();
        try {
            return (R) context.handleWeirdStringValue(handledType(), value,
                    "Failed to deserialize %s (with format '%s'): (%s) %s",
                    ClassUtil.getClassDescription(handledType()),
                    formatterDesc, e0.getClass().getName(), e0.getMessage());
        } catch (JacksonException e) {
            e.initCause(e0);
            throw e;
        }
    }
    
    @SuppressWarnings("unchecked")
    protected <R> R _handleUnexpectedToken(DeserializationContext ctxt,
              JsonParser parser, String message, Object... args)
    {
        return (R) ctxt.handleUnexpectedToken(getValueType(ctxt), parser.currentToken(),
                parser, message, args);
    }

    protected <R> R _handleUnexpectedToken(DeserializationContext context,
              JsonParser parser, JsonToken... expTypes)
    {
        return _handleUnexpectedToken(context, parser,
                "Unexpected token (%s), expected one of %s for %s value",
                parser.currentToken(),
                Arrays.asList(expTypes),
                ClassUtil.getClassDescription(handledType()));
    }

    @SuppressWarnings("unchecked")
    protected T _failForNotLenient(JsonParser p, DeserializationContext ctxt,
            JsonToken expToken)
        throws JacksonException
    {
        return (T) ctxt.handleUnexpectedToken(getValueType(ctxt), expToken, p,
                "Cannot deserialize instance of %s out of %s token: not allowed because 'strict' mode set for property or type (enable 'lenient' handling to allow)",
                ClassUtil.nameOf(handledType()), p.currentToken());
    }

    /*
    public Object handleUnexpectedToken(Class<?> instClass, JsonToken t,
            JsonParser p, String msg, Object... msgArgs)
     */

    /**
     * Helper method used to peel off spurious wrappings of DateTimeException
     *
     * @param e DateTimeException to peel
     *
     * @return DateTimeException that does not have another DateTimeException as its cause.
     */
    protected DateTimeException _peelDTE(DateTimeException e) {
        while (true) {
            Throwable t = e.getCause();
            if (t != null && t instanceof DateTimeException dte) {
                e = dte;
                continue;
            }
            break;
        }
        return e;
    }
}
