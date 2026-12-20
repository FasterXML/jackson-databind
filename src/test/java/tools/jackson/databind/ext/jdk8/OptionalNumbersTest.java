package tools.jackson.databind.ext.jdk8;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.AccessPattern;

import static org.junit.jupiter.api.Assertions.*;

public class OptionalNumbersTest
    extends DatabindTestUtil
{
    static class OptionalIntBean {
        public OptionalInt value;

        public OptionalIntBean() { value = OptionalInt.empty(); }
        OptionalIntBean(int v) {
           this(OptionalInt.of(v));
        }
        OptionalIntBean(OptionalInt v) {
            value = v;
        }
    }

    static class OptionalLongBean {
        public OptionalLong value;

        public OptionalLongBean() { value = OptionalLong.empty(); }
        OptionalLongBean(long v) {
            this(OptionalLong.of(v));
        }
        OptionalLongBean(OptionalLong v) {
            value = v;
        }
    }

    static class OptionalDoubleBean {
        public OptionalDouble value;

        public OptionalDoubleBean() { value = OptionalDouble.empty(); }
        OptionalDoubleBean(double v) {
            this(OptionalDouble.of(v));
        }
        OptionalDoubleBean(OptionalDouble v) {
            value = v;
        }
    }

    interface OptionalHolder { Object i(); }

    record OptionalIntHolder(String s, OptionalInt i) implements OptionalHolder { }
    record OptionalLongHolder(String s, OptionalLong i) implements OptionalHolder { }
    record OptionalDoubleHolder(String s, OptionalDouble i) implements OptionalHolder { }

    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectMapper MAPPER_WITHOUT_COERCION = MAPPER.rebuild()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();

    /*
    /**********************************************************
    /* Test methods, basic handling
    /**********************************************************
     */

    @Test
    public void testNullAbsentPresentAndInvalid() throws Exception
    {
        _verifyBasics(OptionalInt.class, OptionalInt[].class, OptionalInt.empty(), OptionalInt.of(5));
        _verifyBasics(OptionalLong.class, OptionalLong[].class,
                OptionalLong.empty(), OptionalLong.of(Long.MAX_VALUE));
        _verifyBasics(OptionalDouble.class, OptionalDouble[].class,
                OptionalDouble.empty(), OptionalDouble.of(Double.MIN_VALUE));
    }

    @Test
    public void testCoerceFromString() throws Exception
    {
        // should coerce from empty String too (by default)
        _verifyCoerce(OptionalInt.class, q("123"), OptionalInt.of(123), OptionalInt.empty());
        _verifyCoerce(OptionalLong.class, q("123"), OptionalLong.of(123L), OptionalLong.empty());
        _verifyCoerce(OptionalDouble.class, q("0.25"), OptionalDouble.of(0.25), OptionalDouble.empty());

        // and as bean properties
        assertEquals(OptionalInt.empty(),
                MAPPER.readValue(a2q("{'value':null}"), OptionalIntBean.class).value);
        assertEquals(OptionalInt.of(-37),
                MAPPER.readValue(a2q("{'value':'-37'}"), OptionalIntBean.class).value);
        assertEquals(OptionalLong.empty(),
                MAPPER.readValue(a2q("{'value':null}"), OptionalLongBean.class).value);
        assertEquals(OptionalLong.of(19L),
                MAPPER.readValue(a2q("{'value':'19'}"), OptionalLongBean.class).value);
        assertEquals(OptionalDouble.empty(),
                MAPPER.readValue(a2q("{'value':null}"), OptionalDoubleBean.class).value);
        assertEquals(OptionalDouble.of(0.5),
                MAPPER.readValue(a2q("{'value':'0.5'}"), OptionalDoubleBean.class).value);
    }

    private void _verifyBasics(Class<?> type, Class<?> arrayType, Object empty, Object present)
        throws Exception
    {
        assertEquals(empty, MAPPER.readValue("null", type));
        assertEquals(empty, MAPPER.readValue(MAPPER.writeValueAsString(empty), type));
        Object[] arr = (Object[]) MAPPER.readValue("[null]", arrayType);
        assertEquals(1, arr.length);
        assertEquals(empty, arr[0]);
        assertEquals(present, MAPPER.readValue(MAPPER.writeValueAsBytes(present), type));

        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("true", type));
        verifyException(e, "Cannot deserialize value of type `"+type.getName()+"`");
        verifyException(e, "from Boolean value (token");
        assertThrows(MismatchedInputException.class, () -> MAPPER.readValue("{}", type));
    }

    private void _verifyCoerce(Class<?> type, String json, Object expected, Object empty)
        throws Exception
    {
        assertEquals(expected, MAPPER.readValue(json, type));
        assertEquals(empty, MAPPER.readValue(q(""), type));
    }

    @Test
    public void testBoundaryValuesRoundTrip() throws Exception
    {
        for (int value : new int[] { Integer.MAX_VALUE, Integer.MIN_VALUE, 0 }) {
            String json = MAPPER.writeValueAsString(new OptionalIntBean(value));
            assertEquals(OptionalInt.of(value), MAPPER.readValue(json, OptionalIntBean.class).value);
        }
        for (long value : new long[] { Long.MAX_VALUE, Long.MIN_VALUE }) {
            String json = MAPPER.writeValueAsString(new OptionalLongBean(OptionalLong.of(value)));
            assertEquals(OptionalLong.of(value), MAPPER.readValue(json, OptionalLongBean.class).value);
        }
        for (double value : new double[] { Double.MAX_VALUE, Double.MIN_VALUE, 0.0 }) {
            String json = MAPPER.writeValueAsString(new OptionalDoubleBean(value));
            assertEquals(OptionalDouble.of(value), MAPPER.readValue(json, OptionalDoubleBean.class).value);
        }
        assertEquals(OptionalDouble.of(-0.0), MAPPER.readValue("-0.0", OptionalDouble.class));
    }

    @Test
    public void testSerializeFilter() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .changeDefaultPropertyInclusion(incl -> incl.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
        assertEquals(a2q("{'value':123}"), mapper.writeValueAsString(new OptionalIntBean(123)));
        assertEquals(a2q("{'value':123}"), mapper.writeValueAsString(new OptionalLongBean(123L)));
        assertEquals(a2q("{'value':1.5}"), mapper.writeValueAsString(new OptionalDoubleBean(1.5)));
        // absent is not strictly null so
        assertEquals(a2q("{'value':null}"), mapper.writeValueAsString(new OptionalIntBean()));
        assertEquals(a2q("{'value':null}"), mapper.writeValueAsString(new OptionalLongBean()));
        assertEquals(a2q("{'value':null}"), mapper.writeValueAsString(new OptionalDoubleBean()));

        // however:
        mapper = jsonMapperBuilder()
                .changeDefaultPropertyInclusion(incl -> incl.withValueInclusion(JsonInclude.Include.NON_ABSENT))
                .build();
        assertEquals(a2q("{'value':456}"), mapper.writeValueAsString(new OptionalIntBean(456)));
        assertEquals(a2q("{'value':456}"), mapper.writeValueAsString(new OptionalLongBean(456L)));
        assertEquals(a2q("{'value':2.5}"), mapper.writeValueAsString(new OptionalDoubleBean(2.5)));
        assertEquals(a2q("{}"), mapper.writeValueAsString(new OptionalIntBean()));
        assertEquals(a2q("{}"), mapper.writeValueAsString(new OptionalLongBean()));
        assertEquals(a2q("{}"), mapper.writeValueAsString(new OptionalDoubleBean()));
    }

    @Test
    public void testUnwrapSingleValueArrays() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .build();
        assertEquals(OptionalInt.of(42), mapper.readValue("[42]", OptionalInt.class));
        assertEquals(OptionalLong.of(99L), mapper.readValue("[99]", OptionalLong.class));
        assertEquals(OptionalDouble.of(3.14), mapper.readValue("[3.14]", OptionalDouble.class));

        // but not by default
        assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("[42]", OptionalInt.class));
        assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("[99]", OptionalLong.class));
        assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("[3.14]", OptionalDouble.class));
    }

    @Test
    public void testCoerceBetweenIntegralAndFloatingPoint() throws Exception
    {
        assertEquals(OptionalInt.of(2), MAPPER.readValue("2.0", OptionalInt.class));
        assertEquals(OptionalLong.of(3L), MAPPER.readValue("3.0", OptionalLong.class));
        assertEquals(OptionalDouble.of(42.0), MAPPER.readValue("42", OptionalDouble.class));
    }

    /*
    /**********************************************************
    /* Test methods, OptionalDouble
    /**********************************************************
     */

    @Test
    public void testOptionalDoubleInArraySpecialValues() throws Exception
    {
        OptionalDouble[] actual = MAPPER.readValue(
                "[null,\"NaN\",\"Infinity\",\"-Infinity\",1,\"2\"]",
                OptionalDouble[].class);
        OptionalDouble[] expected = new OptionalDouble[] {
                OptionalDouble.empty(),
                OptionalDouble.of(Double.NaN),
                OptionalDouble.of(Double.POSITIVE_INFINITY),
                OptionalDouble.of(Double.NEGATIVE_INFINITY),
                OptionalDouble.of(1D),
                OptionalDouble.of(2D)
        };
        assertArrayEquals(expected, actual);

        // and as root values
        assertEquals(OptionalDouble.of(Double.NaN), MAPPER.readValue(q("NaN"), OptionalDouble.class));
        assertEquals(OptionalDouble.of(Double.POSITIVE_INFINITY),
                MAPPER.readValue(q("Infinity"), OptionalDouble.class));
        assertEquals(OptionalDouble.of(Double.NEGATIVE_INFINITY),
                MAPPER.readValue(q("-Infinity"), OptionalDouble.class));
    }

    @Test
    public void testOptionalDoubleSpecialValuesWithoutCoercion() throws Exception
    {
        OptionalDouble[] actual = MAPPER_WITHOUT_COERCION.readValue(
                a2q("[null,'NaN','Infinity','-Infinity',1]"),
                OptionalDouble[].class);
        OptionalDouble[] expected = new OptionalDouble[] {
                OptionalDouble.empty(),
                OptionalDouble.of(Double.NaN),
                OptionalDouble.of(Double.POSITIVE_INFINITY),
                OptionalDouble.of(Double.NEGATIVE_INFINITY),
                OptionalDouble.of(1D)
        };
        assertArrayEquals(expected, actual);

        // but quoted regular numbers are not accepted
        assertThrows(MismatchedInputException.class,
                () -> MAPPER_WITHOUT_COERCION.readValue(a2q("['1']"), OptionalDouble[].class));

        // and same for bean properties
        final String[] inputs = { "null", "'NaN'", "'Infinity'", "'-Infinity'" };
        for (int i = 0; i < inputs.length; ++i) {
            String json = inputs[i];
            OptionalDoubleBean bean = MAPPER_WITHOUT_COERCION.readValue(
                    a2q("{'value':"+json+"}"), OptionalDoubleBean.class);
            assertEquals(expected[i], bean.value, "Input: "+json);
        }
    }

    /*
    /**********************************************************
    /* Test methods, null access pattern (databind#6437)
    /**********************************************************
     */

    // [databind#6437]: empty OptionalInt/Long/Double are non-null constants
    @Test
    public void optionalNumberNullAccessPattern() throws Exception {
        _verifyConstantNull(OptionalInt.class, OptionalInt.empty(), OptionalIntHolder.class);
        _verifyConstantNull(OptionalLong.class, OptionalLong.empty(), OptionalLongHolder.class);
        _verifyConstantNull(OptionalDouble.class, OptionalDouble.empty(), OptionalDoubleHolder.class);
    }
    private void _verifyConstantNull(Class<?> type, Object empty,
            Class<? extends OptionalHolder> holderType) throws Exception
    {
        DeserializationContext ctxt = MAPPER._deserializationContext();
        ValueDeserializer<Object> deser = ctxt.findRootValueDeserializer(
                ctxt.constructType(type));

        assertEquals(AccessPattern.CONSTANT, deser.getNullAccessPattern());
        assertEquals(AccessPattern.CONSTANT, deser.getEmptyAccessPattern());
        assertEquals(empty, deser.getNullValue(ctxt));
        assertEquals(empty, deser.getAbsentValue(ctxt));
        assertEquals(empty, deser.getEmptyValue(ctxt));
        // CONSTANT providers may be called without context
        assertEquals(empty, deser.getNullValue(null));
        assertEquals(empty, deser.getAbsentValue(null));

        assertEquals(empty, MAPPER.readValue("null", type));
        assertEquals(empty, MAPPER.readValue("""
                {"s":"x"}
                """, holderType).i());
        assertEquals(empty, MAPPER.readValue("""
                {"s":"x","i":null}
                """, holderType).i());
    }
}
