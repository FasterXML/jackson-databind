package tools.jackson.databind.records;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.PropertyAccessor;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6383]: Record update must not assume that Creator parameter
// order matches Record component order
public class RecordUpdateNonCanonicalCreator6383Test extends DatabindTestUtil
{
    // Same parameter types, reversed order: wrong mapping goes unnoticed
    public record FullName(String first, String last) {
        @JsonCreator
        public static FullName of(@JsonProperty("last") String last,
                @JsonProperty("first") String first) {
            return new FullName(first, last);
        }
    }

    // Different parameter types, reversed order
    public record IdName(int id, String name) {
        @JsonCreator
        public static IdName of(@JsonProperty("name") String name,
                @JsonProperty("id") int id) {
            return new IdName(id, name);
        }
    }

    // Non-canonical constructor with reversed order
    public record Point(int x, String label) {
        @JsonCreator
        public Point(@JsonProperty("label") String label, @JsonProperty("x") int x) {
            this(x, label);
        }
    }

    // Same order as components, but external name differs from component name
    public record Person(String firstName, int age) {
        @JsonCreator
        public static Person of(@JsonProperty("first_name") String firstName,
                @JsonProperty("age") int age) {
            return new Person(firstName, age);
        }
    }

    // Same order as components, names come from naming strategy
    public record Member(String firstName, int age) {
        @JsonCreator
        public static Member of(String firstName, int age) {
            return new Member(firstName, age);
        }
    }

    // Renamed and reversed: can only be linked with parameter names
    public record SurGiven(String first, String last) {
        @JsonCreator
        public static SurGiven of(@JsonProperty("sur") String last,
                @JsonProperty("given") String first) {
            return new SurGiven(first, last);
        }
    }

    // Ignored component must keep its existing value
    public record Secret(String id, @JsonIgnore String secret) {
        @JsonCreator
        public static Secret of(@JsonProperty("secret") String secret,
                @JsonProperty("id") String id) {
            return new Secret(id, secret);
        }
    }

    // WRITE_ONLY component has no getter for deserialization: must keep its value
    public record Account(String id,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {
        @JsonCreator
        public static Account of(@JsonProperty("password") String password,
                @JsonProperty("id") String id) {
            return new Account(id, password);
        }
    }

    // Creator parameter with no Record component: no existing value to retain
    public record Temp(double celsius) {
        @JsonCreator
        public Temp(@JsonProperty("celsius") Double celsius,
                @JsonProperty("fahrenheit") Double fahrenheit) {
            this((celsius != null) ? celsius : (fahrenheit - 32.0) / 1.8);
        }
    }

    // `WRITE_ONLY` component with parameter whose implicit name differs from component
    public record PwAccount(String id,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {
        @JsonCreator
        public static PwAccount of(@JsonProperty("password") String pw,
                @JsonProperty("id") String id) {
            return new PwAccount(id, pw);
        }
    }

    // Explicit and implicit parameter names cross: explicit name must win
    public record Crossed(String first, String last) {
        @JsonCreator
        public static Crossed of(@JsonProperty("first") String last,
                @JsonProperty("last") String first) {
            return new Crossed(last, first);
        }
    }

    // `WRITE_ONLY` component with explicit name differing from component name
    public record RenamedPwAccount(String id,
            @JsonProperty(value = "pw", access = JsonProperty.Access.WRITE_ONLY) String password) {
        @JsonCreator
        public static RenamedPwAccount of(@JsonProperty("pw") String secret,
                @JsonProperty("id") String id) {
            return new RenamedPwAccount(id, secret);
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    private final ObjectMapper NO_PARAM_NAMES_MAPPER = jsonMapperBuilder()
            .disable(MapperFeature.DETECT_PARAMETER_NAMES)
            .build();

    @Test
    public void updateWithReorderedFactoryOfSameTypes() throws Exception
    {
        FullName result = MAPPER.readerForUpdating(new FullName("John", "Smith"))
                .readValue("""
                        {"first":"Jane"}
                        """);
        assertEquals(new FullName("Jane", "Smith"), result);
    }

    @Test
    public void updateValueWithReorderedFactory() throws Exception
    {
        FullName result = MAPPER.updateValue(new FullName("John", "Smith"),
                Map.of("first", "Jane"));
        assertEquals(new FullName("Jane", "Smith"), result);
    }

    @Test
    public void updateWithReorderedFactoryOfDifferentTypes() throws Exception
    {
        IdName result = MAPPER.readerForUpdating(new IdName(1, "a"))
                .readValue("""
                        {"name":"b"}
                        """);
        assertEquals(new IdName(1, "b"), result);
    }

    @Test
    public void updateWithReorderedConstructor() throws Exception
    {
        Point result = MAPPER.readerForUpdating(new Point(3, "a"))
                .readValue("""
                        {"x":4}
                        """);
        assertEquals(new Point(4, "a"), result);
    }

    @Test
    public void updateWithRenamedPropertyOnSameOrderFactory() throws Exception
    {
        Person result = MAPPER.readerForUpdating(new Person("John", 30))
                .readValue("""
                        {"age":31}
                        """);
        assertEquals(new Person("John", 31), result);
    }

    @Test
    public void updateWithNamingStrategyOnSameOrderFactory() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .build();
        Member result = mapper.readerForUpdating(new Member("John", 30))
                .readValue("""
                        {"age":31}
                        """);
        assertEquals(new Member("John", 31), result);
    }

    @Test
    public void updateWithRenamedAndReorderedFactory() throws Exception
    {
        SurGiven result = MAPPER.readerForUpdating(new SurGiven("John", "Smith"))
                .readValue("""
                        {"given":"Jane"}
                        """);
        assertEquals(new SurGiven("Jane", "Smith"), result);
    }

    @Test
    public void updateWithNoPropertiesKeepsAllValues() throws Exception
    {
        FullName result = MAPPER.readerForUpdating(new FullName("John", "Smith"))
                .readValue("{}");
        assertEquals(new FullName("John", "Smith"), result);
    }

    @Test
    public void updateKeepsIgnoredComponent() throws Exception
    {
        Secret result = MAPPER.readerForUpdating(new Secret("1", "s"))
                .readValue("""
                        {"id":"2","secret":"x"}
                        """);
        assertEquals(new Secret("2", "s"), result);
    }

    @Test
    public void updateKeepsWriteOnlyComponent() throws Exception
    {
        Account result = MAPPER.readerForUpdating(new Account("1", "pw"))
                .readValue("""
                        {"id":"2"}
                        """);
        assertEquals(new Account("2", "pw"), result);
    }

    // Getters not visible: accessors are still linked by component name
    @Test
    public void updateWithGettersNotVisible() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .changeDefaultVisibility(vc -> vc
                        .withVisibility(PropertyAccessor.GETTER, JsonAutoDetect.Visibility.NONE)
                        .withVisibility(PropertyAccessor.IS_GETTER, JsonAutoDetect.Visibility.NONE))
                .build();
        FullName result = mapper.readerForUpdating(new FullName("John", "Smith"))
                .readValue("""
                        {"first":"Jane"}
                        """);
        assertEquals(new FullName("Jane", "Smith"), result);
    }

    // Without parameter names, renamed Creator properties cannot be linked to
    // Record components; but if input has values for them, update works
    @Test
    public void updateWithUnlinkedPropertiesInInput() throws Exception
    {
        SurGiven result = NO_PARAM_NAMES_MAPPER.readerForUpdating(new SurGiven("John", "Smith"))
                .readValue("""
                        {"given":"Jane","sur":"Doe"}
                        """);
        assertEquals(new SurGiven("Jane", "Doe"), result);
    }

    @Test
    public void updateWithCreatorPropertyWithoutComponent() throws Exception
    {
        Temp result = MAPPER.readerForUpdating(new Temp(1.0))
                .readValue("""
                        {"celsius":5}
                        """);
        assertEquals(new Temp(5.0), result);

        // and with no input at all, existing value is kept
        result = MAPPER.readerForUpdating(new Temp(1.0)).readValue("{}");
        assertEquals(new Temp(1.0), result);
    }

    @Test
    public void updateKeepsWriteOnlyComponentWithDifferentParameterName() throws Exception
    {
        PwAccount result = MAPPER.readerForUpdating(new PwAccount("1", "secret"))
                .readValue("""
                        {"id":"2"}
                        """);
        assertEquals(new PwAccount("2", "secret"), result);
    }

    @Test
    public void updateWithCrossedExplicitAndImplicitNamesWithoutGetters() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .changeDefaultVisibility(vc -> vc
                        .withVisibility(PropertyAccessor.GETTER, JsonAutoDetect.Visibility.NONE)
                        .withVisibility(PropertyAccessor.IS_GETTER, JsonAutoDetect.Visibility.NONE))
                .build();
        Crossed result = mapper.readerForUpdating(new Crossed("John", "Smith"))
                .readValue("""
                        {"first":"Jane"}
                        """);
        assertEquals(new Crossed("Jane", "Smith"), result);
    }

    @Test
    public void updateKeepsRenamedWriteOnlyComponent() throws Exception
    {
        RenamedPwAccount result = MAPPER.readerForUpdating(new RenamedPwAccount("1", "secret"))
                .readValue("""
                        {"id":"2"}
                        """);
        assertEquals(new RenamedPwAccount("2", "secret"), result);
    }
}
