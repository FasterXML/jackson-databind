package tools.jackson.databind.deser.jdk;

import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Path;
import java.nio.file.spi.FileSystemProvider;
import java.util.*;
import java.util.stream.Collectors;

import tools.jackson.core.*;
import tools.jackson.core.util.VersionUtil;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.deser.std.FromStringDeserializer;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.util.AccessPattern;
import tools.jackson.databind.util.ClassUtil;

/**
 * Base class for simple deserializers that serialize values from String
 * representation: this includes JSON Strings and other Scalar values that
 * can be coerced into text, like Numbers and Booleans).
 * Simple JSON String values are trimmed using {@link java.lang.String#trim}.
 * Partial deserializer implementation will try to first access current token as
 * a String, calls {@code _deserialize(String,DeserializationContext)} and
 * returns return value.
 * If this does not work (current token not a simple scalar type), attempts
 * are made so that:
 *<ul>
 * <li>Embedded values ({@link JsonToken#VALUE_EMBEDDED_OBJECT}) are returned as-is
 *    if they are of compatible type
 *  </li>
 * <li>Arrays may be "unwrapped" if (and only if) {@link DeserializationFeature#UNWRAP_SINGLE_VALUE_ARRAYS}
 *    is enabled, and array contains just a single scalar value that can be deserialized
 *    (for example, JSON Array with single JSON String element).
 *  </li>
 * </ul>
 *<p>
 * Special handling includes:
 * <ul>
 * <li>Null values ({@link JsonToken#VALUE_NULL}) are handled by returning value
 *   returned by {@link ValueDeserializer#getNullValue(DeserializationContext)}: default
 *   implementation simply returns Java `null` but this may be overridden.
 *  </li>
 * <li>Empty String (after trimming) will result in {@link #_deserializeFromEmptyString}
 *   getting called, and return value being returned as deserialization: default implementation
 *   simply returns `null`.
 *  </li>
 * </ul>
 */
@JacksonStdImpl
public class JDKFromStringDeserializer
    extends FromStringDeserializer<Object>
{
    public final static int STD_FILE = 1;
    public final static int STD_URL = 2;
    public final static int STD_URI = 3;
    public final static int STD_PATH = 4;
    public final static int STD_CLASS = 5;
    public final static int STD_JAVA_TYPE = 6;
    public final static int STD_CURRENCY = 7;
    /**
     * @deprecated Since 3.3: no longer used, {@link java.util.regex.Pattern} values
     *   are handled by {@link PatternDeserializer}
     */
    @Deprecated // since 3.3
    public final static int STD_PATTERN = 8;
    public final static int STD_LOCALE = 9;
    public final static int STD_CHARSET = 10;
    public final static int STD_TIME_ZONE = 11;
    public final static int STD_INET_ADDRESS = 12;
    public final static int STD_INET_SOCKET_ADDRESS = 13;

    public static Class<?>[] types() {
        return new Class<?>[] {
            File.class,
            URL.class,
            URI.class,
            Path.class, // since 3.0
            Class.class,
            JavaType.class,
            Currency.class,
            Locale.class,
            Charset.class,
            TimeZone.class,
            InetAddress.class,
            InetSocketAddress.class,

            // Special impl:
            StringBuffer.class,
            StringBuilder.class,
        };
    }

    protected final int _kind;

    /*
    /**********************************************************************
    /* Life-cycle
    /**********************************************************************
     */

    protected JDKFromStringDeserializer(Class<?> valueType, int kind) {
        super(valueType);
        _kind = kind;
    }

    /**
     * Factory method for trying to find a deserializer for one of supported
     * types that have simple from-String serialization.
     */
    public static JDKFromStringDeserializer findDeserializer(Class<?> rawType)
    {
        int kind = 0;
        if (rawType == File.class) {
            kind = STD_FILE;
        } else if (rawType == URL.class) {
            kind = STD_URL;
        } else if (rawType == URI.class) {
            kind = STD_URI;
        } else if (rawType == Path.class) {
            return new NioPathDeserializer();
        } else if (rawType == Class.class) {
            kind = STD_CLASS;
        } else if (rawType == JavaType.class) {
            kind = STD_JAVA_TYPE;
        } else if (rawType == Currency.class) {
            kind = STD_CURRENCY;
        } else if (rawType == Locale.class) {
            kind = STD_LOCALE;
        } else if (rawType == Charset.class) {
            kind = STD_CHARSET;
        } else if (rawType == TimeZone.class) {
            kind = STD_TIME_ZONE;
        } else if (rawType == InetAddress.class) {
            kind = STD_INET_ADDRESS;
        } else if (rawType == InetSocketAddress.class) {
            kind = STD_INET_SOCKET_ADDRESS;
        } else if (rawType == StringBuilder.class) {
            return new StringBuilderDeserializer();
        } else if (rawType == StringBuffer.class) {
            return new StringBufferDeserializer();
        } else {
            return null;
        }
        return new JDKFromStringDeserializer(rawType, kind);
    }

    /*
    /**********************************************************************
    /* A general-purpose implementation
    /**********************************************************************
     */

    // NOTE: public (unlike base class) to give JDKKeyDeserializer access
    @Override
    public Object _deserialize(String value, DeserializationContext ctxt)
        throws JacksonException,
            MalformedURLException, UnknownHostException
    {
        switch (_kind) {
        case STD_FILE:
            return new File(value);
        case STD_URL:
            return new URL(value);
        case STD_URI:
            return URI.create(value);
        case STD_PATH:
            // 06-Sep-2018, tatu: Off-lined due to additions in [databind#2120]
            // 05-Aug-2026, tatu: Only for backwards-compatibility; `Path` values are
            //    now handled by `NioPathDeserializer` (see [databind#6129])
            return NioPathDeserializer.deserialize(ctxt, value,
                    NioPathDeserializer.DEFAULT_ALLOWED_SCHEMES);
        case STD_CLASS:
            try {
                return ctxt.findClass(value);
            } catch (Exception e) {
                return ctxt.handleInstantiationProblem(_valueClass, value,
                        ClassUtil.getRootCause(e));
            }
        case STD_JAVA_TYPE:
            return ctxt.getTypeFactory().constructFromCanonical(value);
        case STD_CURRENCY:
            try {
                return Currency.getInstance(value);
            } catch (IllegalArgumentException e) {
                // Looks like there is no more information
                return ctxt.handleWeirdStringValue(_valueClass, value,
                        "Unrecognized currency");
            }
        case STD_LOCALE:
            return _deserializeLocale(value, ctxt);
        case STD_CHARSET:
            return Charset.forName(value);
        case STD_TIME_ZONE:
            return TimeZone.getTimeZone(value);
        case STD_INET_ADDRESS:
            // 05-Jul-2026, tatu: [databind#6058] Prevent DNS lookup: only accept valid IP address literals
            if (!InetAddressValidator.isInetAddress(value)) {
                return ctxt.handleWeirdStringValue(_valueClass, value,
                        "Not a valid IP address string literal");
            }
            return InetAddress.getByName(value);
        case STD_INET_SOCKET_ADDRESS:
            if (value.startsWith("[")) {
                // bracketed IPv6 (with port number)

                int i = value.indexOf(']');
                if (i == -1) {
                    return ctxt.handleWeirdStringValue(_valueClass, value,
                            "Bracketed IPv6 address must contain closing bracket");
                }

                // closing bracket must be followed by nothing or by ":port"
                int port = 0;
                if (i + 1 < value.length()) {
                    if (value.charAt(i + 1) != ':') {
                        return ctxt.handleWeirdStringValue(_valueClass, value,
                                "Bracketed IPv6 address must be followed by nothing or ':' and port number");
                    }
                    port = Integer.parseInt(value.substring(i + 2));
                }
                return _inetSocketAddress(value.substring(0, i + 1), port);
            }
            int ix = value.indexOf(':');
            if (ix >= 0 && value.indexOf(':', ix + 1) < 0) {
                // host:port
                int port = Integer.parseInt(value.substring(ix+1));
                return _inetSocketAddress(value.substring(0, ix), port);
            }
            // host or unbracketed IPv6, without port number
            return _inetSocketAddress(value, 0);
        }
        VersionUtil.throwInternal();
        return null;
    }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt)
    {
        switch (_kind) {
        case STD_URI:
            // As per [databind#398], URI requires special handling
            return URI.create("");
        case STD_LOCALE:
            // As per [databind#1123], Locale too
            return Locale.ROOT;
        }
        return super.getEmptyValue(ctxt);
    }

    @Override
    protected Object _deserializeFromEmptyStringDefault(DeserializationContext ctxt) throws JacksonException {
        // 09-Jun-2020, tatu: For backwards compatibility deserialize "as-empty"
        //    as URI and Locale did that in 2.11 (and StringBuilder probably ought to).
        //   But doing this here instead of super-class lets UUID return "as-null" instead
        return getEmptyValue(ctxt);
    }

    protected int _firstHyphenOrUnderscore(String str)
    {
        for (int i = 0, end = str.length(); i < end; ++i) {
            char c = str.charAt(i);
            if (c == '_' || c == '-') {
                return i;
            }
        }
        return -1;
    }

    @SuppressWarnings("deprecation") // Locale constructors deprecated in JDK 19
    private Locale _deserializeLocale(String fullValue, DeserializationContext ctxt)
        throws JacksonException
    {
        // First things first: simple single-segment value easiest to check for
        // manually
        int ix = _firstHyphenOrUnderscore(fullValue);
        if (ix < 0) { // single argument
            // [databind#6273]: must NOT use `Locale.Builder.setLanguageTag()` here:
            //   it rejects values that are not valid BCP-47 tags (including "",
            //   which must map to `Locale.ROOT`) and throws `IllformedLocaleException`
            //   (not an `IllegalArgumentException`)
            return new Locale(fullValue);
        }
        // But also of interest: "_" signals "old" serialization, simpleish;
        // but "-" language-tag
        boolean newStyle = fullValue.charAt(ix) == '-';
        if (newStyle) {
            return Locale.forLanguageTag(fullValue);
        }
        final String first = fullValue.substring(0, ix);
        final String rest = fullValue.substring(ix+1);
        // [databind#6638]: `Locale.toString()` appends the script and the extensions after "_#",
        // so "zh_TW_#Hant" is language "zh", country "TW" and script "Hant", not a variant.
        // Reading that as a variant loses the script and turns the value into a different Locale,
        // which is what 2.x wrote and what 3.0 - 3.2 wrote for Map keys.
        int scriptIx = rest.indexOf("_#");
        if (scriptIx >= 0) {
            final String countryAndVariant = rest.substring(0, scriptIx);
            final String tail = rest.substring(scriptIx + 2);
            int variantIx = countryAndVariant.indexOf('_');
            if (variantIx < 0) {
                return _localeFromToStringForm(first, countryAndVariant, tail);
            }
            // "th_TH_TH_#u-nu-thai", "en_US_POSIX_#Latn": the variant comes before "_#", so it has
            // to be split off before the script and the extensions are applied.
            Locale base = new Locale(first, countryAndVariant.substring(0, variantIx),
                    countryAndVariant.substring(variantIx + 1));
            try {
                Locale extra = _localeFromToStringForm(first, "", tail);
                Locale.Builder builder = new Locale.Builder().setLocale(base);
                if (!extra.getScript().isEmpty()) {
                    builder.setScript(extra.getScript());
                }
                for (Character key : extra.getExtensionKeys()) {
                    builder.setExtension(key, extra.getExtension(key));
                }
                return builder.build();
            } catch (IllformedLocaleException e) {
                // The variant is not well-formed for a builder, which legacy locales allow;
                // keeping language, country and variant is what the old code did.
                return base;
            }
        }
        ix = _firstHyphenOrUnderscore(rest);
        if (ix < 0) {
            return new Locale(first, rest);
        }
        return new Locale(first, rest.substring(0, ix), rest.substring(ix+1));
    }


    /**
     * Builds a {@link Locale} from the parts of a {@code Locale.toString()} value: language, country
     * and the part after {@code "_#"}, which is a script, one or more extensions, or a script followed
     * by extensions ({@code "zh_TW_#Hant_x-java"}).
     *
     * @since 3.4
     */
    private static Locale _localeFromToStringForm(String language, String country, String scriptAndExtensions)
    {
        // Inside the "_#" part the script, when present, is exactly four letters and comes first;
        // everything after it is a BCP-47 extension, and so is the whole part when it does not start
        // with a four-letter script. Any singleton counts, not just "u-" and "x-": Locale keeps
        // "t-" (transformed content) and the other registered singletons as well.
        final int ix = scriptAndExtensions.indexOf('_');
        final String first = (ix < 0) ? scriptAndExtensions : scriptAndExtensions.substring(0, ix);
        final String script;
        final String extensions;
        if (_isScript(first)) {
            script = first;
            extensions = (ix < 0) ? "" : scriptAndExtensions.substring(ix + 1);
        } else {
            script = "";
            extensions = scriptAndExtensions;
        }
        Locale.Builder builder = new Locale.Builder().setLanguage(language);
        if (!script.isEmpty()) {
            builder.setScript(script);
        }
        if (!country.isEmpty()) {
            builder.setRegion(country);
        }
        for (String extension : extensions.split("_")) {
            if (extension.length() > 2 && extension.charAt(1) == '-') {
                builder.setExtension(extension.charAt(0), extension.substring(2));
            }
        }
        return builder.build();
    }

    private static boolean _isScript(String value)
    {
        if (value.length() != 4) {
            return false;
        }
        for (int i = 0; i < 4; ++i) {
            if (!Character.isLetter(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    protected InetSocketAddress _inetSocketAddress(String host, int port) {
        // 05-May-2026, tatu: [databind#5951] Prevent DNS lookup:
        return InetSocketAddress.createUnresolved(host, port);
    }

    @JacksonStdImpl
    static class StringBuilderDeserializer extends JDKFromStringDeserializer
    {
        public StringBuilderDeserializer() { super(StringBuilder.class, -1); }

        @Override
        public LogicalType logicalType() { return LogicalType.Textual;}

        @Override
        public Object getEmptyValue(DeserializationContext ctxt) { return new StringBuilder(); }

        // [databind#6437]: "empty" value is mutable, must not be shared
        // (see StdScalarDeserializer.getEmptyAccessPattern())
        @Override
        public AccessPattern getEmptyAccessPattern() { return AccessPattern.DYNAMIC; }

        @Override
        public Object deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException
        {
            String text = p.getValueAsString();
            if (text != null) {
                return _deserialize(text, ctxt);
            }
            return super.deserialize(p, ctxt);
        }

        @Override
        public Object _deserialize(String value, DeserializationContext ctxt) {
            return new StringBuilder(value);
        }
    }

    @JacksonStdImpl
    static class StringBufferDeserializer extends JDKFromStringDeserializer
    {
        public StringBufferDeserializer() { super(StringBuffer.class, -1); }

        @Override
        public LogicalType logicalType() { return LogicalType.Textual;}

        @Override
        public Object getEmptyValue(DeserializationContext ctxt) { return new StringBuffer(); }

        // [databind#6437]: "empty" value is mutable, must not be shared
        // (see StdScalarDeserializer.getEmptyAccessPattern())
        @Override
        public AccessPattern getEmptyAccessPattern() { return AccessPattern.DYNAMIC; }

        @Override
        public Object deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException
        {
            String text = p.getValueAsString();
            if (text != null) {
                return _deserialize(text, ctxt);
            }
            return super.deserialize(p, ctxt);
        }

        @Override
        public Object _deserialize(String value, DeserializationContext ctxt) {
            return new StringBuffer(value);
        }
    }

    /**
     * Deserializer for {@link Path} values: separate implementation (and, unlike
     * other implementations here, {@code public}) to allow construction with a
     * custom set of allowed URI schemes (see [databind#6129]).
     *
     * @since 3.1.6
     */
    @JacksonStdImpl
    public static class NioPathDeserializer extends JDKFromStringDeserializer
    {
        /**
         * URI schemes accepted unless overridden: only "file", scheme of the
         * default {@link java.nio.file.FileSystem}.
         */
        public final static Collection<String> DEFAULT_ALLOWED_SCHEMES = Collections.singletonList("file");

        /**
         * URI schemes accepted by this instance; values with no scheme at all are
         * always accepted (and read as local file system paths).
         */
        protected final Collection<String> _allowedSchemes;

        public NioPathDeserializer() { this(DEFAULT_ALLOWED_SCHEMES); }

        /**
         * Constructor for specifying URI schemes to accept: matching is done
         * case-insensitively, same as by {@code java.nio.file.Path.of(URI)}.
         *<p>
         * NOTE: for allowed schemes that have no provider installed for the system
         * class loader, look up is also attempted using this thread's context class
         * loader (see [databind#2120]); this is never done for schemes that are not
         * allowed.
         *
         * @param allowedSchemes URI schemes to accept; must not be {@code null}
         *   (but may be empty to only accept scheme-less values)
         */
        public NioPathDeserializer(Collection<String> allowedSchemes) {
            super(Path.class, -1);
            if (allowedSchemes == null) {
                throw new IllegalArgumentException("Argument `allowedSchemes` must not be null");
            }
            _allowedSchemes = allowedSchemes;
        }

        @Override
        public Object _deserialize(String value, DeserializationContext ctxt) throws JacksonException {
            return deserialize(ctxt, value, _allowedSchemes);
        }

        public static Path deserialize(DeserializationContext ctxt, String value,
                Collection<String> allowedSchemes) throws JacksonException {
            // If someone gives us an input with no : at all, treat as local path,
            // instead of failing with invalid URI.

            int colonIx = value.indexOf(':');
            if (colonIx < 0) {
                return Path.of(value);
            }

            // Does it look Windows driver prefix (like "C:")?
            if ((colonIx == 1) && Character.isLetter(value.charAt(0))) {
                if (NioPathWindowsChecker.isWindows()) {
                    return Path.of(value);
                }
            }

            final URI uri;
            try {
                uri = new URI(value);
            } catch (URISyntaxException e) {
                return (Path) ctxt.handleInstantiationProblem(Path.class, value, e);
            }
            // 05-Aug-2026, tatu: [databind#6129] Only accept allowed schemes (by
            //    default just "file"), or no scheme at all; reject jar:, http:, s3:
            //    and others, to avoid use of arbitrary `FileSystemProvider`s
            final String scheme = uri.getScheme();
            if (scheme != null && !_isSchemeAllowed(allowedSchemes, scheme)) {
                return (Path) ctxt.handleWeirdStringValue(Path.class, value,
                        "scheme '%s' not allowed for Path deserialization (allowed: %s)",
                        scheme, _allowedSchemesDesc(allowedSchemes));
            }
            try {
                return Path.of(uri);
            } catch (FileSystemNotFoundException cause) {
                // Only reached for schemes that are allowed: retry look up using this
                // thread's context class loader, not system class loader that is used
                // by `Path.of()` (see [databind#2120])
                try {
                    for (FileSystemProvider provider : ServiceLoader.load(FileSystemProvider.class)) {
                        if (provider.getScheme().equalsIgnoreCase(scheme)) {
                            return provider.getPath(uri);
                        }
                    }
                    return (Path) ctxt.handleInstantiationProblem(Path.class, value, cause);
                } catch (ServiceConfigurationError | Exception e) {
                    // NOTE: `ServiceConfigurationError` is an `Error`, not `Exception`:
                    // thrown f.ex if module does not declare `uses` for provider
                    e.addSuppressed(cause);
                    return (Path) ctxt.handleInstantiationProblem(Path.class, value, e);
                }
            } catch (Exception e) {
                return (Path) ctxt.handleInstantiationProblem(Path.class, value, e);
            }
        }

        /**
         * Helper method for checking whether given non-{@code null} URI scheme is one
         * of allowed ones; comparison is case-insensitive, as per URI specification
         * (and as done by {@code java.nio.file.Path.of(URI)}).
         */
        private static boolean _isSchemeAllowed(Collection<String> allowedSchemes, String scheme) {
            // Common case of exact (usually lower-case) match first:
            if (allowedSchemes.contains(scheme)) {
                return true;
            }
            // and if no match, scan case-insensitively
            for (String allowed : allowedSchemes) {
                if (scheme.equalsIgnoreCase(allowed)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Helper method for constructing description of allowed schemes for
         * inclusion in exception message, like {@code ["file", "jar", "https"]}.
         */
        private static String _allowedSchemesDesc(Collection<String> allowedSchemes) {
            return allowedSchemes.stream()
                    .map(scheme -> "\"" + scheme + "\"")
                    .collect(Collectors.joining(", ", "[", "]"));
        }

        // @since 3.1
        private static class NioPathWindowsChecker {
            private static final boolean _isWindows;
            static {
                boolean isWindows = false;

                try {
                    isWindows = System.getProperty("os.name").startsWith("Windows");
                } catch (Exception e) { }
                _isWindows = isWindows;
            }

            public static boolean isWindows() {
                return _isWindows;
            }
        }
    }
}
