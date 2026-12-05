package tools.jackson.databind.deser.jdk;

import java.util.Arrays;
import java.util.UUID;

import tools.jackson.core.Base64Variants;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JacksonStdImpl;
import tools.jackson.databind.deser.std.FromStringDeserializer;
import tools.jackson.databind.exc.InvalidFormatException;

@JacksonStdImpl
public class UUIDDeserializer extends FromStringDeserializer<UUID>
{
    private static final int HEX_ARRAY_LEN = 128;
    protected static final int[] HEX_DIGITS = new int[HEX_ARRAY_LEN];

    static {
        Arrays.fill(HEX_DIGITS, -1);
        for (int i = 0; i < 10; ++i) { HEX_DIGITS['0' + i] = i; }
        for (int i = 0; i < 6; ++i) {
            HEX_DIGITS['a' + i] = 10 + i;
            HEX_DIGITS['A' + i] = 10 + i;
        }
    }

    public UUIDDeserializer() { super(UUID.class); }

    @Override // since 2.12
    public Object getEmptyValue(DeserializationContext ctxt) {
        return new UUID(0L, 0L);
    }

    /**
     * Decodes the standard 36-char representation directly from parser's text
     * buffer when possible, to avoid constructing a {@code String}; all other
     * values (and invalid ones) are handled by {@link #_deserialize}.
     *<p>
     * NOTE: optimization is only used by this exact class, not sub-classes,
     * since they may override {@link #_deserialize}: sub-classes always decode
     * from {@code String}.
     */
    @Override
    public UUID deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException
    {
        if (p.hasToken(JsonToken.VALUE_STRING) && p.hasStringCharacters()
                && (getClass() == UUIDDeserializer.class)
                && (p.getStringLength() == 36)) {
            UUID result = _fromChars(p.getStringCharacters(), p.getStringOffset());
            if (result != null) {
                return result;
            }
            // anything invalid is left for regular handling to report
        }
        return super.deserialize(p, ctxt);
    }

    @Override
    protected UUID _deserialize(String id, DeserializationContext ctxt) throws JacksonException
    {
        // Adapted from java-uuid-generator (https://github.com/cowtowncoder/java-uuid-generator)
        // which is 5x faster than UUID.fromString(value), as oper "ManualReadPerfWithUUID"
        if (id.length() != 36) {
            // 14-Sep-2013, tatu: One trick we do allow, Base64-encoding, since we know
            //   length it must have...
            if (id.length() == 24) {
                // 20-Feb-2024, tatu: As per [databind#4394] need to massage a bit first:
                id = convertFromUrlSafe(id);
                byte[] stuff = Base64Variants.getDefaultVariant().decode(id);
                return _fromBytes(stuff, ctxt);
            }

            // support for Base64Url encoding (without padding)
            if (id.length() == 22) {
                // 20-Feb-2024, tatu: As per [databind#4394] need to massage a bit first:
                id = convertToUrlSafe(id);
                byte[] stuff = Base64Variants.MODIFIED_FOR_URL.decode(id);
                return _fromBytes(stuff, ctxt);
            }
            return _badFormat(id, ctxt);
        }

        // verify hyphens first:
        if ((id.charAt(8) != '-') || (id.charAt(13) != '-')
                || (id.charAt(18) != '-') || (id.charAt(23) != '-')) {
            return _badFormat(id, ctxt);
        }
        long l1 = intFromChars(id, 0, ctxt);
        l1 <<= 32;
        long l2 = ((long) shortFromChars(id, 9, ctxt)) << 16;
        l2 |= shortFromChars(id, 14, ctxt);
        long hi = l1 + l2;

        int i1 = (shortFromChars(id, 19, ctxt) << 16) | shortFromChars(id, 24, ctxt);
        l1 = i1;
        l1 <<= 32;
        l2 = intFromChars(id, 28, ctxt);
        l2 = (l2 << 32) >>> 32; // sign removal, Java-style. Ugh.
        long lo = l1 | l2;

        return new UUID(hi, lo);
    }

    @Override
    protected UUID _deserializeEmbedded(Object ob, DeserializationContext ctxt) throws JacksonException
    {
        if (ob instanceof byte[] byteArray) {
            return _fromBytes(byteArray, ctxt);
        }
        return super._deserializeEmbedded(ob, ctxt);
    }

    /**
     * @return UUID decoded from standard 36-char representation at given offset;
     *   or {@code null} if content is not valid
     *
     * @since 3.4
     */
    private static UUID _fromChars(char[] buf, int offset)
    {
        if ((buf[offset + 8] != '-') || (buf[offset + 13] != '-')
                || (buf[offset + 18] != '-') || (buf[offset + 23] != '-')) {
            return null;
        }
        final long timeLow = _hexFromChars(buf, offset, 8);
        final long timeMid = _hexFromChars(buf, offset + 9, 4);
        final long timeHi = _hexFromChars(buf, offset + 14, 4);
        final long clockSeq = _hexFromChars(buf, offset + 19, 4);
        final long node = _hexFromChars(buf, offset + 24, 12);
        // any invalid one is negative
        if ((timeLow | timeMid | timeHi | clockSeq | node) < 0L) {
            return null;
        }
        return new UUID((timeLow << 32) | (timeMid << 16) | timeHi,
                (clockSeq << 48) | node);
    }

    // @return Value of given number (at most 15) of hex digits; or -1 if any is not one
    private static long _hexFromChars(char[] buf, int offset, int count)
    {
        long result = 0L;
        for (final int end = offset + count; offset < end; ++offset) {
            final char c = buf[offset];
            final int digit;
            if ((c >= HEX_ARRAY_LEN) || ((digit = HEX_DIGITS[c]) < 0)) {
                return -1L;
            }
            result = (result << 4) | digit;
        }
        return result;
    }

    private UUID _badFormat(String uuidStr, DeserializationContext ctxt)
        throws JacksonException
    {
        return (UUID) ctxt.handleWeirdStringValue(handledType(), uuidStr,
                "UUID has to be represented by standard 36-char representation");
    }

    int intFromChars(String str, int index, DeserializationContext ctxt) {
        return (byteFromChars(str, index, ctxt) << 24)
                + (byteFromChars(str, index+2, ctxt) << 16)
                + (byteFromChars(str, index+4, ctxt) << 8)
                + byteFromChars(str, index+6, ctxt);
    }

    int shortFromChars(String str, int index, DeserializationContext ctxt) {
        return (byteFromChars(str, index, ctxt) << 8) + byteFromChars(str, index+2, ctxt);
    }

    int byteFromChars(String str, int index, DeserializationContext ctxt)
    {
        final char c1 = str.charAt(index);
        final char c2 = str.charAt(index+1);

        if (c1 < HEX_ARRAY_LEN && c2 < HEX_ARRAY_LEN) {
            int hex = (HEX_DIGITS[c1] << 4) | HEX_DIGITS[c2];
            if (hex >= 0) {
                return hex;
            }
        }
        if (c1 >= HEX_ARRAY_LEN || HEX_DIGITS[c1] < 0) {
            return _badChar(str, index, ctxt, c1);
        }
        return _badChar(str, index+1, ctxt, c2);
    }

    int _badChar(String uuidStr, int index, DeserializationContext ctxt, char c) {
        // 15-May-2016, tatu: Ideally should not throw, but call `handleWeirdStringValue`...
        //   however, control flow is gnarly here, so for now just throw
        char ch = Character.isISOControl(c) ? '?' : c;
        throw ctxt.weirdStringException(uuidStr, handledType(),
                "Non-hex character '%c' (value 0x%s), not valid for UUID String".formatted(
                        ch, Integer.toHexString(c)));
    }

    private UUID _fromBytes(byte[] bytes, DeserializationContext ctxt) {
        if (bytes.length != 16) {
            throw InvalidFormatException.from(ctxt.getParser(),
                    "Can only construct UUIDs from byte[16]; got "+bytes.length+" bytes",
                    bytes, handledType());
        }
        return new UUID(_long(bytes, 0), _long(bytes, 8));
    }

    private String convertToUrlSafe(String base64) {
        return base64
            .replace('+', '-')
            .replace('/', '_');
    }

    private String convertFromUrlSafe(String base64) {
        return base64
            .replace('-', '+')
            .replace('_', '/');
    }

    private static long _long(byte[] b, int offset) {
        long l1 = ((long) _int(b, offset)) << 32;
        long l2 = _int(b, offset+4);
        // faster to just do it than check if it has sign
        l2 = (l2 << 32) >>> 32; // to get rid of sign
        return l1 | l2;
    }

    private static int _int(byte[] b, int offset) {
        return (b[offset] << 24) | ((b[offset+1] & 0xFF) << 16) | ((b[offset+2] & 0xFF) << 8) | (b[offset+3] & 0xFF);
    }
}