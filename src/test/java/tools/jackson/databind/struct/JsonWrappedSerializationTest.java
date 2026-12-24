package tools.jackson.databind.struct;

import java.nio.ByteBuffer;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.ser.FilterProvider;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.ser.std.StdSerializer;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdConverter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link JsonWrapped} annotation serialization.
 */
public class JsonWrappedSerializationTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    static class Gene {
        public String symbol;
        @JsonWrapped("chr") @JsonProperty("id") public String chrId;
        @JsonWrapped("chr") @JsonProperty("name") public String chrName;

        Gene(String symbol, String chrId, String chrName) {
            this.symbol = symbol;
            this.chrId = chrId;
            this.chrName = chrName;
        }
    }

    static class MultiWrapper {
        @JsonWrapped("w1") public int a = 1;
        @JsonWrapped("w1") public int b = 2;
        @JsonWrapped("w2") public int c = 3;
        @JsonWrapped("w2") public int d = 4;
    }

    static class NonContiguousWrapped {
        public int a = 0;
        @JsonWrapped("g") public int x = 1;
        public int y = 2;
        @JsonWrapped("g") public int z = 3;
    }

    @JsonPropertyOrder({"chr", "symbol"})
    static class OrderedGene {
        public String symbol = "TP53";
        @JsonWrapped("chr") public String id = "17";
        @JsonWrapped("chr") public String name = "chr17";
    }

    static class DisabledWrapping {
        @JsonWrapped("") public int x = 42;
        @JsonWrapped(value = "chr", enabled = false) public String y = "flat";
    }

    static class GeneDisableWrapMixin {
        @JsonWrapped(value = "chr", enabled = false) @JsonProperty("id") public String chrId;
        @JsonWrapped(value = "chr", enabled = false) @JsonProperty("name") public String chrName;
    }

    static class City {
        public String name;
        public int population;
        City(String name, int population) { this.name = name; this.population = population; }
    }

    static class NonScalarWrapped {
        @JsonWrapped("w") public City city = new City("NYC", 8_000_000);
        @JsonWrapped("w") public List<String> tags = List.of("java", "jackson");
        @JsonWrapped("w") public List<String> emptyTags = List.of();
        @JsonWrapped("w") public Map<String, Integer> counts = Map.of("a", 1);
        @JsonWrapped("w") public String[] items = {"x", "y"};
        @JsonWrapped("w") public City missingCity = null;
        @JsonWrapped("w") public ByteBuffer directBuf;

        NonScalarWrapped() {
            directBuf = ByteBuffer.allocateDirect(3);
            directBuf.put(new byte[] { 1, 2, 3 }).flip();
        }
    }

    static class InnerWithWrapped {
        @JsonWrapped("sub") public String x = "a";
        @JsonWrapped("sub") public String y = "b";
    }

    static class BeanWithNestedWrapping {
        @JsonWrapped("outer") public InnerWithWrapped inner = new InnerWithWrapped();
    }

    static class Views {
        static class Public { }
        static class Internal extends Public { }
        static class Other { }
    }

    static class BeanWithViews {
        @JsonView(Views.Internal.class) @JsonWrapped("w") public String secret = "hidden";
        @JsonView(Views.Public.class) @JsonWrapped("w") public String visible = "shown";
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class BeanWithNonNull {
        public String name = "Bob";
        @JsonWrapped("addr") public String city;
        @JsonWrapped("addr") public String zip;
    }

    @JsonFilter("myFilter")
    static class BeanWithFilter {
        @JsonWrapped("w") public String a = "1";
        @JsonWrapped("w") public String b = "2";
    }

    static class CustomNullSer extends StdSerializer<Object> {
        public CustomNullSer() { super(Object.class); }
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString("N/A");
        }
    }

    static class UpperCaseConverter extends StdConverter<String, String> {
        @Override
        public String convert(String value) {
            return (value == null) ? null : value.toUpperCase();
        }
    }

    static class BeanWithNullsUsingAndConverter {
        @JsonWrapped("w") @JsonSerialize(nullsUsing = CustomNullSer.class) public String missing;
        @JsonWrapped("w") @JsonSerialize(converter = UpperCaseConverter.class) public String label = "abc";
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "@type")
    @JsonSubTypes(@JsonSubTypes.Type(value = SubItem.class, name = "sub"))
    interface BaseItem { }

    static class SubItem implements BaseItem {
        public String v;
        SubItem(String v) { this.v = v; }
    }

    static class BeanWithPolymorphicList {
        @JsonWrapped("w") public List<BaseItem> items = List.of(new SubItem("ok"));
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonTypeName("myBean")
    static class TypeIdConflictsWithWrapper {
        @JsonWrapped("type") public String code = "x";
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonTypeName("myBean")
    static class TypeIdAllowedInsideWrapper {
        @JsonWrapped("meta") public String type = "x";
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id")
    static class PropertyObjectIdOnWrapped {
        @JsonWrapped("w") public String id = "1";
    }

    @Test
    void basicAndMultipleWrappers() throws Exception {
        assertThat(MAPPER.writeValueAsString(new Gene("TP53", "17", "chr17")))
            .isEqualTo("""
                {"chr":{"id":"17","name":"chr17"},"symbol":"TP53"}""");

        assertThat(MAPPER.writeValueAsString(new MultiWrapper()))
            .isEqualTo("""
                {"w1":{"a":1,"b":2},"w2":{"c":3,"d":4}}""");
    }

    @Test
    void orderingAndNonContiguousFields() throws Exception {
        assertThat(MAPPER.writeValueAsString(new NonContiguousWrapped()))
            .isEqualTo("""
                {"a":0,"g":{"x":1,"z":3},"y":2}""");

        assertThat(MAPPER.writeValueAsString(new OrderedGene()))
            .isEqualTo("""
                {"chr":{"id":"17","name":"chr17"},"symbol":"TP53"}""");
    }

    @Test
    void disabledWrappingDirectAndMixin() throws Exception {
        assertThat(MAPPER.writeValueAsString(new DisabledWrapping()))
            .isEqualTo("""
                {"x":42,"y":"flat"}""");

        ObjectMapper mapper = jsonMapperBuilder()
                .addMixIn(Gene.class, GeneDisableWrapMixin.class)
                .build();
        assertThat(mapper.writeValueAsString(new Gene("BRCA1", "17", "chr17")))
            .isEqualTo("""
                {"id":"17","name":"chr17","symbol":"BRCA1"}""");
    }

    @Test
    void nonScalarAndNestedWrapping() throws Exception {
        assertThat(MAPPER.writeValueAsString(new NonScalarWrapped()))
            .isEqualTo("""
                {"w":{"city":{"name":"NYC","population":8000000},"counts":{"a":1},"directBuf":"AQID","emptyTags":[],"items":["x","y"],"missingCity":null,"tags":["java","jackson"]}}""");

        assertThat(MAPPER.writeValueAsString(new BeanWithNestedWrapping()))
            .isEqualTo("""
                {"outer":{"inner":{"sub":{"x":"a","y":"b"}}}}""");
    }

    @Test
    void viewsIncludeAndFilter() throws Exception {
        BeanWithViews viewBean = new BeanWithViews();
        assertThat(MAPPER.writerWithView(Views.Public.class).writeValueAsString(viewBean))
            .isEqualTo("""
                {"w":{"visible":"shown"}}""");
        assertThat(MAPPER.writerWithView(Views.Internal.class).writeValueAsString(viewBean))
            .isEqualTo("""
                {"w":{"secret":"hidden","visible":"shown"}}""");
        assertThat(MAPPER.writerWithView(Views.Other.class).writeValueAsString(viewBean))
            .isEqualTo("{}");

        BeanWithNonNull nonNullBean = new BeanWithNonNull();
        assertThat(MAPPER.writeValueAsString(nonNullBean))
            .isEqualTo("""
                {"name":"Bob"}""");
        nonNullBean.city = "Berlin";
        assertThat(MAPPER.writeValueAsString(nonNullBean))
            .isEqualTo("""
                {"addr":{"city":"Berlin"},"name":"Bob"}""");

        BeanWithFilter filterBean = new BeanWithFilter();
        FilterProvider onlyA = new SimpleFilterProvider()
                .addFilter("myFilter", SimpleBeanPropertyFilter.filterOutAllExcept("a"));
        assertThat(MAPPER.writer(onlyA).writeValueAsString(filterBean))
            .isEqualTo("""
                {"w":{"a":"1"}}""");
        FilterProvider none = new SimpleFilterProvider()
                .addFilter("myFilter", SimpleBeanPropertyFilter.filterOutAllExcept("other"));
        assertThat(MAPPER.writer(none).writeValueAsString(filterBean))
            .isEqualTo("{}");
    }

    @Test
    void innerWriterResolution() throws Exception {
        assertThat(MAPPER.writeValueAsString(new BeanWithNullsUsingAndConverter()))
            .isEqualTo("""
                {"w":{"label":"ABC","missing":"N/A"}}""");

        assertThat(MAPPER.writeValueAsString(new BeanWithPolymorphicList()))
            .isEqualTo("""
                {"w":{"items":[{"@type":"sub","v":"ok"}]}}""");
    }

    @Test
    void typeIdAndObjectIdIntegration() throws Exception {
        assertThatThrownBy(() -> MAPPER.writeValueAsString(new TypeIdConflictsWithWrapper()))
            .isInstanceOf(InvalidDefinitionException.class);

        assertThat(MAPPER.writeValueAsString(new TypeIdAllowedInsideWrapper()))
            .isEqualTo("""
                {"type":"myBean","meta":{"type":"x"}}""");

        assertThatThrownBy(() -> MAPPER.writeValueAsString(new PropertyObjectIdOnWrapped()))
            .isInstanceOf(InvalidDefinitionException.class)
            .hasMessageContaining("Object Id");
    }
}
