package tools.jackson.databind.deser.filter;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * [databind#5962]: Case-insensitive BeanPropertyMap rebuild undoes per-property
 * {@code @JsonIgnoreProperties}.
 *
 * {@code BeanDeserializerBase.createContextual()} calls {@code _handleByNameInclusion()}
 * to filter properties according to per-property {@code @JsonIgnoreProperties}, producing
 * a contextual deserializer with the restricted {@code BeanPropertyMap}. However, the
 * subsequent case-insensitivity block read {@code _beanProperties} (the *original*
 * unfiltered map from {@code this}) rather than {@code contextual._beanProperties} (the
 * filtered map). {@code withCaseInsensitivity()} then rebuilt the map from the unfiltered
 * source, and {@code contextual.withBeanProperties(props)} overwrote the filtered map with
 * the unfiltered one — any properties removed by {@code _handleByNameInclusion} were
 * restored.
 *
 * Patch: source the case-insensitive rebuild from {@code contextual._beanProperties}.
 */
public class IgnorePropertiesCaseInsensitive5962Test extends DatabindTestUtil
{
    static class AdminDto {
        public String adminKey = "DEFAULT";
        public String username;
    }

    // Container that ignores "adminKey" on the AdminDto field AND enables case-insensitive matching
    static class Container {
        @JsonIgnoreProperties("adminKey")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
        public AdminDto admin;
    }

    // Baseline container: only @JsonIgnoreProperties, no case-insensitive format override
    static class BaselineContainer {
        @JsonIgnoreProperties("adminKey")
        public AdminDto admin;
    }

    // With case-insensitive property matching, names to ignore (and include) must
    // match case-insensitively too; otherwise a name that would have matched the
    // property in some other case is reported as unknown, or goes to the any-setter
    static class IgnoredIdBean {
        @JsonIgnore
        public String id = "unset";
    }

    static class IgnoredFieldBean {
        @JsonIgnore
        public String secret = "unset";

        public String title = "";
    }

    @JsonIgnoreProperties("secret")
    static class ClassIgnoralBean {
        public String secret = "unset";

        public String title = "";
    }

    static class AnySetterBean {
        @JsonIgnore
        public String secret = "unset";

        public Map<String, Object> leftovers = new LinkedHashMap<>();

        @JsonAnySetter
        public void addLeftover(String name, Object value) { leftovers.put(name, value); }
    }

    @JsonIgnoreProperties("secret")
    static class CreatorBean {
        final String secret, title;

        @JsonCreator
        CreatorBean(@JsonProperty("secret") String secret, @JsonProperty("title") String title) {
            this.secret = secret;
            this.title = title;
        }
    }

    @JsonDeserialize(builder = BuiltBean.Builder.class)
    static class BuiltBean {
        final String secret, title;

        BuiltBean(String secret, String title) {
            this.secret = secret;
            this.title = title;
        }

        @JsonPOJOBuilder(withPrefix = "set")
        @JsonIgnoreProperties("secret")
        static class Builder {
            String secret = "unset", title = "";

            public Builder setSecret(String s) { secret = s; return this; }
            public Builder setTitle(String t) { title = t; return this; }

            public BuiltBean build() { return new BuiltBean(secret, title); }
        }
    }

    @JsonIncludeProperties("title")
    static class IncludeBean {
        public String secret = "unset";

        public String title = "";
    }

    private final ObjectMapper CI_MAPPER = jsonMapperBuilder()
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final ObjectMapper STRICT_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final String DOC = """
            {"SECRET":"from-input","TITLE":"x"}
            """;

    /**
     * NEGATIVE CONTROL: without the @JsonFormat case-insensitive override, @JsonIgnoreProperties
     * correctly suppresses adminKey on the nested AdminDto field.
     */
    @Test
    public void test5962_negativeControl_withoutCaseInsensitivity() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder().build();
        String json = "{\"admin\":{\"adminKey\":\"HACKED\",\"username\":\"alice\"}}";
        BaselineContainer result = mapper.readValue(json, BaselineContainer.class);
        // Without case-insensitive format, @JsonIgnoreProperties blocks adminKey
        assertNotEquals("HACKED", result.admin.adminKey,
                "@JsonIgnoreProperties alone (no case-insensitive format) should block adminKey");
        assertEquals("alice", result.admin.username);
    }

    /**
     * EXPLOIT PATH: the case-insensitive BeanPropertyMap rebuild (triggered by
     * @JsonFormat ACCEPT_CASE_INSENSITIVE_PROPERTIES) restores the unfiltered original
     * _beanProperties, undoing the @JsonIgnoreProperties("adminKey") exclusion.
     * Case-insensitive matching then routes "adminKey" (or "ADMINKEY") to the setter.
     *
     * Security assertion: adminKey must NOT be settable via JSON when the enclosing
     * container declares @JsonIgnoreProperties("adminKey") on the field.
     */
    @Test
    public void test5962_caseInsensitiveRebuildRestoresIgnoredProperty() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder().build();

        // Exact case — should be blocked by @JsonIgnoreProperties
        String json = "{\"admin\":{\"adminKey\":\"HACKED\",\"username\":\"alice\"}}";
        Container result = mapper.readValue(json, Container.class);
        assertNotEquals("HACKED", result.admin.adminKey,
                "[databind#5962]: case-insensitive BeanPropertyMap rebuild restored 'adminKey' " +
                "after it was removed by @JsonIgnoreProperties. The property was set to 'HACKED'.");
        assertEquals("alice", result.admin.username);

        // Mixed case — exploits the case-insensitive rebuild more directly
        String jsonMixed = "{\"admin\":{\"AdminKey\":\"HACKED2\",\"username\":\"bob\"}}";
        Container result2 = mapper.readValue(jsonMixed, Container.class);
        assertNotEquals("HACKED2", result2.admin.adminKey,
                "[databind#5962]: 'AdminKey' (mixed case) matched 'adminKey' via case-insensitive " +
                "lookup that was rebuilt from the unfiltered property map.");
    }

    /*
    /**********************************************************************
    /* Test methods, case-insensitive matching of ignored names
    /**********************************************************************
     */

    @Test
    void ignoredField() throws Exception {
        IgnoredFieldBean bean = CI_MAPPER.readValue(DOC, IgnoredFieldBean.class);
        assertEquals("unset", bean.secret);
        assertEquals("x", bean.title);
    }

    @Test
    void classLevelIgnoral() throws Exception {
        ClassIgnoralBean bean = CI_MAPPER.readValue(DOC, ClassIgnoralBean.class);
        assertEquals("unset", bean.secret);
        assertEquals("x", bean.title);
    }

    @Test
    void ignoredNotPassedToAnySetter() throws Exception {
        AnySetterBean bean = CI_MAPPER.readValue("""
                {"Secret":"from-input","other":1}
                """, AnySetterBean.class);
        assertEquals("unset", bean.secret);
        assertEquals(Map.of("other", 1), bean.leftovers);
    }

    @Test
    void creatorIgnoral() throws Exception {
        CreatorBean bean = CI_MAPPER.readValue(DOC, CreatorBean.class);
        assertNull(bean.secret);
        assertEquals("x", bean.title);
    }

    @Test
    void builderIgnoral() throws Exception {
        BuiltBean bean = CI_MAPPER.readValue(DOC, BuiltBean.class);
        assertEquals("unset", bean.secret);
        assertEquals("x", bean.title);
    }

    @Test
    void includedNames() throws Exception {
        IncludeBean bean = CI_MAPPER.readValue(DOC, IncludeBean.class);
        assertEquals("unset", bean.secret);
        assertEquals("x", bean.title);
    }

    // Case-insensitivity enabled per-property, not globally
    @Test
    void perPropertyCaseInsensitivity() throws Exception {
        Container c = STRICT_MAPPER.readValue("""
                {"admin":{"ADMINKEY":"from-input","USERNAME":"alice"}}
                """, Container.class);
        assertEquals("DEFAULT", c.admin.adminKey);
        assertEquals("alice", c.admin.username);
    }

    // Names to ignore must be matched with the same Locale as property names
    // (one deserializer was built with), not that of a later reader: in Turkish,
    // "ID" lower-cases to "ıd" (dotless i)
    @Test
    void localeOfPropertyMatching() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder()
                .defaultLocale(Locale.ENGLISH)
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        final String json = """
                {"ID":"from-input"}
                """;
        assertEquals("unset", mapper.readValue(json, IgnoredIdBean.class).id);
        assertEquals("unset", mapper.readerFor(IgnoredIdBean.class)
                .with(Locale.forLanguageTag("tr")).<IgnoredIdBean>readValue(json).id);
    }

    // ... but without case-insensitivity, names only match exactly
    @Test
    void caseSensitiveByDefault() throws Exception {
        assertThrows(UnrecognizedPropertyException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"SECRET":"from-input"}
                        """, IgnoredFieldBean.class));
    }
}
