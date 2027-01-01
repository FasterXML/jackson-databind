package tools.jackson.databind.deser.filter;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.annotation.*;
import tools.jackson.databind.json.JsonMapper;
public class AliasAnySetterReproTest {
 private final JsonMapper MAPPER = JsonMapper.builder().build();
 @JsonIgnoreProperties({"name"})
 static class IgnoredByPrimary { @JsonProperty("name") @JsonAlias("alias") public String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void ignoredByPrimary() throws Exception { IgnoredByPrimary r=MAPPER.readValue("{\"name\":\"A\",\"alias\":\"Bob\",\"other\":1}",IgnoredByPrimary.class); assertNull(r.name); assertFalse(r.extra.containsKey("name"),r.extra.toString()); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); assertTrue(r.extra.containsKey("other")); }
 @JsonIgnoreProperties({"alias"})
 static class IgnoredByAlias { @JsonProperty("name") @JsonAlias("alias") public String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void ignoredByAlias() throws Exception { IgnoredByAlias r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",IgnoredByAlias.class); assertNull(r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 static class JsonIgnored { @JsonIgnore @JsonProperty("name") @JsonAlias("alias") public String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void jsonIgnored() throws Exception { JsonIgnored r=MAPPER.readValue("{\"name\":\"A\",\"alias\":\"Bob\",\"other\":1}",JsonIgnored.class); assertNull(r.name); assertFalse(r.extra.containsKey("name"),r.extra.toString()); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 @JsonIgnoreProperties({"name"})
 static class IgnoredCreator { public final String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonCreator public IgnoredCreator(@JsonProperty("name") @JsonAlias("alias") String name){this.name=name;} @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void ignoredCreator() throws Exception { IgnoredCreator r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",IgnoredCreator.class); assertNull(r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
}
