package tools.jackson.databind.ext.javatime;

import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.*;

public class TestDecimalUtils extends DateTimeTestBase
{
    @Test
    public void testToDecimal01()
    {
        String decimal = DecimalUtils.toDecimal(0, 0);
        assertEquals(NO_NANOSECS_SER, decimal, "The returned decimal is not correct.");

        decimal = DecimalUtils.toDecimal(15, 72);
        assertEquals("15.000000072", decimal, "The returned decimal is not correct.");

        decimal = DecimalUtils.toDecimal(19827342231L, 192837465);
        assertEquals("19827342231.192837465", decimal, "The returned decimal is not correct.");

        decimal = DecimalUtils.toDecimal(19827342231L, 0);
        assertEquals("19827342231"+NO_NANOSECS_SUFFIX, decimal,
                "The returned decimal is not correct.");

        decimal = DecimalUtils.toDecimal(19827342231L, 999888000);
        assertEquals("19827342231.999888000", decimal,
                "The returned decimal is not correct.");

        decimal = DecimalUtils.toDecimal(-22704862, 599000000);
        assertEquals("-22704862.599000000", decimal,
                "The returned decimal is not correct.");
    }

    private void checkExtractNanos(long expectedSeconds, int expectedNanos, BigDecimal decimal)
    {
        long seconds = decimal.longValue();
        assertEquals(expectedSeconds, seconds, "The second part is not correct for "+decimal);
    }

    // (seconds, nanos, decimal) test cases shared by extraction tests
    private final static Object[][] EXTRACT_CASES = {
            { 0L, 0, "0" },
            { 15L, 72, "15.000000072" },
            { 15L, 720000000, "15.72" },
            { 19827342231L, 192837465, "19827342231.192837465" },
            { 19827342231L, 0, "19827342231" },
            { 19827342231L, 999999999, "19827342231.999999999" },
    };

    @Test
    public void testExtractNanosecondDecimal()
    {
        for (Object[] c : EXTRACT_CASES) {
            checkExtractNanos((Long) c[0], (Integer) c[1], new BigDecimal((String) c[2]));
        }
    }

    private void checkExtractSecondsAndNanos(long expectedSeconds, int expectedNanos, BigDecimal decimal)
    {
        DecimalUtils.extractSecondsAndNanos(decimal, (Long s, Integer ns) -> {
            assertEquals(expectedSeconds, s.longValue(), "The second part is not correct for "+decimal);
            assertEquals(expectedNanos, ns.intValue(), "The nanosecond part is not correct for "+decimal);
            return null;
        }, true);
    }

    @Test
    public void testExtractSecondsAndNanos()
    {
        for (Object[] c : EXTRACT_CASES) {
            checkExtractSecondsAndNanos((Long) c[0], (Integer) c[1], new BigDecimal((String) c[2]));
        }
        // and from negative BigDecimal
        checkExtractSecondsAndNanos(-22704862L, 599000000, new BigDecimal("-22704862.599000000"));
    }

    @Timeout(value = 100, unit = TimeUnit.MILLISECONDS)
    @Test
    public void testExtractSecondsAndNanos07()
    {
        BigDecimal value = new BigDecimal("1e-10000000");
        checkExtractSecondsAndNanos(0L, 0, value);
    }

    // Very large positive exponents must also be handled quickly; used to result in zero
    @Timeout(value = 100, unit = TimeUnit.MILLISECONDS)
    @Test
    public void extractSecondsAndNanosLargePositiveExponents()
    {
        _verifyOutOfRange("1e10000000");
        _verifyOutOfRange("-1e10000000");
        // `precision() - scale()` would overflow `int` here
        _verifyOutOfRange("1e2147483638");
        _verifyOutOfRange("-1e2147483638");
    }

    // Zero is zero, whatever its exponent
    @Test
    public void extractSecondsAndNanosZeroWithExponent()
    {
        checkExtractSecondsAndNanos(0L, 0, new BigDecimal("0E+20"));
        checkExtractSecondsAndNanos(0L, 0, new BigDecimal("-0E+100"));
        checkExtractSecondsAndNanos(0L, 0, new BigDecimal("0E-20"));
    }

    @Test
    public void extractSecondsAndNanosAtLongBounds()
    {
        checkExtractSecondsAndNanos(Long.MAX_VALUE, 999000000,
                new BigDecimal(Long.MAX_VALUE + ".999"));
        checkExtractSecondsAndNanos(Long.MIN_VALUE, 0, new BigDecimal(Long.MIN_VALUE + ".0"));
    }

    // Seconds outside of `long` range used to keep only the lower 64 bits
    @Test
    public void extractSecondsAndNanosOutOfLongRange()
    {
        _verifyOutOfRange("9223372036854775808");
        _verifyOutOfRange("-9223372036854775809.5");
        _verifyOutOfRange("18446744073709551617.5");
        _verifyOutOfRange("1e19");
        _verifyOutOfRange("1e63");
        _verifyOutOfRange("1e64");
    }

    private void _verifyOutOfRange(String input)
    {
        assertThrows(ArithmeticException.class,
                () -> DecimalUtils.extractSecondsAndNanos(new BigDecimal(input),
                        (s, n) -> s, false),
                input);
    }
}
