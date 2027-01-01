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

    @JsonIgnoreProperties({ "alias" })
    static class IgnoredByAlias {
        @JsonProperty("name") @JsonAlias("alias")
        public String name;
        public Map<String, Object> extra = new LinkedHashMap<>();
        @JsonAnySetter
        public void any(String k, Object v) { extra.put(k, v); }
    }

    @Test
    public void aliasNamedInIgnorePropertiesIsIgnored() throws Exception {
        IgnoredByAlias r = MAPPER.readValue(
                "{\"alias\":\"Bob\",\"other\":1}", IgnoredByAlias.class);
        assertNull(r.name);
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
}
