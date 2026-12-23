package tools.jackson.databind.ser.impl;

import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.util.ArrayBuilders;
import tools.jackson.databind.util.BeanUtil;

/**
 * Value class for resolved content inclusion settings (from
 * {@link JsonInclude#content()} and equivalent defaults) of container and
 * reference type serializers: which content values, if any, to suppress.
 *<p>
 * NOTE: only {@code public} because it is used from multiple packages:
 * internal helper, not part of public API.
 *
 * @param suppressableValue Value to suppress; {@link #MARKER_FOR_EMPTY} to
 *    suppress "empty" values; or {@code null} for no value-based suppression
 * @param suppressNulls Whether {@code null} content values are to be suppressed
 *
 * @since 3.4
 */
public record ContentInclusion(Object suppressableValue, boolean suppressNulls)
{
    /**
     * Marker used as {@link #suppressableValue} to indicate that all "empty"
     * values are to be suppressed: same value as constants of same name in
     * serializers.
     */
    public final static Object MARKER_FOR_EMPTY = JsonInclude.Include.NON_EMPTY;

    /**
     * Factory method for resolving content inclusion settings.
     *
     * @param inclV Inclusion settings to resolve, if any
     * @param contentType Declared type of content values
     * @param absentAsEmpty Whether {@link JsonInclude.Include#NON_ABSENT} suppresses
     *    "empty" values regardless of content type ({@code true}), or only
     *    if content type is a reference type ({@code false})
     *
     * @return Resolved settings; or {@code null} if {@code inclV} does not specify
     *    content inclusion (so that existing settings should be retained)
     */
    public static ContentInclusion construct(SerializationContext ctxt,
            JsonInclude.Value inclV, JavaType contentType, boolean absentAsEmpty)
    {
        if (inclV == null) {
            return null;
        }
        switch (inclV.getContentInclusion()) {
        case USE_DEFAULTS:
            return null;
        case NON_DEFAULT:
            Object defaultValue = BeanUtil.propertyDefaultValue(ctxt, contentType);
            if ((defaultValue != null) && defaultValue.getClass().isArray()) {
                defaultValue = ArrayBuilders.getArrayComparator(defaultValue);
            }
            return new ContentInclusion(defaultValue, true);
        case NON_ABSENT:
            return new ContentInclusion(
                    (absentAsEmpty || contentType.isReferenceType()) ? MARKER_FOR_EMPTY : null,
                    true);
        case NON_EMPTY:
            return new ContentInclusion(MARKER_FOR_EMPTY, true);
        case CUSTOM:
            Object filter = ctxt.includeFilterInstance(null, inclV.getContentFilter());
            return new ContentInclusion(filter,
                    (filter == null) || ctxt.includeFilterSuppressNulls(filter));
        case NON_NULL:
            return new ContentInclusion(null, true);
        case ALWAYS:
        default:
            return new ContentInclusion(null, false);
        }
    }

    /**
     * Variant of factory method that retains existing settings if {@code inclV}
     * does not specify content inclusion: never returns {@code null}.
     *
     * @param currentSuppressable Existing {@link #suppressableValue} to retain
     * @param currentSuppressNulls Existing {@link #suppressNulls} to retain
     */
    public static ContentInclusion construct(SerializationContext ctxt,
            JsonInclude.Value inclV, JavaType contentType, boolean absentAsEmpty,
            Object currentSuppressable, boolean currentSuppressNulls)
    {
        ContentInclusion inclusion = construct(ctxt, inclV, contentType, absentAsEmpty);
        return (inclusion == null)
                ? new ContentInclusion(currentSuppressable, currentSuppressNulls)
                : inclusion;
    }
}
