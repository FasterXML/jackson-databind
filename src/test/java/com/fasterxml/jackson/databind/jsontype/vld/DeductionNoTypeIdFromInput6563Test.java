package com.fasterxml.jackson.databind.jsontype.vld;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6563]: Deduction must never accept type ids from input
// (like class name in "wrapper array"), not even of registered subtypes
public class DeductionNoTypeIdFromInput6563Test extends DatabindTestUtil
{
    static class Point { public int x; }

    // Not registered as a subtype
    static class Unregistered { public int x; }

    static class Holder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
        @JsonSubTypes(@JsonSubTypes.Type(Point.class))
        public Object shape;
    }

    static class DefaultImplHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION, defaultImpl = Point.class)
        public Object shape;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void deductionStillWorks() throws Exception {
        Holder h = MAPPER.readValue(a2q("{'shape':{'x':3}}"), Holder.class);
        assertEquals(3, assertInstanceOf(Point.class, h.shape).x);
    }

    @Test
    public void classNameFromInputRejected() {
        for (Class<?> type : new Class<?>[] { Unregistered.class, Point.class }) {
            InvalidTypeIdException e = assertThrows(InvalidTypeIdException.class,
                    () -> MAPPER.readValue(wrapperArrayJson(type), Holder.class));
            verifyException(e, "Unexpected input");
        }
    }

    // With `defaultImpl`, Array is passed to it as-is: no type id read
    @Test
    public void classNameFromInputIgnoredWithDefaultImpl() {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(wrapperArrayJson(Unregistered.class), DefaultImplHolder.class));
        assertEquals(Point.class, e.getTargetType());
    }

    private String wrapperArrayJson(Class<?> type) {
        return a2q("{'shape':['"+type.getName()+"',{'x':3}]}");
    }
}
