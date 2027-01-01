package tools.jackson.databind.deser.filter;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.annotation.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;
public class AliasAnySetterReproTest {
 private final JsonMapper MAPPER = JsonMapper.builder().build();
 static class Regular { @JsonProperty("name") @JsonAlias("alias") public String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void regular() throws Exception { Regular r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",Regular.class); assertEquals("Bob",r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 static class Creator { public final String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonCreator public Creator(@JsonProperty("name") @JsonAlias("alias") String name){this.name=name;} @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void creator() throws Exception { Creator r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",Creator.class); assertEquals("Bob",r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 static class SetterOnly { private String name; public Map<String,Object> extra=new LinkedHashMap<>(); @JsonProperty("name") @JsonAlias("alias") public void setName(String n){name=n;} public String getName(){return name;} @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void setterOnly() throws Exception { SetterOnly r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",SetterOnly.class); assertEquals("Bob",r.getName()); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 @JsonDeserialize(builder=WithBuilder.Builder.class) static class WithBuilder { public final String name; public final Map<String,Object> extra; WithBuilder(Builder b){name=b.name;extra=b.extra;} @JsonPOJOBuilder(withPrefix="") static class Builder { @JsonProperty("name") @JsonAlias("alias") String name; Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public Builder any(String k,Object v){extra.put(k,v);return this;} public WithBuilder build(){return new WithBuilder(this);} } }
 @Test public void builder() throws Exception { WithBuilder r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",WithBuilder.class); assertEquals("Bob",r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 static class MapField { @JsonProperty("name") @JsonAlias("alias") public String name; @JsonAnySetter public Map<String,Object> extra=new LinkedHashMap<>(); }
 @Test public void mapField() throws Exception { MapField r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",MapField.class); assertEquals("Bob",r.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 static class Inner { @JsonProperty("name") @JsonAlias("alias") public String name; }
 static class Unwrapped { @JsonUnwrapped public Inner inner=new Inner(); public Map<String,Object> extra=new LinkedHashMap<>(); @JsonAnySetter public void any(String k,Object v){extra.put(k,v);} }
 @Test public void unwrapped() throws Exception { Unwrapped r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",Unwrapped.class); assertEquals("Bob",r.inner.name); assertFalse(r.extra.containsKey("alias"),r.extra.toString()); }
 record Rec(@JsonProperty("name") @JsonAlias("alias") String name, @JsonAnySetter Map<String,Object> extra) { Rec { if(extra==null) extra=new LinkedHashMap<>(); } }
 @Test public void record() throws Exception { Rec r=MAPPER.readValue("{\"alias\":\"Bob\",\"other\":1}",Rec.class); assertEquals("Bob",r.name()); assertFalse(r.extra().containsKey("alias"),r.extra().toString()); }
}
