package com.fasterxml.jackson.databind.deser.enums;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6654]: exception with a cause cycle thrown from a creator
public class EnumCreatorCauseCycle6654Test extends DatabindTestUtil
{
    enum CauseCycle6654 {
        A;

        @JsonCreator
        static CauseCycle6654 of(String s) {
            RuntimeException a = new RuntimeException("a");
            RuntimeException b = new RuntimeException("b", a);
            a.initCause(b);
            throw b;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testCreatorExceptionWithCauseCycle() throws Exception
    {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThrows(ValueInstantiationException.class,
                    () -> MAPPER.readValue(q("x"), CauseCycle6654.class));
        });
    }
}
