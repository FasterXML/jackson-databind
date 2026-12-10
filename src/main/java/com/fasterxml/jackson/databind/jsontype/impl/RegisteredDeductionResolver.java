package com.fasterxml.jackson.databind.jsontype.impl;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.fasterxml.jackson.databind.jsontype.TypeIdResolver;

/** Resolves only classes already selected by the configured subtype registry. */
final class RegisteredDeductionResolver extends TypeIdResolverBase implements java.io.Serializable
{
    private static final long serialVersionUID = 1L;
    private final Map<String, JavaType> registered = new HashMap<>();
    private final TypeIdResolver customResolver;

    RegisteredDeductionResolver(JavaType base, DeserializationConfig config,
            Collection<NamedType> types, TypeIdResolver customResolver) {
        super(base, config.getTypeFactory());
        this.customResolver = customResolver;
        for (NamedType type : types) {
            Class<?> raw = type.getType();
            registered.put(raw.getName(), config.constructSpecializedType(base, raw));
        }
    }

    @Override public JsonTypeInfo.Id getMechanism() { return JsonTypeInfo.Id.DEDUCTION; }
    @Override public String idFromValue(Object value) { return value.getClass().getName(); }
    @Override public String idFromValueAndType(Object value, Class<?> type) { return type.getName(); }

    @Override
    public JavaType typeFromId(DatabindContext ctxt, String id) throws IOException {
        JavaType type = registered.get(id);
        if (type != null) {
            if (customResolver == null) {
                return type;
            }
            JavaType resolved = customResolver.typeFromId(ctxt, id);
            if (resolved != null && resolved.equals(registered.get(resolved.getRawClass().getName()))) {
                return resolved;
            }
        }
        throw InvalidTypeIdException.from(ctxt instanceof DeserializationContext
                ? ((DeserializationContext) ctxt).getParser() : null,
                "Unregistered deduction subtype", _baseType, id);
    }
}
