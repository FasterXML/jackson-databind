package tools.jackson.databind.ser;

import tools.jackson.core.*;
import tools.jackson.core.util.JsonGeneratorDelegate;
import tools.jackson.databind.util.NameTransformer;

/**
 * A {@link JsonGenerator} wrapper that applies a {@link NameTransformer} to
 * field names written via {@link #writeName(String)},
 * {@link #writeName(SerializableString)}, {@link #writePropertyId(long)} and
 * {@link #writeOmittedProperty(String)}.
 * This allows code that writes names itself -- key serializers, custom any-getter
 * serializers -- to produce transformed names without any special-case logic.
 * Since the wrapper hides the actual (possibly format-specific) generator it should be
 * used for as little output as possible: see {@link NameTransformingKeySerializer}.
 *<p>
 * Only names written at the nesting level at which this wrapper was installed are
 * transformed: names written inside nested Objects (that is, the properties of an
 * entry's value, including any type ids written for it) are passed through as-is.
 *
 * @since 3.4
 */
class NameTransformingGenerator extends JsonGeneratorDelegate
{
    private final NameTransformer _transformer;

    /**
     * Write context at the point at which this wrapper was installed: names are only
     * transformed while it is the current context (that is, not within nested values).
     *<p>
     * NOTE: compared by identity since not all generators track nesting depth.
     */
    private final TokenStreamContext _baseContext;

    NameTransformingGenerator(JsonGenerator gen, NameTransformer transformer) {
        super(gen, false);
        _transformer = transformer;
        _baseContext = gen.streamWriteContext();
    }

    private boolean _atBaseLevel() {
        return delegate.streamWriteContext() == _baseContext;
    }

    @Override
    public JsonGenerator writeName(String name) throws JacksonException {
        delegate.writeName(_atBaseLevel() ? _transformer.transform(name) : name);
        return this;
    }

    @Override
    public JsonGenerator writeName(SerializableString name) throws JacksonException {
        if (_atBaseLevel()) {
            delegate.writeName(_transformer.transform(name.getValue()));
        } else {
            delegate.writeName(name);
        }
        return this;
    }

    // Numeric keys (`Integer`/`Long`-keyed Maps) are written as "property ids";
    // for formats where those are just names they need transforming too, which
    // requires downgrading them to a `String` name
    @Override
    public JsonGenerator writePropertyId(long id) throws JacksonException {
        if (_atBaseLevel()) {
            delegate.writeName(_transformer.transform(String.valueOf(id)));
        } else {
            delegate.writePropertyId(id);
        }
        return this;
    }

    @Override
    public JsonGenerator writeOmittedProperty(String name) throws JacksonException {
        delegate.writeOmittedProperty(_atBaseLevel() ? _transformer.transform(name) : name);
        return this;
    }

    // Values contain no names to transform, so let them be written using the actual
    // generator, in case value serializers need format-specific functionality

    @Override
    public JsonGenerator writePOJO(Object pojo) throws JacksonException {
        delegate.writePOJO(pojo);
        return this;
    }

    @Override
    public JsonGenerator writeTree(TreeNode tree) throws JacksonException {
        delegate.writeTree(tree);
        return this;
    }
}
