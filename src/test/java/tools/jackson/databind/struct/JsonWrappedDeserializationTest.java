package tools.jackson.databind.struct;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link JsonWrapped} annotation deserialization.
 */
public class JsonWrappedDeserializationTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    static class Gene {
        public String symbol;
        @JsonWrapped("chr") @JsonProperty("id") public String chrId;
        @JsonWrapped("chr") @JsonProperty("name") public String chrName;
    }

    static class BeanWithAnySetter {
        public String symbol;
        @JsonWrapped("chr") @JsonProperty("id") public String chrId;
        public Map<String, Object> extra = new HashMap<>();

        @JsonAnySetter
        public void setExtra(String key, Object value) {
            extra.put(key, value);
        }
    }

    static class MultiWrapperBean {
        @JsonWrapped("w1") @JsonProperty("a") public String w1a;
        @JsonWrapped("w1") @JsonProperty("b") public String w1b;
        @JsonWrapped("w2") @JsonProperty("c") public String w2c;
        @JsonWrapped("w2") @JsonProperty("d") public String w2d;
    }

    static class City {
        public String name;
        public int population;
    }

    static class NonScalarWrapped {
        @JsonWrapped("w") public City city;
        @JsonWrapped("w") public City missingCity;
        @JsonWrapped("w") public List<String> tags;
        @JsonWrapped("w") public Map<String, Integer> counts;
        @JsonWrapped("w") public String[] items;
    }

    static class InnerWithWrapped {
        @JsonWrapped("sub") public String x;
        @JsonWrapped("sub") public String y;
    }

    static class BeanWithNestedWrapping {
        @JsonWrapped("outer") public InnerWithWrapped inner;
    }

    static class GeneDisableWrapMixin {
        @JsonWrapped(value = "chr", enabled = false) @JsonProperty("id") public String chrId;
        @JsonWrapped(value = "chr", enabled = false) @JsonProperty("name") public String chrName;
    }

    static class PublicView { }
    static class InternalView { }

    static class BeanWithViews {
        @JsonView(PublicView.class) public String name;
        @JsonWrapped("addr") @JsonView(PublicView.class) public String city;
        @JsonWrapped("addr") @JsonView(InternalView.class) public String secretCode;
    }

    @JsonIgnoreProperties("extra")
    static class BeanWithIgnoredInner {
        @JsonWrapped("addr") public String city;
    }

    static class BeanWithAlias {
        @JsonWrapped("addr") @JsonAlias({"town", "municipality"}) public String city;
    }

    static class DisabledEmptyName {
        @JsonWrapped("") public String x;
    }

    @Test
    void roundTripSingleAndMultipleWrappers() throws Exception {
        Gene original = new Gene();
        original.symbol = "TP53";
        original.chrId = "17";
        original.chrName = "chr17";

        Gene gene = MAPPER.readValue(MAPPER.writeValueAsString(original), Gene.class);
        assertThat(gene.symbol).isEqualTo("TP53");
        assertThat(gene.chrId).isEqualTo("17");
        assertThat(gene.chrName).isEqualTo("chr17");

        MultiWrapperBean multi = new MultiWrapperBean();
        multi.w1a = "A"; multi.w1b = "B"; multi.w2c = "C"; multi.w2d = "D";
        MultiWrapperBean multiRt = MAPPER.readValue(MAPPER.writeValueAsString(multi), MultiWrapperBean.class);
        assertThat(multiRt.w1a).isEqualTo("A");
        assertThat(multiRt.w1b).isEqualTo("B");
        assertThat(multiRt.w2c).isEqualTo("C");
        assertThat(multiRt.w2d).isEqualTo("D");
    }

    @Test
    void missingAndNullWrapper() throws Exception {
        Gene missing = MAPPER.readValue("""
                {"symbol":"TP53"}""", Gene.class);
        assertThat(missing.symbol).isEqualTo("TP53");
        assertThat(missing.chrId).isNull();
        assertThat(missing.chrName).isNull();

        Gene nullWrap = MAPPER.readValue("""
                {"symbol":"TP53","chr":null}""", Gene.class);
        assertThat(nullWrap.symbol).isEqualTo("TP53");
        assertThat(nullWrap.chrId).isNull();
        assertThat(nullWrap.chrName).isNull();
    }

    @Test
    void nonScalarAndNestedRoundTrip() throws Exception {
        String json = """
                {"w":{"city":{"name":"NYC","population":8000000},"missingCity":null,"tags":["a","b"],"counts":{"k":1},"items":["x","y"]}}""";
        NonScalarWrapped bean = MAPPER.readValue(json, NonScalarWrapped.class);
        assertThat(bean.city.name).isEqualTo("NYC");
        assertThat(bean.city.population).isEqualTo(8_000_000);
        assertThat(bean.missingCity).isNull();
        assertThat(bean.tags).containsExactly("a", "b");
        assertThat(bean.counts).containsEntry("k", 1);
        assertThat(bean.items).containsExactly("x", "y");

        String nestedJson = """
                {"outer":{"inner":{"sub":{"x":"a","y":"b"}}}}""";
        BeanWithNestedWrapping nested = MAPPER.readValue(nestedJson, BeanWithNestedWrapping.class);
        assertThat(nested.inner.x).isEqualTo("a");
        assertThat(nested.inner.y).isEqualTo("b");
        assertThat(MAPPER.writeValueAsString(nested)).isEqualTo(nestedJson);
    }

    @Test
    void unknownInnerProperties() throws Exception {
        // Routes to @JsonAnySetter when present
        BeanWithAnySetter withAny = MAPPER.readValue("""
                {"symbol":"TP53","chr":{"id":"17","extra":"val"}}""", BeanWithAnySetter.class);
        assertThat(withAny.chrId).isEqualTo("17");
        assertThat(withAny.extra).containsEntry("extra", "val");

        // Ignored by default (FAIL_ON_UNKNOWN_PROPERTIES is false in 3.x)
        Gene ignored = MAPPER.readValue("""
                {"symbol":"TP53","chr":{"id":"17","extra":"val"}}""", Gene.class);
        assertThat(ignored.chrId).isEqualTo("17");

        // Fails when FAIL_ON_UNKNOWN_PROPERTIES enabled
        ObjectMapper strict = jsonMapperBuilder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        assertThatThrownBy(() -> strict.readValue("""
                {"symbol":"TP53","chr":{"id":"17","extra":"val"}}""", Gene.class))
            .isInstanceOf(DatabindException.class);

        // Honored by @JsonIgnoreProperties even under strict mode
        BeanWithIgnoredInner ignoredProp = strict.readValue("""
                {"addr":{"city":"Berlin","extra":123}}""", BeanWithIgnoredInner.class);
        assertThat(ignoredProp.city).isEqualTo("Berlin");

        // Custom DeserializationProblemHandler returning true without consuming scalar/object
        ObjectMapper withHandler = jsonMapperBuilder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public boolean handleUnknownProperty(DeserializationContext ctxt,
                            JsonParser p, ValueDeserializer<?> deser,
                            Object beanOrClass, String propertyName) {
                        return true;
                    }
                })
                .build();
        Gene afterUnknown = withHandler.readValue("""
                {"symbol":"TP53","chr":{"u1":"scalar","u2":{"nested":1},"id":"17","name":"chr17"}}""",
                Gene.class);
        assertThat(afterUnknown.chrId).isEqualTo("17");
        assertThat(afterUnknown.chrName).isEqualTo("chr17");
    }

    @Test
    void innerPropertyViews() throws Exception {
        String json = """
                {"name":"Bob","addr":{"city":"Berlin","secretCode":"42"}}""";

        BeanWithViews bean = MAPPER.readerWithView(PublicView.class)
                .forType(BeanWithViews.class)
                .readValue(json);
        assertThat(bean.name).isEqualTo("Bob");
        assertThat(bean.city).isEqualTo("Berlin");
        assertThat(bean.secretCode).isNull();

        ObjectMapper strictViews = jsonMapperBuilder()
                .enable(DeserializationFeature.FAIL_ON_UNEXPECTED_VIEW_PROPERTIES)
                .build();
        assertThatThrownBy(() -> strictViews.readerWithView(PublicView.class)
                .forType(BeanWithViews.class)
                .readValue(json))
            .isInstanceOf(DatabindException.class)
            .hasMessageContaining("secretCode");
    }

    @Test
    void aliasCaseInsensitiveUpdatingAndMixinDisabled() throws Exception {
        BeanWithAlias aliased = MAPPER.readValue("""
                {"addr":{"town":"Berlin"}}""", BeanWithAlias.class);
        assertThat(aliased.city).isEqualTo("Berlin");

        ObjectMapper ciMapper = jsonMapperBuilder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .build();
        Gene ci = ciMapper.readValue("""
                {"SYMBOL":"TP53","CHR":{"ID":"17","NAME":"chr17"}}""", Gene.class);
        assertThat(ci.symbol).isEqualTo("TP53");
        assertThat(ci.chrId).isEqualTo("17");
        assertThat(ci.chrName).isEqualTo("chr17");

        Gene existing = new Gene();
        existing.symbol = "TP53";
        existing.chrId = "17";
        existing.chrName = "chr17";
        Gene updated = MAPPER.readerForUpdating(existing).readValue("""
                {"chr":{"name":"chr17-updated"}}""");
        assertThat(updated).isSameAs(existing);
        assertThat(updated.symbol).isEqualTo("TP53");
        assertThat(updated.chrId).isEqualTo("17");
        assertThat(updated.chrName).isEqualTo("chr17-updated");

        ObjectMapper mixinMapper = jsonMapperBuilder()
                .addMixIn(Gene.class, GeneDisableWrapMixin.class)
                .build();
        Gene flat = mixinMapper.readValue("""
                {"symbol":"BRCA1","id":"17","name":"chr17"}""", Gene.class);
        assertThat(flat.chrId).isEqualTo("17");
        assertThat(flat.chrName).isEqualTo("chr17");

        DisabledEmptyName emptyDisabled = MAPPER.readValue("""
                {"x":"ok"}""", DisabledEmptyName.class);
        assertThat(emptyDisabled.x).isEqualTo("ok");
    }
}
