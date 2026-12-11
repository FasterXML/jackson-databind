package tools.jackson.databind.ext.jdk8;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for serialization of {@link IntStream}, {@link LongStream}
 * and {@link DoubleStream}.
 */
public class PrimitiveStreamSerializerTest extends StreamTestBase
{
    static class IntStreamWrapper {
        public IntStream value;

        public IntStreamWrapper() { }
        IntStreamWrapper(IntStream v) { value = v; }
    }

    static class LongStreamWrapper {
        public LongStream value;

        public LongStreamWrapper() { }
        LongStreamWrapper(LongStream v) { value = v; }
    }

    static class DoubleStreamWrapper {
        public DoubleStream value;

        public DoubleStreamWrapper() { }
        DoubleStreamWrapper(DoubleStream v) { value = v; }
    }

    @Test
    public void intStream() throws Exception
    {
        final int[] multipleValues = { Integer.MIN_VALUE, Integer.MAX_VALUE, 1, 0, 6, -3 };
        assertArrayEquals(new int[0], roundTrip(IntStream.empty()));
        assertArrayEquals(new int[] { 1 }, roundTrip(IntStream.of(1)));
        assertArrayEquals(multipleValues, roundTrip(IntStream.of(multipleValues)));
        assertClosesOnSuccess(IntStream.of(multipleValues), this::roundTrip);

        assertEquals("[-1]", objectMapper.writeValueAsString(IntStream.of(-1)));
        int[] values = { Integer.MIN_VALUE, 0, Integer.MAX_VALUE };
        assertArrayEquals(values, objectMapper.readValue(
                objectMapper.writeValueAsString(IntStream.of(values)), int[].class));

        // as property
        assertEquals("{\"value\":[10,20,30]}", objectMapper.writeValueAsString(
                new IntStreamWrapper(IntStream.of(10, 20, 30))));
        final AtomicBoolean closed = new AtomicBoolean(false);
        objectMapper.writeValueAsString(new IntStreamWrapper(
                IntStream.of(1, 2, 3).onClose(() -> closed.set(true))));
        assertTrue(closed.get());
    }

    @Test
    public void longStream() throws Exception
    {
        final long[] multipleValues = { Long.MIN_VALUE, Long.MAX_VALUE, 1L, 0L, 6L, -3L };
        assertArrayEquals(new long[0], roundTrip(LongStream.empty()));
        assertArrayEquals(new long[] { 1L }, roundTrip(LongStream.of(1L)));
        assertArrayEquals(multipleValues, roundTrip(LongStream.of(multipleValues)));
        assertClosesOnSuccess(LongStream.of(multipleValues), this::roundTrip);

        assertEquals("[-1]", objectMapper.writeValueAsString(LongStream.of(-1L)));
        long[] values = { Long.MIN_VALUE, 0L, Long.MAX_VALUE };
        assertArrayEquals(values, objectMapper.readValue(
                objectMapper.writeValueAsString(LongStream.of(values)), long[].class));

        // as property
        assertEquals("{\"value\":[100,200,300]}", objectMapper.writeValueAsString(
                new LongStreamWrapper(LongStream.of(100L, 200L, 300L))));
        final AtomicBoolean closed = new AtomicBoolean(false);
        objectMapper.writeValueAsString(new LongStreamWrapper(
                LongStream.of(1L, 2L).onClose(() -> closed.set(true))));
        assertTrue(closed.get());
    }

    @Test
    public void doubleStream() throws Exception
    {
        final double[] multipleValues = { Double.MIN_VALUE, Double.MAX_VALUE, 1.0, 0.0, 6.0, -3.0 };
        assertArrayEquals(new double[0], roundTrip(DoubleStream.empty()), 0.0);
        assertArrayEquals(new double[] { 1.0 }, roundTrip(DoubleStream.of(1.0)), 0.0);
        assertArrayEquals(multipleValues, roundTrip(DoubleStream.of(multipleValues)), 0.0);
        assertClosesOnSuccess(DoubleStream.of(multipleValues), this::roundTrip);

        assertEquals("[-1.5]", objectMapper.writeValueAsString(DoubleStream.of(-1.5)));
        double[] values = { Double.MIN_VALUE, 0.0, Double.MAX_VALUE };
        assertArrayEquals(values, objectMapper.readValue(
                objectMapper.writeValueAsString(DoubleStream.of(values)), double[].class), 0.0);

        // as property
        assertEquals("{\"value\":[1.1,2.2,3.3]}", objectMapper.writeValueAsString(
                new DoubleStreamWrapper(DoubleStream.of(1.1, 2.2, 3.3))));
        assertEquals("{\"value\":[]}", objectMapper.writeValueAsString(
                new DoubleStreamWrapper(DoubleStream.empty())));
        final AtomicBoolean closed = new AtomicBoolean(false);
        objectMapper.writeValueAsString(new DoubleStreamWrapper(
                DoubleStream.of(1.0, 2.0).onClose(() -> closed.set(true))));
        assertTrue(closed.get());
    }

    private int[] roundTrip(IntStream stream) {
        return objectMapper.readValue(objectMapper.writeValueAsBytes(stream), int[].class);
    }

    private long[] roundTrip(LongStream stream) {
        return objectMapper.readValue(objectMapper.writeValueAsBytes(stream), long[].class);
    }

    private double[] roundTrip(DoubleStream stream) {
        return objectMapper.readValue(objectMapper.writeValueAsString(stream), double[].class);
    }
}
