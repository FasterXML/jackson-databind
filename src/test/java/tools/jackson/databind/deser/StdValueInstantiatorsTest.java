package tools.jackson.databind.deser;

import java.math.BigInteger;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.ValueInstantiationException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

// [databind#2978]
public class StdValueInstantiatorsTest
    extends DatabindTestUtil
{
    static class A {
        final int creatorType;
        
        A(int value) {
            this.creatorType = 1;
        }
        
        A(long value) {
            this.creatorType = 2;
        }
        
        A(BigInteger value) {
            this.creatorType = 3;
        }
        
        A(double value) {
            this.creatorType = 4;
        }
    }

    static class B {
        final int creatorType;
        
        B(long value) {
            this.creatorType = 2;
        }
        
        B(BigInteger value) {
            this.creatorType = 3;
        }
        
        B(double value) {
            this.creatorType = 4;
        }
    }

    static class C {
        final int creatorType;
        
        C(BigInteger value) {
            this.creatorType = 3;
        }
        
        C(double value) {
            this.creatorType = 4;
        }
    }

    static final class D {
        
        D(double value) {
            throw new IllegalArgumentException("boo");
        }
    }

    static class A2 {
        final int creatorType;
        
        A2(int value) {
            this.creatorType = 1;
        }
        
        A2(long value) {
            this.creatorType = 2;
        }
        
        A2(BigInteger value) {
            this.creatorType = 3;
        }
        
        A2(double value) {
            this.creatorType = 4;
        }
    }

    static class B2 {
        final int creatorType;
        
        B2(BigInteger value) {
            this.creatorType = 3;
        }
        
        B2(double value) {
            this.creatorType = 4;
        }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    private static final long LONG_TEST_VALUE = 12345678901L;

    static class Stuff {
        final double value;
        
        Stuff(double value) {
            this.value = value;
        }
    }

    @Test
    public void testJsonIntegerOrLongToDouble() throws Exception {
        Stuff a = MAPPER.readValue("5", Stuff.class);
        assertEquals(5, a.value);

        assertTrue(LONG_TEST_VALUE > Integer.MAX_VALUE);
        a = MAPPER.readValue(String.valueOf(LONG_TEST_VALUE), Stuff.class);
        assertEquals(LONG_TEST_VALUE, a.value);
    }

    @Test
    public void testJsonIntegralCreatorPreference() throws Exception {
        // JSON int: int > long > BigInteger
        assertEquals(1, MAPPER.readValue("5", A.class).creatorType);
        assertEquals(2, MAPPER.readValue("5", B.class).creatorType);
        assertEquals(3, MAPPER.readValue("5", C.class).creatorType);

        // JSON long: long > BigInteger
        final String longJson = String.valueOf(LONG_TEST_VALUE);
        assertEquals(2, MAPPER.readValue(longJson, A2.class).creatorType);
        assertEquals(3, MAPPER.readValue(longJson, B2.class).creatorType);
    }

    @Test
    public void testJsonIntegralIntoDoubleConstructorThrows() throws Exception {
        for (String json : new String[] { "5", String.valueOf(LONG_TEST_VALUE) }) {
            ValueInstantiationException e = assertThrows(ValueInstantiationException.class,
                    () -> MAPPER.readValue(json, D.class));
            assertInstanceOf(IllegalArgumentException.class, e.getCause());
            assertEquals("boo", e.getCause().getMessage());
        }
    }
}
