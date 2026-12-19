package tools.jackson.databind.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @since 3.2
 */
public class NumberUtilTest
{
    @Test
    public void testValidIntegers() {
        assertTrue(NumberUtil.isValidJDKIntNumber("0"));
        assertTrue(NumberUtil.isValidJDKIntNumber("1"));
        assertTrue(NumberUtil.isValidJDKIntNumber("42"));
        assertTrue(NumberUtil.isValidJDKIntNumber("1234567890"));

        assertTrue(NumberUtil.isValidJDKIntNumber("007"));
        assertTrue(NumberUtil.isValidJDKIntNumber("00"));

        assertTrue(NumberUtil.isValidJDKIntNumber("-1"));
        assertTrue(NumberUtil.isValidJDKIntNumber("+1"));
        assertTrue(NumberUtil.isValidJDKIntNumber("-0"));
        assertTrue(NumberUtil.isValidJDKIntNumber("+42"));
        assertTrue(NumberUtil.isValidJDKIntNumber("-1234567890"));
    }

    @Test
    public void testInvalidIntegers() {
        assertFalse(NumberUtil.isValidJDKIntNumber(""));
        assertFalse(NumberUtil.isValidJDKIntNumber("-"));
        assertFalse(NumberUtil.isValidJDKIntNumber("+"));

        assertFalse(NumberUtil.isValidJDKIntNumber("abc"));
        assertFalse(NumberUtil.isValidJDKIntNumber("12a"));
        assertFalse(NumberUtil.isValidJDKIntNumber("a12"));
        assertFalse(NumberUtil.isValidJDKIntNumber("NOT_A_NUMBER"));

        assertFalse(NumberUtil.isValidJDKIntNumber("1.0"));
        assertFalse(NumberUtil.isValidJDKIntNumber("3.14"));
        assertFalse(NumberUtil.isValidJDKIntNumber("1e10"));
        assertFalse(NumberUtil.isValidJDKIntNumber("1E10"));

        assertFalse(NumberUtil.isValidJDKIntNumber(" 1"));
        assertFalse(NumberUtil.isValidJDKIntNumber("1 "));
        assertFalse(NumberUtil.isValidJDKIntNumber(" "));
        assertFalse(NumberUtil.isValidJDKIntNumber("1,000"));
    }
}
