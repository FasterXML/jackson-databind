package tools.jackson.databind.util;

import java.math.BigDecimal;
import java.math.BigInteger;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Tests to verify that {@link StreamReadConstraints} a {@link TokenBuffer} was
 * built with are actually applied when buffered contents are replayed: they need
 * to be used by token-count validation inherited from {@code ParserMinimalBase},
 * and not just by the {@code streamReadConstraints()} accessor.
 */
public class TokenBufferReadConstraintsTest extends DatabindTestUtil
{
    private final static int MAX_TOKENS = 4;

    private final JsonFactory CONSTRAINED_F = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxTokenCount(MAX_TOKENS).build())
            .build();

    private final JsonFactory SCALE_LIMITED_F = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxBigDecimalScale(100).build())
            .build();

    // 10 tokens: START_ARRAY, 8 x VALUE_NUMBER_INT, END_ARRAY
    private TokenBuffer _constrainedBuffer() throws Exception
    {
        // Parser only used as carrier of constraints; never advanced, so that
        // only replay is measured against the limit
        try (JsonParser p = CONSTRAINED_F.createParser(ObjectReadContext.empty(), "0")) {
            TokenBuffer buf = new TokenBuffer(p, null);
            buf.writeStartArray();
            for (int i = 0; i < 8; ++i) {
                buf.writeNumber(i);
            }
            buf.writeEndArray();
            return buf;
        }
    }

    @Test
    void constraintsRetainedByAsParser() throws Exception
    {
        try (JsonParser p = _constrainedBuffer().asParser()) {
            assertEquals(MAX_TOKENS, p.streamReadConstraints().getMaxTokenCount());
        }
    }

    @Test
    void tokenCountEnforcedOnReplay() throws Exception
    {
        // Before fix: `ParserMinimalBase` got its (final) constraints from
        // `ObjectReadContext.empty()` -- that is, defaults, with no token limit --
        // so replay was effectively unconstrained
        try (JsonParser p = _constrainedBuffer().asParser()) {
            while (p.nextToken() != null) { }
            fail("Should not pass; should fail with token count limit of "+MAX_TOKENS);
        } catch (StreamConstraintsException e) {
            verifyException(e, "Token count");
        }
    }

    @Test
    void defaultConstraintsAllowSmallBuffer() throws Exception
    {
        // Sanity check: buffer with default constraints must not fail on a tiny doc
        TokenBuffer buf = TokenBuffer.forGeneration();
        buf.writeStartArray();
        for (int i = 0; i < 8; ++i) {
            buf.writeNumber(i);
        }
        buf.writeEndArray();
        try (JsonParser p = buf.asParser()) {
            int count = 0;
            while (p.nextToken() != null) { ++count; }
            assertEquals(10, count);
        }
    }

    // [databind#6488]: numbers copied from parser are buffered undecoded, so scale
    // needs to be checked when buffer decodes them
    @Test
    void bigDecimalScaleEnforcedForDeferred() throws Exception
    {
        try (JsonParser p = _scaleLimitedBuffer("1e101").asParser()) {
            p.nextToken();
            // Verify that value is indeed deferred
            assertInstanceOf(String.class, p.getNumberValueDeferred());
            verifyException(assertThrows(StreamConstraintsException.class, p::getDecimalValue),
                    "BigDecimal scale (-101) magnitude exceeds the maximum allowed (100");
        }
        try (JsonParser p = _scaleLimitedBuffer("1e101").forceUseOfBigDecimal(true).asParser()) {
            p.nextToken();
            verifyException(assertThrows(StreamConstraintsException.class, p::getNumberValue),
                    "BigDecimal scale (-101) magnitude exceeds the maximum allowed (100");
        }
        try (JsonParser p = _scaleLimitedBuffer("1e100").asParser()) {
            p.nextToken();
            assertEquals(new BigDecimal("1e100"), p.getDecimalValue());
        }
    }

    // [databind#6488]: limit only for `BigDecimal`s exposed, not internal conversions
    @Test
    void bigDecimalScaleNotEnforcedForOtherTypes() throws Exception
    {
        try (JsonParser p = _scaleLimitedBuffer("1e101").asParser()) {
            p.nextToken();
            assertEquals(1e101, p.getDoubleValue());
            assertEquals(1e101, p.getNumberValue());
            assertEquals(BigInteger.TEN.pow(101), p.getBigIntegerValue());
        }
        // 2^63 - 1: as `double` rounds up to 2^63, so `BigDecimal` is used internally
        final String maxLong = "9223372036854775807." + "0".repeat(101);
        try (JsonParser p = _scaleLimitedBuffer(maxLong).asParser()) {
            p.nextToken();
            assertEquals(Long.MAX_VALUE, p.getLongValue());
        }
    }

    // [databind#6488]: values never decoded from input are exempt
    @Test
    void bigDecimalScaleNotEnforcedForBigDecimal() throws Exception
    {
        final BigDecimal value = new BigDecimal("1e101");
        try (JsonParser src = SCALE_LIMITED_F.createParser(ObjectReadContext.empty(), "0")) {
            TokenBuffer buf = new TokenBuffer(src, null);
            buf.writeNumber(value);
            try (JsonParser p = buf.asParser()) {
                p.nextToken();
                assertEquals(value, p.getDecimalValue());
                assertEquals(value, p.getNumberValue());
            }
        }
    }

    private TokenBuffer _scaleLimitedBuffer(String json) throws Exception
    {
        try (JsonParser p = SCALE_LIMITED_F.createParser(ObjectReadContext.empty(), json)) {
            p.nextToken();
            TokenBuffer buf = new TokenBuffer(p, null);
            buf.copyCurrentEvent(p);
            return buf;
        }
    }
}
