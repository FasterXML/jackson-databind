package tools.jackson.databind.ser.bean;

import tools.jackson.core.*;
import tools.jackson.core.util.JsonGeneratorDelegate;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.introspect.AnnotatedClass;
import tools.jackson.databind.introspect.BeanPropertyDefinition;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.PropertyFilter;
import tools.jackson.databind.ser.VirtualBeanPropertyWriter;
import tools.jackson.databind.type.TypeFactory;

/**
 * Synthetic property writer that groups multiple {@link BeanPropertyWriter}s
 * into a single nested JSON object. Created by {@link tools.jackson.databind.ser.BeanSerializerFactory}
 * when {@code @JsonWrapped} properties are detected.
 * <p>
 * Honors inner property suppression ({@code @JsonInclude}), {@code @JsonView},
 * and {@code @JsonFilter}. If every inner property is suppressed, the wrapper
 * object itself is omitted.
 *
 * @since 3.4
 */
public class WrappedPropertyGroupWriter extends VirtualBeanPropertyWriter
{
    protected final BeanPropertyWriter[] _innerWriters;
    protected final JavaType _wrapperType;
    protected final boolean _defaultViewInclusion;

    public WrappedPropertyGroupWriter(String wrapperName,
            BeanPropertyWriter[] innerWriters,
            TypeFactory typeFactory,
            boolean defaultViewInclusion)
    {
        this(createBlueprint(wrapperName, typeFactory), innerWriters, defaultViewInclusion);
    }

    private WrappedPropertyGroupWriter(WrappedPropertyGroupWriter blueprint,
            BeanPropertyWriter[] innerWriters,
            boolean defaultViewInclusion)
    {
        super(blueprint);
        _innerWriters = innerWriters;
        _wrapperType = blueprint._wrapperType;
        _defaultViewInclusion = defaultViewInclusion;
    }

    private static WrappedPropertyGroupWriter createBlueprint(String wrapperName, TypeFactory typeFactory) {
        WrappedPropertyGroupWriter blueprint = new WrappedPropertyGroupWriter(typeFactory);
        return new WrappedPropertyGroupWriter(blueprint, PropertyName.construct(wrapperName));
    }

    private WrappedPropertyGroupWriter(TypeFactory typeFactory) {
        super();
        _innerWriters = null;
        _wrapperType = typeFactory.constructType(Object.class);
        _defaultViewInclusion = false;
    }

    private WrappedPropertyGroupWriter(WrappedPropertyGroupWriter base, PropertyName name) {
        super(base, name);
        _innerWriters = base._innerWriters;
        _wrapperType = base._wrapperType;
        _defaultViewInclusion = base._defaultViewInclusion;
    }

    protected WrappedPropertyGroupWriter(WrappedPropertyGroupWriter base)
    {
        super(base);
        _innerWriters = base._innerWriters;
        _wrapperType = base._wrapperType;
        _defaultViewInclusion = base._defaultViewInclusion;
    }

    /**
     * Returns the inner property writers grouped under this wrapper.
     */
    public BeanPropertyWriter[] getInnerWriters() {
        return _innerWriters;
    }

    @Override
    protected Object value(Object bean, JsonGenerator g,
            SerializationContext prov) throws Exception
    {
        return null;
    }

    /**
     * Return {@code Object.class} so {@code processViews()} always keeps this
     * group writer reachable when a view is active; per-inner-property view
     * checks are performed during serialization.
     */
    @Override
    public Class<?>[] getViews() {
        return new Class<?>[] { Object.class };
    }

    @Override
    public VirtualBeanPropertyWriter withConfig(MapperConfig<?> config,
            AnnotatedClass declaringClass, BeanPropertyDefinition propDef,
            JavaType type)
    {
        return new WrappedPropertyGroupWriter(this);
    }

    @Override
    public void serializeAsProperty(Object bean, JsonGenerator gen,
            SerializationContext ctxt) throws Exception
    {
        _serializeInnerProperties(bean, gen, ctxt, null);
    }

    @Override
    public void serializeFilteredAsProperty(Object bean, JsonGenerator gen,
            SerializationContext ctxt, PropertyFilter filter) throws Exception
    {
        _serializeInnerProperties(bean, gen, ctxt, filter);
    }

    private void _serializeInnerProperties(Object bean, JsonGenerator gen,
            SerializationContext ctxt, PropertyFilter filter) throws Exception
    {
        if (_innerWriters == null || _innerWriters.length == 0) {
            return;
        }
        final Class<?> activeView = ctxt.getActiveView();
        LazyWrapperGenerator wrapperGen = new LazyWrapperGenerator(gen, _name, bean);
        for (BeanPropertyWriter inner : _innerWriters) {
            if (activeView != null && !_isInView(inner, activeView)) {
                continue;
            }
            if (filter != null) {
                inner.serializeFilteredAsProperty(bean, wrapperGen, ctxt, filter);
            } else {
                inner.serializeAsProperty(bean, wrapperGen, ctxt);
            }
        }
        wrapperGen.closeIfOpened();
    }

    /**
     * Delegates directly to the underlying {@link JsonGenerator}, opening the
     * wrapper object lazily on the first inner property write so empty wrappers
     * are omitted without buffering values in a {@code TokenBuffer}.
     */
    private static final class LazyWrapperGenerator extends JsonGeneratorDelegate
    {
        private final SerializableString _wrapperName;
        private final Object _bean;
        private boolean _opened;

        LazyWrapperGenerator(JsonGenerator delegate, SerializableString wrapperName, Object bean) {
            super(delegate, false);
            _wrapperName = wrapperName;
            _bean = bean;
        }

        private void _openIfNeeded() {
            if (!_opened) {
                _opened = true;
                delegate.writeName(_wrapperName);
                delegate.writeStartObject(_bean);
            }
        }

        @Override
        public JsonGenerator writeName(String name) {
            _openIfNeeded();
            return super.writeName(name);
        }

        @Override
        public JsonGenerator writeName(SerializableString name) {
            _openIfNeeded();
            return super.writeName(name);
        }

        @Override
        public JsonGenerator writePropertyId(long id) {
            _openIfNeeded();
            return super.writePropertyId(id);
        }

        void closeIfOpened() {
            if (_opened) {
                delegate.writeEndObject();
            }
        }
    }

    private boolean _isInView(BeanPropertyWriter inner, Class<?> activeView) {
        Class<?>[] views = inner.getViews();
        if (views == null || views.length == 0) {
            return _defaultViewInclusion;
        }
        for (Class<?> view : views) {
            if (view.isAssignableFrom(activeView)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code @JsonWrapped} is not compatible with positional array serialization
     * ({@code @JsonFormat(shape = Shape.ARRAY)}).
     */
    @Override
    public void serializeAsElement(Object bean, JsonGenerator gen,
            SerializationContext ctxt) throws Exception
    {
        ctxt.reportBadDefinition(_wrapperType,
                "@JsonWrapped is not supported with @JsonFormat(shape=ARRAY)");
    }

    @Override
    public void fixAccess(SerializationConfig config) {
        if (_innerWriters != null) {
            for (BeanPropertyWriter inner : _innerWriters) {
                inner.fixAccess(config);
            }
        }
    }

    @Override
    public JavaType getType() {
        return (_declaredType != null) ? _declaredType : _wrapperType;
    }
}
