package tools.jackson.databind.ser.jdk;

import java.lang.annotation.Annotation;

import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.introspect.AnnotatedMember;
import tools.jackson.databind.jsonFormatVisitors.JsonObjectFormatVisitor;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.NameTransformingKeySerializer;
import tools.jackson.databind.ser.PropertyWriter;

/**
 * Helper class needed to support flexible filtering of Map properties
 * with generic JSON Filter functionality. Since {@link java.util.Map}s
 * are not handled as a collection of properties by Jackson (unlike POJOs),
 * bit more wrapping is required.
 */
public class MapProperty extends PropertyWriter
{
    private final static BeanProperty BOGUS_PROP = new BeanProperty.Bogus();

    protected final TypeSerializer _typeSerializer;

    protected final BeanProperty _property;

    protected Object _key, _value;

    protected ValueSerializer<Object> _keySerializer, _valueSerializer;

    public MapProperty(TypeSerializer typeSer, BeanProperty prop)
    {
        super((prop == null) ? PropertyMetadata.STD_REQUIRED_OR_OPTIONAL : prop.getMetadata());
        _typeSerializer = typeSer;
        _property = (prop == null) ? BOGUS_PROP : prop;
    }

    /**
     * Initialization method that needs to be called before passing
     * property to filter.
     */
    public void reset(Object key, Object value,
            ValueSerializer<Object> keySer, ValueSerializer<Object> valueSer)
    {
        _key = key;
        _value = value;
        _keySerializer = keySer;
        _valueSerializer = valueSer;
    }

    /**
     * Name of the entry: key as {@code String}, with prefix/suffix added (since 3.4) if
     * this is an entry of an any-getter of a bean unwrapped with one -- same as with
     * regular properties of such bean.
     */
    @Override
    public String getName() {
        final String name = (_key instanceof String string) ? string : String.valueOf(_key);
        // [databind#6689]: prefix/suffix of unwrapped any-getter is added by key serializer
        if (_keySerializer instanceof NameTransformingKeySerializer ser) {
            return ser.transformName(name);
        }
        return name;
    }

    public Object getValue() {
        return _value;
    }

    public void setValue(Object v) {
        _value = v;
    }

    @Override
    public PropertyName getFullName() {
        return new PropertyName(getName());
    }

    @Override
    public <A extends Annotation> A getAnnotation(Class<A> acls) {
        return _property.getAnnotation(acls);
    }

    @Override
    public <A extends Annotation> A getContextAnnotation(Class<A> acls) {
        return _property.getContextAnnotation(acls);
    }

    @Override
    public JsonInclude.Value findPropertyInclusion(MapperConfig<?> config, Class<?> baseType) {
        // Not needed with this virtual wrapping; could add if needed
        return JsonInclude.Value.empty();
    }

    @Override
    public void serializeAsProperty(Object map, JsonGenerator gen,
            SerializationContext ctxt)
    {
        _keySerializer.serialize(_key, gen, ctxt);
        if (_typeSerializer == null) {
            _valueSerializer.serialize(_value, gen, ctxt);
        } else {
            _valueSerializer.serializeWithType(_value, gen, ctxt, _typeSerializer);
        }
    }

    @Override
    public void serializeAsOmittedProperty(Object map, JsonGenerator gen,
            SerializationContext ctxt)
    {
        if (!gen.canOmitProperties()) {
            gen.writeOmittedProperty(getName());
        }
    }

    @Override
    public void serializeAsElement(Object map, JsonGenerator gen,
            SerializationContext ctxt)
    {
        if (_typeSerializer == null) {
            _valueSerializer.serialize(_value, gen, ctxt);
        } else {
            _valueSerializer.serializeWithType(_value, gen, ctxt, _typeSerializer);
        }
    }

    @Override
    public void serializeAsOmittedElement(Object value, JsonGenerator gen,
            SerializationContext ctxt)
    {
        gen.writeNull();
    }

    /*
    /**********************************************************************
    /* Rest of BeanProperty, nop
    /**********************************************************************
     */

    @Override
    public void depositSchemaProperty(JsonObjectFormatVisitor objectVisitor,
            SerializationContext ctxt)
    {
        _property.depositSchemaProperty(objectVisitor, ctxt);
    }

    @Override
    public JavaType getType() {
        return _property.getType();
    }

    @Override
    public PropertyName getWrapperName() {
        return _property.getWrapperName();
    }

    @Override
    public AnnotatedMember getMember() {
        return _property.getMember();
    }
}
