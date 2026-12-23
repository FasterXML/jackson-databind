package tools.jackson.databind.node;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.exc.JsonNodeException;
import tools.jackson.databind.ser.std.StdSerializer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;

public class POJONodeTest extends NodeTestBase
{
    @JsonSerialize(using = CustomSer.class)
    public static class Data {
        public String aStr;
    }

    public static class CustomSer extends StdSerializer<Data> {
        public CustomSer() {
            super(Data.class);
        }

        @Override
        public void serialize(Data value, JsonGenerator gen, SerializationContext provider)
        {
            String attrStr = (String) provider.getAttribute("myAttr");
            gen.writeStartObject();
            gen.writeStringProperty("aStr", "The value is: " + (attrStr == null ? "NULL" : attrStr));
            gen.writeEndObject();
        }
    }

    final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testPOJONodeCustomSer() throws Exception
    {
      Data data = new Data();
      data.aStr = "Hello";

      Map<String, Object> mapTest = new HashMap<>();
      mapTest.put("data", data);

      ObjectNode treeTest = MAPPER.createObjectNode();
      treeTest.putPOJO("data", data);

      final String EXP = "{\"data\":{\"aStr\":\"The value is: Hello!\"}}";

      String mapOut = MAPPER.writer().withAttribute("myAttr", "Hello!").writeValueAsString(mapTest);
      assertEquals(EXP, mapOut);

      String treeOut = MAPPER.writer().withAttribute("myAttr", "Hello!").writeValueAsString(treeTest);
      assertEquals(EXP, treeOut);
    }

    // [databind#3262]: The issue is that
    // `JsonNode.toString()` will use internal "default" ObjectMapper which
    // does not (and cannot) have modules for external datatypes, such as
    // Java 8 Date/Time types. So we'll catch IOException/RuntimeException for
    // POJONode, produce something like "[ERROR: (type) [msg]" StringNode for that case?
    @Test
    public void testAddJava8DateAsPojo() throws Exception
    {
        LocalDateTime dt = LocalDateTime.parse("2025-03-31T12:00");
        JsonNode node = MAPPER.createObjectNode().putPOJO("test", dt);
        String json = node.toString();
        assertNotNull(json);

        JsonNode result = MAPPER.readTree(json);
        String msg = result.path("test").asString();
        assertEquals(dt, LocalDateTime.parse(msg));
    }

    @Test
    public void testAsBoolean() {
        assertThat(new POJONode(null).asBoolean()).isFalse();
        assertThat(new POJONode(Boolean.TRUE).asBoolean()).isTrue();
        assertThat(new POJONode(Boolean.FALSE).asBoolean()).isFalse();
        assertThatThrownBy(() -> new POJONode(new Data()).asBoolean())
                .isInstanceOf(JsonNodeException.class)
                .hasMessage("'POJONode' method `asBoolean()` cannot coerce value"
                        + " {POJO of type `tools.jackson.databind.node.POJONodeTest$Data`} to `boolean`: value type not coercible");

        // with default value
        assertThat(new POJONode(null).asBoolean(true)).isTrue();
        assertThat(new POJONode(Boolean.TRUE).asBoolean(false)).isTrue();
        assertThat(new POJONode(Boolean.FALSE).asBoolean(true)).isFalse();
        assertThat(new POJONode(new Data()).asBoolean(true)).isTrue();

        // as Optional
        assertThat(new POJONode(null).asBooleanOpt()).isNotPresent();
        assertThat(new POJONode(Boolean.TRUE).asBooleanOpt()).hasValue(Boolean.TRUE);
        assertThat(new POJONode(Boolean.FALSE).asBooleanOpt()).hasValue(Boolean.FALSE);
        assertThat(new POJONode(new Data()).asBooleanOpt()).isNotPresent();
    }

    @Test
    public void testAsString() {
        // [databind#5583]: as of 3.1, POJONode(null).asString() returns "" like NullNode
        assertThat(new POJONode(null).asString()).isEqualTo("");
        assertThat(new POJONode("test").asString()).isEqualTo("test");
        assertThatThrownBy(() -> new POJONode(new Data()).asString())
                .isInstanceOf(JsonNodeException.class)
                .hasMessage("'POJONode' method `asString()` cannot coerce value"
                        + " {POJO of type `tools.jackson.databind.node.POJONodeTest$Data`} to `java.lang.String`: value type not coercible");

        // with default value
        assertThat(new POJONode(null).asString("fallback")).isEqualTo("fallback");
        assertThat(new POJONode("test").asString("fallback")).isEqualTo("test");
        assertThat(new POJONode(new Data()).asString("fallback")).isEqualTo("fallback");

        // as Optional
        assertThat(new POJONode(null).asStringOpt()).isNotPresent();
        assertThat(new POJONode("test").asStringOpt()).hasValue("test");
        assertThat(new POJONode(new Data()).asStringOpt()).isNotPresent();
    }

    @Test
    public void testAsShort() {
        _verifyNumberAccessors("asShort", "short", (short) 0, (short) 10, (short) 99, (short) 99,
                POJONode::asShort, POJONode::asShort, POJONode::asShortOpt);
    }

    @Test
    public void testAsInt() {
        _verifyNumberAccessors("asInt", "int", 0, 10, 99, 99,
                POJONode::asInt, POJONode::asInt, n -> _opt(n.asIntOpt()));
    }

    @Test
    public void testAsLong() {
        _verifyNumberAccessors("asLong", "long", 0L, 10L, 99L, 99L,
                POJONode::asLong, POJONode::asLong, n -> _opt(n.asLongOpt()));
        assertThat(new POJONode(33.3f).asLong()).isEqualTo(33L);

        assertThatThrownBy(() -> new POJONode((float) Long.MAX_VALUE * 2.0f).asLong())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("'POJONode' method `asLong()` cannot convert value")
                .hasMessageContaining("value not in 64-bit `long` range")
                ;

        final double bigD = (double) Long.MAX_VALUE * 2.0;
        assertThatThrownBy(() -> new POJONode(bigD).asLong())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("'POJONode' method `asLong()` cannot convert value")
                .hasMessageContaining("value not in 64-bit `long` range")
                ;

        assertThatThrownBy(() -> new POJONode(BigDecimal.valueOf(bigD)).asLong())
            .isInstanceOf(JsonNodeException.class)
            .hasMessageContaining("'POJONode' method `asLong()` cannot convert value")
            .hasMessageContaining("value not in 64-bit `long` range")
            ;
    }

    @Test
    public void testAsBigInteger() {
        final BigInteger exp = BigInteger.valueOf(99);
        _verifyNumberAccessors("asBigInteger", "java.math.BigInteger",
                BigInteger.ZERO, BigInteger.TEN, exp, exp,
                POJONode::asBigInteger, POJONode::asBigInteger, POJONode::asBigIntegerOpt);
    }

    @Test
    public void testAsFloat() {
        _verifyNumberAccessors("asFloat", "float", 0.0f, 10.0f, 99f, 99.99f,
                POJONode::asFloat, POJONode::asFloat, POJONode::asFloatOpt);
    }

    @Test
    public void testAsDouble() {
        _verifyNumberAccessors("asDouble", "double", 0.0D, 10.42D, 99D, 99.99D,
                POJONode::asDouble, POJONode::asDouble, n -> _opt(n.asDoubleOpt()));
    }

    @Test
    public void testAsDecimal() {
        _verifyNumberAccessors("asDecimal", "java.math.BigDecimal",
                BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.valueOf(99), BigDecimal.valueOf(99.99),
                POJONode::asDecimal, POJONode::asDecimal, POJONode::asDecimalOpt);
    }

    // Number values that coerce to 99 (integral types) or 99.99 (floating-point types)
    private final static Object[] NUMBERS_99 = { 99.99D, 99L, 99, (short) 99, (byte) 99,
            BigInteger.valueOf(99), BigDecimal.valueOf(99.99) };

    /**
     * Verifies plain, default-value and {@code Optional}-returning numeric accessors
     * for null, {@link #NUMBERS_99} and non-coercible POJO values.
     *
     * @param expIntegral Expected value for integral input and integral target types
     * @param expFP Expected value for floating-point input ({@code 99.99})
     */
    private <T> void _verifyNumberAccessors(String method, String targetType,
            T zero, T defaultValue, T expIntegral, T expFP,
            Function<POJONode, T> plain, BiFunction<POJONode, T, T> withDefault,
            Function<POJONode, Optional<T>> opt)
    {
        POJONode nullNode = new POJONode(null);
        assertThat(plain.apply(nullNode)).isEqualTo(zero);
        assertThat(withDefault.apply(nullNode, defaultValue)).isEqualTo(defaultValue);
        assertThat(opt.apply(nullNode)).isNotPresent();

        for (Object input : NUMBERS_99) {
            final T exp = (input instanceof Double || input instanceof BigDecimal) ? expFP : expIntegral;
            final String desc = method+"() for "+input.getClass().getSimpleName()+" "+input;
            POJONode n = new POJONode(input);
            assertThat(plain.apply(n)).as(desc).isEqualTo(exp);
            assertThat(withDefault.apply(n, defaultValue)).as(desc).isEqualTo(exp);
            assertThat(opt.apply(n)).as(desc).hasValue(exp);
        }

        POJONode pojo = new POJONode(new Data());
        assertThatThrownBy(() -> plain.apply(pojo))
                .isInstanceOf(JsonNodeException.class)
                .hasMessage("'POJONode' method `"+method+"()` cannot coerce value"
                        + " {POJO of type `tools.jackson.databind.node.POJONodeTest$Data`} to `"
                        +targetType+"`: value type not coercible");
        assertThat(withDefault.apply(pojo, defaultValue)).isEqualTo(defaultValue);
        assertThat(opt.apply(pojo)).isNotPresent();
    }

    private static Optional<Integer> _opt(OptionalInt o) {
        return o.isPresent() ? Optional.of(o.getAsInt()) : Optional.empty();
    }

    private static Optional<Long> _opt(OptionalLong o) {
        return o.isPresent() ? Optional.of(o.getAsLong()) : Optional.empty();
    }

    private static Optional<Double> _opt(OptionalDouble o) {
        return o.isPresent() ? Optional.of(o.getAsDouble()) : Optional.empty();
    }

    // NaN and infinities wrapped in a POJONode convert to BigDecimal as DoubleNode's do:
    // asDecimalOpt() used to throw NullPointerException
    @Test
    public void decimalAccessorsForNonFinite()
    {
        for (Number nonFinite : new Number[] {
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Float.NaN, Float.POSITIVE_INFINITY }) {
            POJONode n = new POJONode(nonFinite);
            assertThat(n.asDecimalOpt()).isNotPresent();
            assertThat(n.asDecimal(BigDecimal.ONE)).isEqualTo(BigDecimal.ONE);
            assertThatThrownBy(() -> n.asDecimal())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("value non-Finite");
        }
        assertThat(new POJONode(2.5).asDecimalOpt()).hasValue(BigDecimal.valueOf(2.5));
    }

    // [databind#6474]: NaN and infinities wrapped in a POJONode convert to BigInteger
    // as DoubleNode's do; used to go through `longValue()` (NaN -> 0, infinity -> Long.MAX_VALUE)
    @Test
    public void bigIntegerAccessorsForNonFinite()
    {
        for (Number nonFinite : new Number[] {
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Float.NaN, Float.POSITIVE_INFINITY }) {
            POJONode n = new POJONode(nonFinite);
            assertThat(n.asBigIntegerOpt()).isNotPresent();
            assertThat(n.asBigInteger(BigInteger.ONE)).isEqualTo(BigInteger.ONE);
            assertThatThrownBy(() -> n.asBigInteger())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("value non-Finite");
        }
    }

    // [databind#6474]: finite Double/Float values outside `long` range used to be
    // clamped to Long.MIN_VALUE/MAX_VALUE
    @Test
    public void bigIntegerAccessorsBeyondLongRange()
    {
        final BigInteger exp = new BigInteger("100000000000000000000");
        assertThat(new POJONode(1e20).asBigInteger()).isEqualTo(exp);
        assertThat(new POJONode(-1e20).asBigInteger()).isEqualTo(exp.negate());
        assertThat(new POJONode(1e20).asBigInteger(BigInteger.ONE)).isEqualTo(exp);
        assertThat(new POJONode(1e20).asBigIntegerOpt()).hasValue(exp);
        // Float converted via `BigDecimal.valueOf(double)`, matching `FloatNode`
        assertThat(new POJONode(1e20f).asBigInteger())
            .isEqualTo(new FloatNode(1e20f).asBigInteger());
    }

    // [databind#6474]: `DoubleAdder` / `DoubleAccumulator` are floating-point too:
    // used to go through `longValue()` (NaN -> 0, clamped to `long` range)
    @Test
    public void bigIntegerAccessorsForDoubleAdder()
    {
        DoubleAdder big = new DoubleAdder();
        big.add(1e20);
        assertThat(new POJONode(big).asBigInteger())
            .isEqualTo(new BigInteger("100000000000000000000"));
        assertThat(new POJONode(big).asLongOpt()).isNotPresent();

        DoubleAccumulator nan = new DoubleAccumulator(Double::sum, Double.NaN);
        assertThat(new POJONode(nan).asBigIntegerOpt()).isNotPresent();
        assertThatThrownBy(() -> new POJONode(nan).asBigInteger())
            .isInstanceOf(JsonNodeException.class)
            .hasMessageContaining("value non-Finite");
        assertThat(new POJONode(nan).asLongOpt()).isNotPresent();

        DoubleAdder small = new DoubleAdder();
        small.add(99.5);
        assertThat(new POJONode(small).asLong()).isEqualTo(99L);
        assertThat(new POJONode(small).asBigInteger()).isEqualTo(BigInteger.valueOf(99));
    }

    // [databind#6474]: 2^63 (rounded from `Long.MAX_VALUE` as double) is outside `long` range
    @Test
    public void longAccessorsAtLongRangeBoundary()
    {
        final double twoTo63 = 0x1p63;
        for (Number n : new Number[] { twoTo63, (float) twoTo63 }) {
            POJONode node = new POJONode(n);
            assertThat(node.asLongOpt()).isNotPresent();
            assertThat(node.asLong(42L)).isEqualTo(42L);
            assertThatThrownBy(() -> node.asLong())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("range");
        }
        // -2^63 is exactly `Long.MIN_VALUE`, so in range
        assertThat(new POJONode(-0x1p63).asLong()).isEqualTo(Long.MIN_VALUE);
        assertThat(new POJONode(-0x1p63f).asLong()).isEqualTo(Long.MIN_VALUE);
        // largest double below 2^63 is in range
        assertThat(new POJONode(Math.nextDown(0x1p63)).asLong())
            .isEqualTo((long) Math.nextDown(0x1p63));
    }

    // [databind#6475]: non-finite Float (and DoubleAdder etc) values convert to double
    // as-is, as with Double (and DoubleNode/FloatNode); Float used to fail range check
    @Test
    public void doubleAccessorsForNonFinite()
    {
        DoubleAdder nanAdder = new DoubleAdder();
        nanAdder.add(Double.NaN);
        DoubleAccumulator infAccumulator = new DoubleAccumulator(Double::sum,
                Double.POSITIVE_INFINITY);
        for (Number nonFinite : new Number[] {
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Double.NaN, Double.POSITIVE_INFINITY, nanAdder, infAccumulator }) {
            // boxed so that NaN equals NaN (`Double.equals()`)
            final Double exp = nonFinite.doubleValue();
            POJONode n = new POJONode(nonFinite);
            assertThat(n.asDouble()).isEqualTo(exp);
            assertThat(n.asDouble(42.0)).isEqualTo(exp);
            assertThat(n.asDoubleOpt()).isPresent();
            assertThat(n.asDoubleOpt().getAsDouble()).isEqualTo(exp);
        }
        // Float widens to double without loss
        assertThat(new POJONode(0.1f).asDouble()).isEqualTo((double) 0.1f);
        // but BigDecimal beyond `double` range still fails
        POJONode huge = new POJONode(new BigDecimal("1e400"));
        assertThat(huge.asDoubleOpt()).isNotPresent();
        assertThatThrownBy(() -> huge.asDouble())
            .isInstanceOf(JsonNodeException.class)
            .hasMessageContaining("range");
    }

    // [databind#6475]: `asFloat()` intentionally differs: non-finite values other than
    // `Float` fail, as `DoubleNode.asFloat()` does; `Float` NaN passes as `FloatNode`'s does
    @Test
    public void floatAccessorsForNonFinite()
    {
        for (Number nonFinite : new Number[] { Double.NaN, Double.POSITIVE_INFINITY }) {
            POJONode n = new POJONode(nonFinite);
            assertThat(n.asFloatOpt()).isNotPresent();
            assertThat(n.asFloat(42.0f)).isEqualTo(42.0f);
            assertThatThrownBy(() -> n.asFloat())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("range");
            assertThatThrownBy(() -> new DoubleNode(nonFinite.doubleValue()).asFloat())
                .isInstanceOf(JsonNodeException.class)
                .hasMessageContaining("range");
        }
        // boxed so that NaN equals NaN (`Float.equals()`)
        assertThat(new POJONode(Float.NaN).asFloat()).isEqualTo(Float.valueOf(Float.NaN));
        assertThat(new FloatNode(Float.NaN).asFloat()).isEqualTo(Float.valueOf(Float.NaN));
    }

    // [databind#6476]: JDK integral `Number` types other than boxed primitives
    // convert to BigDecimal exactly; used to go through `doubleValue()`
    @Test
    public void decimalAccessorsForAtomicIntegral()
    {
        final long big = (1L << 53) + 1; // not representable as double
        LongAdder adder = new LongAdder();
        adder.add(Long.MAX_VALUE);
        LongAccumulator acc = new LongAccumulator(Long::sum, Long.MIN_VALUE);
        LongAdder negAdder = new LongAdder();
        negAdder.add(-big);
        for (Number n : new Number[] {
                new AtomicLong(Long.MAX_VALUE), new AtomicLong(big), new AtomicLong(-big),
                new AtomicLong(Long.MIN_VALUE + 1), adder, negAdder, acc,
                new AtomicInteger(Integer.MAX_VALUE), new AtomicInteger(Integer.MIN_VALUE) }) {
            final BigDecimal exp = BigDecimal.valueOf(n.longValue());
            POJONode node = new POJONode(n);
            assertThat(node.asDecimal()).isEqualTo(exp);
            assertThat(node.asDecimal(BigDecimal.ONE)).isEqualTo(exp);
            assertThat(node.asDecimalOpt()).hasValue(exp);
            // same as for wrapped `Long`
            assertThat(node.asDecimal()).isEqualTo(new POJONode(n.longValue()).asDecimal());
        }
    }

    // [databind#6476]: unknown `Number` types still convert via `doubleValue()`,
    // so a fractional part is kept (not truncated by `longValue()`)
    @SuppressWarnings("serial")
    static class CustomNumber extends Number {
        private final double _value;

        CustomNumber(double v) { _value = v; }

        @Override public int intValue() { return (int) _value; }
        @Override public long longValue() { return (long) _value; }
        @Override public float floatValue() { return (float) _value; }
        @Override public double doubleValue() { return _value; }
    }

    @Test
    public void decimalAccessorsForUnknownNumber()
    {
        POJONode node = new POJONode(new CustomNumber(2.5));
        assertThat(node.asDecimal()).isEqualTo(BigDecimal.valueOf(2.5));
        assertThat(node.asDecimal(BigDecimal.ONE)).isEqualTo(BigDecimal.valueOf(2.5));
        assertThat(node.asDecimalOpt()).hasValue(BigDecimal.valueOf(2.5));
    }

    // Range must be checked before truncating fraction, as with `DoubleNode` and
    // `DecimalNode`: used to truncate first, so that, say, 32767.5 was a `short`
    @Test
    public void asShortWithFractionOutOfRange()
    {
        _verifyNotShort(32767.5);
        _verifyNotShort(-32768.5);
        _verifyNotShort(32767.5f);
        _verifyNotShort(new BigDecimal("32767.5"));
        _verifyNotShort(new BigDecimal("-32768.25"));
    }

    @Test
    public void asIntWithFractionOutOfRange()
    {
        _verifyNotInt(2147483647.5);
        _verifyNotInt(-2147483648.5);
        _verifyNotInt(new BigDecimal("2147483647.5"));
        _verifyNotInt(new BigDecimal("-2147483648.5"));
    }

    // Within range, fraction is still truncated
    @Test
    public void asShortAndAsIntWithFractionInRange()
    {
        assertThat(new POJONode(32766.9).asShort()).isEqualTo((short) 32766);
        assertThat(new POJONode(-32767.9).asShort()).isEqualTo((short) -32767);
        assertThat(new POJONode(new BigDecimal("2147483646.75")).asInt()).isEqualTo(2147483646);
        assertThat(new POJONode((double) Integer.MIN_VALUE).asInt()).isEqualTo(Integer.MIN_VALUE);
    }

    private void _verifyNotShort(Number value)
    {
        POJONode n = new POJONode(value);
        assertThatThrownBy(n::asShort)
            .isInstanceOf(JsonNodeException.class)
            .hasMessageContaining("range");
        assertThat(n.asShort((short) 42)).isEqualTo((short) 42);
        assertThat(n.asShortOpt()).isNotPresent();
    }

    private void _verifyNotInt(Number value)
    {
        POJONode n = new POJONode(value);
        assertThatThrownBy(n::asInt)
            .isInstanceOf(JsonNodeException.class)
            .hasMessageContaining("range");
        assertThat(n.asInt(42)).isEqualTo(42);
        assertThat(n.asIntOpt()).isNotPresent();
    }
}
