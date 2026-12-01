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

package tools.jackson.databind.ext.javatime.ser;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonToken;
import tools.jackson.core.type.WritableTypeId;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.jsonFormatVisitors.JsonFormatVisitorWrapper;
import tools.jackson.databind.jsonFormatVisitors.JsonStringFormatVisitor;
import tools.jackson.databind.jsonFormatVisitors.JsonValueFormat;
import tools.jackson.databind.jsontype.TypeSerializer;

/**
 * Serializer for Java 8 temporal {@link LocalTime}s.
 *
 * @author Nick Williams
 */
public class LocalTimeSerializer extends JSR310FormattedSerializerBase<LocalTime>
{
    public static final LocalTimeSerializer INSTANCE = new LocalTimeSerializer();

    protected LocalTimeSerializer() {
        this(null);
    }

    public LocalTimeSerializer(DateTimeFormatter formatter) {
        super(LocalTime.class, formatter);
    }

    protected LocalTimeSerializer(LocalTimeSerializer base, DateTimeFormatter dtf,
            Boolean useTimestamp, Boolean useNanoseconds) {
        this(base, dtf, useTimestamp, useNanoseconds, null);
    }

    // @since 3.3
    protected LocalTimeSerializer(LocalTimeSerializer base, DateTimeFormatter dtf,
            Boolean useTimestamp, Boolean useNanoseconds, JsonFormat.Shape shape) {
        super(base, dtf, useTimestamp, useNanoseconds, shape);
    }

    @Override
    protected JSR310FormattedSerializerBase<LocalTime> withFormat(DateTimeFormatter dtf, 
            Boolean useTimestamp, JsonFormat.Shape shape) {
        return new LocalTimeSerializer(this, dtf, useTimestamp, _useNanoseconds, shape);
    }

    // since 2.7: TODO in 3.x; change to use per-type defaulting
    protected DateTimeFormatter _defaultFormatter() {
        return DateTimeFormatter.ISO_LOCAL_TIME;
    }

    @Override
    public void serialize(LocalTime value, JsonGenerator g, SerializationContext ctxt)
        throws JacksonException
    {
        // Apply millisecond truncation if enabled
        if (ctxt.isEnabled(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)) {
            value = value.truncatedTo(ChronoUnit.MILLIS);
        }

        if (useTimestamp(ctxt)) {
            g.writeStartArray();
            _serializeAsArrayContents(value, g, ctxt);
            g.writeEndArray();
        } else {
            _serializeAsString(value, g);
        }
    }

    @Override
    public void serializeWithType(LocalTime value, JsonGenerator g,
            SerializationContext ctxt, TypeSerializer typeSer)
        throws JacksonException
    {
        // Apply millisecond truncation if enabled
        if (ctxt.isEnabled(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)) {
            value = value.truncatedTo(ChronoUnit.MILLIS);
        }

        WritableTypeId typeIdDef = typeSer.writeTypePrefix(g, ctxt,
                typeSer.typeId(value, serializationShape(ctxt)));
        // need to write out to avoid double-writing array markers
        if ((typeIdDef != null)
                && typeIdDef.valueShape == JsonToken.START_ARRAY) {
            _serializeAsArrayContents(value, g, ctxt);
        } else {
            _serializeAsString(value, g);
        }
        typeSer.writeTypeSuffix(g, ctxt, typeIdDef);
    }

    private final void _serializeAsString(LocalTime value, JsonGenerator g)
        throws JacksonException
    {
        DateTimeFormatter dtf = _formatter;
        if (dtf == null) {
            dtf = _defaultFormatter();
        }
        // Fast path for the default format: `DateTimeFormatter` is general-purpose
        // and slow, whereas output of `ISO_LOCAL_TIME` is trivial to produce
        if (dtf == DateTimeFormatter.ISO_LOCAL_TIME) {
            final char[] buf = new char[18];
            g.writeString(buf, 0, _writeIsoLocalTime(value, buf));
        } else {
            g.writeString(value.format(dtf));
        }
    }

    /**
     * Writes given time exactly as {@link DateTimeFormatter#ISO_LOCAL_TIME} would:
     * {@code HH:mm:ss}, followed by fraction (with trailing zeroes removed) if
     * nanosecond part is non-zero.
     *
     * @return Number of characters written
     */
    private static int _writeIsoLocalTime(LocalTime value, char[] buf)
    {
        _write2Digits(value.getHour(), buf, 0);
        buf[2] = ':';
        _write2Digits(value.getMinute(), buf, 3);
        buf[5] = ':';
        _write2Digits(value.getSecond(), buf, 6);
        int nanos = value.getNano();
        if (nanos == 0) {
            return 8;
        }
        buf[8] = '.';
        int end = 18;
        while ((nanos % 10) == 0) {
            nanos /= 10;
            --end;
        }
        for (int i = end; --i > 8; ) {
            buf[i] = (char) ('0' + (nanos % 10));
            nanos /= 10;
        }
        return end;
    }

    private static void _write2Digits(int value, char[] buf, int offset) {
        buf[offset] = (char) ('0' + (value / 10));
        buf[offset + 1] = (char) ('0' + (value % 10));
    }

    private final void _serializeAsArrayContents(LocalTime value, JsonGenerator g,
            SerializationContext ctxt)
        throws JacksonException
    {
        g.writeNumber(value.getHour());
        g.writeNumber(value.getMinute());
        int secs = value.getSecond();
        int nanos = value.getNano();
        if ((secs > 0) || (nanos > 0))
        {
            g.writeNumber(secs);
            if (nanos > 0) {
                if (useNanoseconds(ctxt)) {
                    g.writeNumber(nanos);
                } else {
                    g.writeNumber(value.get(ChronoField.MILLI_OF_SECOND));
                }
            }
        }
    }

    @Override
    protected JsonToken serializationShape(SerializationContext ctxt) {
        return useTimestamp(ctxt) ? JsonToken.START_ARRAY : JsonToken.VALUE_STRING;
    }

    @Override
    protected JSR310FormattedSerializerBase<?> withFeatures(Boolean writeZoneId, Boolean useNanoseconds) {
        return new LocalTimeSerializer(this, _formatter,
                _useTimestamp, useNanoseconds, _shape);
    }

    // as per [modules-java8#105]
    @Override
    public void acceptJsonFormatVisitor(JsonFormatVisitorWrapper visitor, JavaType typeHint)
    {
        if (useTimestamp(visitor.getContext())) {
            _acceptTimestampVisitor(visitor, typeHint);
        } else {
            JsonStringFormatVisitor v2 = visitor.expectStringFormat(typeHint);
            if (v2 != null) {
                v2.format(JsonValueFormat.TIME);
            }
        }
    }
}
