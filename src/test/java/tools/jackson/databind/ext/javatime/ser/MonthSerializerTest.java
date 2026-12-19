package tools.jackson.databind.ext.javatime.ser;

import java.time.Month;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MonthSerializerTest
    extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();

    static class Wrapper {
        public Month month;

        public Wrapper(Month m) { month = m; }
        public Wrapper() { }
    }

    static class ShapeIntWrapper {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
        public Month value;
        public ShapeIntWrapper() { }
        public ShapeIntWrapper(Month v) { value = v; }
    }

    static class ShapeNumberWrapper {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER)
        public Month value;
        public ShapeNumberWrapper() { }
        public ShapeNumberWrapper(Month v) { value = v; }
    }

    static class NoShapeIntWrapper {
        public Month value;
        public NoShapeIntWrapper() { }
        public NoShapeIntWrapper(Month v) { value = v; }
    }

    static class FrBean {
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "MMM", locale = "fr")
        public Month value;
        public FrBean() { }
        public FrBean(Month v) { value = v; }
    }

    static class ShapeStringBean {
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public Month value;
        public ShapeStringBean() { }
        public ShapeStringBean(Month v) { value = v; }
    }

    static class ShapeArrayBean {
        @JsonFormat(shape = JsonFormat.Shape.ARRAY)
        public Month value;
        public ShapeArrayBean() { }
        public ShapeArrayBean(Month v) { value = v; }
    }

    @Test
    public void testSerializationOneBasedVsZeroBased() throws Exception
    {
        // default emits 1-based ordinal
        assertEquals("1", MAPPER.writeValueAsString(Month.JANUARY));

        ObjectWriter zeroBased = JsonMapper.builder()
                .disable(DateTimeFeature.ONE_BASED_MONTHS)
                .build()
                .writer();
        assertEquals("0", zeroBased.writeValueAsString(Month.JANUARY));
        assertEquals("{\"month\":0}", zeroBased.writeValueAsString(new Wrapper(Month.JANUARY)));

        ObjectWriter oneBased = JsonMapper.builder()
                .enable(DateTimeFeature.ONE_BASED_MONTHS)
                .build()
                .writer();
        assertEquals("1", oneBased.writeValueAsString(Month.JANUARY));
        assertEquals("{\"month\":1}", oneBased.writeValueAsString(new Wrapper(Month.JANUARY)));
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        ObjectMapper mapper = mapperBuilder()
                .addMixIn(TemporalAccessor.class, MockObjectConfiguration.class)
                .build();
        String json = mapper.writeValueAsString(Month.MARCH);
        assertEquals("[\"" + Month.class.getName() + "\",3]", json);
    }

    @Test
    public void testSerializationWithFormat() throws Exception
    {
        // One with numeric shape: [databind#6637] plain number, not single-element array
        assertEquals("{\"value\":3}", MAPPER.writeValueAsString(new ShapeIntWrapper(Month.MARCH)));
        assertEquals("{\"value\":3}", MAPPER.writeValueAsString(new ShapeNumberWrapper(Month.MARCH)));
        // One without shape
        assertEquals("{\"value\":3}", MAPPER.writeValueAsString(new NoShapeIntWrapper(Month.MARCH)));
        // Shape.ARRAY
        assertEquals("{\"value\":[12]}", MAPPER.writeValueAsString(new ShapeArrayBean(Month.DECEMBER)));
        // Pattern with French locale
        assertEquals("{\"value\":\"mars\"}", MAPPER.writeValueAsString(new FrBean(Month.MARCH)));
    }

    // [databind#6233]: explicit String shape (no pattern) writes Enum name;
    // locale-independent so neither ONE_BASED_MONTHS nor default Locale matter
    @Test
    public void roundTripWithShapeString() throws Exception
    {
        for (boolean oneBased : new boolean[] { false, true }) {
            ObjectMapper mapper = mapperBuilder()
                    .configure(DateTimeFeature.ONE_BASED_MONTHS, oneBased)
                    .defaultLocale(Locale.FRENCH)
                    .build();
            for (Month month : Month.values()) {
                String json = mapper.writeValueAsString(new ShapeStringBean(month));
                assertEquals("""
                        {"value":"%s"}""".formatted(month.name()), json, "oneBased="+oneBased);
                assertEquals(month, mapper.readValue(json, ShapeStringBean.class).value,
                        "oneBased="+oneBased);
            }
        }
    }

    // [databind#6233]: same as above but via config override, no annotation
    @Test
    public void roundTripWithConfigOverrideShapeString() throws Exception
    {
        for (boolean oneBased : new boolean[] { false, true }) {
            ObjectMapper mapper = mapperBuilder()
                    .configure(DateTimeFeature.ONE_BASED_MONTHS, oneBased)
                    .withConfigOverride(Month.class, o -> o.setFormat(
                            JsonFormat.Value.forShape(JsonFormat.Shape.STRING)))
                    .build();
            for (Month month : Month.values()) {
                String json = mapper.writeValueAsString(month);
                assertEquals(q(month.name()), json, "oneBased="+oneBased);
                assertEquals(month, mapper.readValue(json, Month.class), "oneBased="+oneBased);
            }
        }
    }

    // [databind#6637]: numeric shapes write a plain number (same as default
    // output) so the value reads back with default settings; previously
    // NUMBER / NUMBER_INT wrote "[3]", which MonthDeserializer rejects
    // unless UNWRAP_SINGLE_VALUE_ARRAYS is enabled
    @Test
    public void roundTripWithNumericShapes() throws Exception
    {
        for (boolean oneBased : new boolean[] { false, true }) {
            ObjectMapper mapper = mapperBuilder()
                    .configure(DateTimeFeature.ONE_BASED_MONTHS, oneBased)
                    .build();
            for (Month month : Month.values()) {
                int expected = oneBased ? month.getValue() : month.getValue() - 1;

                String jsonInt = mapper.writeValueAsString(new ShapeIntWrapper(month));
                assertEquals("{\"value\":" + expected + "}", jsonInt, "oneBased="+oneBased);
                assertEquals(month, mapper.readValue(jsonInt, ShapeIntWrapper.class).value,
                        "oneBased="+oneBased);

                String jsonNumber = mapper.writeValueAsString(new ShapeNumberWrapper(month));
                assertEquals("{\"value\":" + expected + "}", jsonNumber, "oneBased="+oneBased);
                assertEquals(month, mapper.readValue(jsonNumber, ShapeNumberWrapper.class).value,
                        "oneBased="+oneBased);
            }
            // Shape.ARRAY still wraps in a single-element array
            int expectedDec = oneBased ? 12 : 11;
            assertEquals("{\"value\":[" + expectedDec + "]}",
                    mapper.writeValueAsString(new ShapeArrayBean(Month.DECEMBER)),
                    "oneBased="+oneBased);
        }
    }

    // [databind#6637]: same as above but via config override, no annotation
    @Test
    public void roundTripWithConfigOverrideNumericShape() throws Exception
    {
        for (JsonFormat.Shape shape : new JsonFormat.Shape[] {
                JsonFormat.Shape.NUMBER, JsonFormat.Shape.NUMBER_INT }) {
            ObjectMapper mapper = mapperBuilder()
                    .withConfigOverride(Month.class, o -> o.setFormat(
                            JsonFormat.Value.forShape(shape)))
                    .build();
            for (Month month : Month.values()) {
                String json = mapper.writeValueAsString(month);
                assertEquals(String.valueOf(month.getValue()), json, "shape="+shape);
                assertEquals(month, mapper.readValue(json, Month.class), "shape="+shape);
            }
        }
    }
}