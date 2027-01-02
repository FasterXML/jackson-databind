package tools.jackson.databind.deser.filter;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// [databind#6752] Alias of an ignored property must not be passed to @JsonAnySetter
public class IgnoredAliasAnySetter6752Test
{
    private final JsonMapper MAPPER = JsonMapper.builder().build();

    @JsonIgnoreProperties({ "name" })
    static class IgnoredByPrimary {
        @JsonProperty("name") @JsonAlias("alias")
        public String name;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void aliasOfIgnoredPropertyNotPassedToAnySetter() throws Exception {
        IgnoredByPrimary r = MAPPER.readValue(
                "{\"name\":\"A\",\"alias\":\"Bob\",\"other\":1}",
                IgnoredByPrimary.class);
        assertNull(r.name);
        assertFalse(r.extra.containsKey("name"), r.extra.toString());
        assertFalse(r.extra.containsKey("alias"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
    }

    static class JsonIgnored {
        @JsonIgnore @JsonProperty("name") @JsonAlias("alias")
        public String name;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void aliasOfJsonIgnoredPropertyNotPassedToAnySetter() throws Exception {
        JsonIgnored r = MAPPER.readValue(
                "{\"name\":\"A\",\"alias\":\"Bob\",\"other\":1}",
                JsonIgnored.class);
        assertNull(r.name);
        assertFalse(r.extra.containsKey("name"), r.extra.toString());
        assertFalse(r.extra.containsKey("alias"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
    }

    @JsonIgnoreProperties({ "name" })
    static class IgnoredCreator {
        public final String name;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonCreator
        public IgnoredCreator(@JsonProperty("name") @JsonAlias("alias") String name) {
            this.name = name;
        }
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void aliasOfIgnoredCreatorPropertyNotPassedToAnySetter() throws Exception {
        IgnoredCreator r = MAPPER.readValue(
                "{\"alias\":\"Bob\",\"other\":1}", IgnoredCreator.class);
        assertNull(r.name);
        assertFalse(r.extra.containsKey("alias"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
        assertEquals(1, r.extra.size());
    }

    static class IgnoredAliasVsActive {
        @JsonIgnore @JsonProperty("name") @JsonAlias("active")
        public String name;
        public String active;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void ignoredAliasDoesNotShadowActiveProperty() throws Exception {
        IgnoredAliasVsActive r = MAPPER.readValue(
                "{\"name\":\"A\",\"active\":\"Bob\",\"other\":1}",
                IgnoredAliasVsActive.class);
        assertNull(r.name);
        assertEquals("Bob", r.active);
        assertFalse(r.extra.containsKey("active"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
    }

    static class IgnoredAliasVsRenamedActive {
        @JsonIgnore @JsonProperty("name") @JsonAlias("active")
        public String name;
        @JsonProperty("active")
        public String other;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void ignoredAliasDoesNotShadowRenamedActiveProperty() throws Exception {
        IgnoredAliasVsRenamedActive r = MAPPER.readValue(
                "{\"name\":\"A\",\"active\":\"Bob\",\"other\":1}",
                IgnoredAliasVsRenamedActive.class);
        assertNull(r.name);
        assertEquals("Bob", r.other);
        assertFalse(r.extra.containsKey("active"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
    }

    static class IgnoredAliasVsActiveCreator {
        @JsonIgnore @JsonProperty("name") @JsonAlias("active")
        public String name;
        public final String active;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonCreator
        public IgnoredAliasVsActiveCreator(@JsonProperty("active") String active) {
            this.active = active;
        }
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void ignoredAliasDoesNotShadowActiveCreatorProperty() throws Exception {
        IgnoredAliasVsActiveCreator r = MAPPER.readValue(
                "{\"name\":\"A\",\"active\":\"Bob\",\"other\":1}",
                IgnoredAliasVsActiveCreator.class);
        assertNull(r.name);
        assertEquals("Bob", r.active);
        assertFalse(r.extra.containsKey("active"), r.extra.toString());
        assertTrue(r.extra.containsKey("other"));
    }
}
