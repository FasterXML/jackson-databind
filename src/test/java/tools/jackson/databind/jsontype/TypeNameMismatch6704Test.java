package tools.jackson.databind.jsontype;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6704]: @JsonSubTypes name and @JsonTypeName disagree, so serialization
// and deserialization use different type ids
public class TypeNameMismatch6704Test extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes({ @JsonSubTypes.Type(value = Impl.class, name = "from-Type") })
    interface Base { }

    @JsonTypeName("from-JsonTypeName")
    static class Impl implements Base {
        public String value;

        public Impl() { }
        public Impl(String v) { value = v; }
    }

    private final JsonMapper MAPPER = newJsonMapper();

    @Test
    public void testRoundTrip() throws Exception
    {
        String json = MAPPER.writeValueAsString(new Impl("x"));
        assertEquals(a2q("{'@type':'from-Type','value':'x'}"), json);
        Base result = MAPPER.readValue(json, Base.class);
        assertEquals(Impl.class, result.getClass());
    }

    // A name registered programmatically already wins on both sides, and must stay
    // that way: [databind#6704]
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    interface Plain { }

    @JsonTypeName("plain-json-type-name")
    static class PlainImpl implements Plain {
        public String value;

        public PlainImpl() { }
    }

    @Test
    public void testProgrammaticRegistration() throws Exception
    {
        JsonMapper mapper = JsonMapper.builder()
                .registerSubtypes(new NamedType(PlainImpl.class, "plain-registered"))
                .build();
        String json = mapper.writeValueAsString(new PlainImpl());
        assertEquals(a2q("{'@type':'plain-registered','value':null}"), json);
        Plain result = mapper.readValue(json, Plain.class);
        assertEquals(PlainImpl.class, result.getClass());
    }
}
