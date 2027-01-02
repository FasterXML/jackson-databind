package tools.jackson.databind.deser.filter;

import java.beans.ConstructorProperties;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class ReadOrWriteOnlyTest extends DatabindTestUtil
{
    // for [databind#935], verify read/write-only cases
    static class ReadXWriteY {
        @JsonProperty(access=JsonProperty.Access.READ_ONLY)
        public int x = 1;

        @JsonProperty(access=JsonProperty.Access.WRITE_ONLY)
        public int y = 2;

        public void setX(int x) {
            throw new Error("Should NOT set x");
        }

        public int getY() {
            throw new Error("Should NOT get y");
        }
    }

    public static class Pojo935
    {
        private String firstName = "Foo";
        private String lastName = "Bar";

        @JsonProperty(access = JsonProperty.Access.READ_ONLY)
        public String getFullName() {
            return firstName + " " + lastName;
        }

        public String getFirstName() {
            return firstName;
        }

        public void setFirstName(String n) {
            firstName = n;
        }

        public String getLastName() {
            return lastName;
        }

        public void setLastName(String n) {
            lastName = n;
        }
    }

    // for [databind#1345], emulate way Lombok embellishes classes
    static class Foo1345 {
        @JsonProperty(access=JsonProperty.Access.READ_ONLY)
        public String id;
        public String name;

        @ConstructorProperties({ "id", "name" })
        public Foo1345(String id, String name) {
            this.id = id;
            this.name = name;
        }

        protected Foo1345() { }
    }

    // [databind#1382]
    static class Foo1382 {
        @JsonProperty(access = JsonProperty.Access.READ_ONLY)
        private List<Long> list = new ArrayList<>();

        List<Long> getList() {
            return list;
        }

        public Foo1382 setList(List<Long> list) {
            this.list = list;
            return this;
        }
    }

    // [databind#1805]
    static class UserWithReadOnly1805 {
        public String name;

        @JsonProperty(access = JsonProperty.Access.READ_ONLY)
        public List<String> getRoles() {
            return Arrays.asList("admin", "monitor");
        }
    }

    // [databind#1805]
    @JsonIgnoreProperties(value={ "roles" }, allowGetters=true)
    static class UserAllowGetters1805 {
        public String name;

        public List<String> getRoles() {
            return Arrays.asList("admin", "monitor");
        }
    }

    // [databind#2779]: ignorable property renaming
    static class Bean2779 {
        String works;

        @JsonProperty(value = "t", access = JsonProperty.Access.READ_ONLY)
        public String getDoesntWork() {
            return "pleaseFixThisBug";
        }

        public String getWorks() {
            return works;
        }

        public void setWorks(String works) {
            this.works = works;
        }
    }

    // for [databind#2951], add feature to inverse access logic
    static class ReadAWriteB {
        @JsonProperty(access=JsonProperty.Access.READ_ONLY)
        public int a = 1;

        @JsonProperty(access=JsonProperty.Access.WRITE_ONLY)
        public int b = 2;
    }

    // `WRITE_ONLY` on an accessor whose Java name differs from the property
    // name (so it only joins the getter's property when renamed)
    static class WriteOnlyCreatorParam {
        private final String name, password;

        @JsonCreator
        public WriteOnlyCreatorParam(@JsonProperty("name") String name,
                @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY) String pwd) {
            this.name = name;
            password = pwd;
        }

        public String getName() { return name; }
        public String getPassword() { return password; }
    }

    static class WriteOnlyRenamedField {
        public String name = "n";

        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        private String pwd = "secret";

        public String getPassword() { return pwd; }
    }

    static class WriteOnlyRenamedSetter {
        public String name = "n";

        private String pwd = "secret";

        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        public void setPwd(String pwd) { this.pwd = pwd; }

        public String getPassword() { return pwd; }
    }

    // ... and the same cases, but where the property that owns the name already has
    // an accessor of the kind being merged in
    static class WriteOnlyRenamedSetterWithSetter {
        private String pwd = "secret";

        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        public void setPwd(String pwd) { this.pwd = pwd; }

        public void setPassword(String pwd) { this.pwd = pwd; }

        public String getPassword() { return pwd; }
    }

    static class WriteOnlyRenamedFieldWithField {
        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        private String pwd = "secret";

        private String password = "other";

        public String getPassword() { return password; }
    }

    // Multiple explicit names next to an implicit getter: access has to resolve
    // before renaming, or this reaches `explode()` as a name conflict
    static class WriteOnlyNameConflict {
        @JsonProperty(value = "a", access = JsonProperty.Access.WRITE_ONLY)
        public String pwd = "p";

        @JsonProperty("b")
        public void setPwd(String v) { pwd = v; }

        public String getPwd() { return pwd; }
    }

    static class WriteOnlySplitNames {
        @JsonProperty(value = "x", access = JsonProperty.Access.WRITE_ONLY)
        public String a = "fa";

        @JsonProperty("z")
        public String getA() { return "ga"; }
    }

    // `WRITE_ONLY` that declares no name of its own: it does not reach the getter
    // renamed onto its implicit name (behavior predates [databind#6492])
    static class WriteOnlyFieldRenamedGetter {
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        public String password = "s";

        @JsonProperty("password")
        public String getSecret() { return password; }
    }

    static class ReadOnlyGetterOverRenamedWriteOnly {
        @JsonProperty(value = "secret", access = JsonProperty.Access.WRITE_ONLY)
        private String pwd = "w";

        @JsonProperty(value = "secret", access = JsonProperty.Access.READ_ONLY)
        public String getOther() { return "r"; }
    }

    static class ReadWriteGetterOverRenamedWriteOnly {
        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        public void setPwd(String v) { }

        @JsonProperty(access = JsonProperty.Access.READ_WRITE)
        public String getPassword() { return "s"; }
    }

    // `READ_WRITE` on mutator must not make getter of the same name readable
    static class ReadWriteSetterWithRenamedWriteOnly {
        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY)
        private String pwd = "secret";

        @JsonProperty(value = "password", access = JsonProperty.Access.READ_WRITE)
        public void setPwd(String v) { pwd = v; }

        public String getPassword() { return pwd; }
    }

    // Only name "x" is write-only: "z" is not
    static class WriteOnlyOneOfMultipleNames {
        @JsonProperty(value = "x", access = JsonProperty.Access.WRITE_ONLY)
        public String a = "A";

        @JsonProperty("z")
        public void setA(String v) { a = v; }

        public String getX() { return "X"; }
        public String getZ() { return "Z"; }
    }

    static class ReadOnlyRenamedInverted {
        @JsonProperty(value = "password", access = JsonProperty.Access.READ_ONLY)
        private String pwd = "secret";

        public String getPassword() { return pwd; }
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    // [databind#935]
    @Test
    public void testReadOnlyAndWriteOnly() throws Exception
    {
        String json = MAPPER.writeValueAsString(new ReadXWriteY());
        assertEquals("{\"x\":1}", json);

        ReadXWriteY result = MAPPER.readValue("{\"x\":5, \"y\":6}", ReadXWriteY.class);
        assertNotNull(result);
        assertEquals(1, result.x);
        assertEquals(6, result.y);
    }

    @Test
    public void testReadOnly935() throws Exception
    {
        String json = MAPPER.writeValueAsString(new Pojo935());
        Pojo935 result = MAPPER.readValue(json, Pojo935.class);
        assertNotNull(result);
    }

    // [databind#1345]
    @Test
    public void testReadOnly1345() throws Exception
    {
        Foo1345 result = MAPPER.readValue("{\"name\":\"test\"}", Foo1345.class);
        assertNotNull(result);
        assertEquals("test", result.name);
        assertNull(result.id);
    }

    // [databind#1382]
    @Test
    public void testReadOnly1382() throws Exception
    {
        String payload = "{\"list\":[1,2,3,4]}";
        Foo1382 foo = MAPPER.readValue(payload, Foo1382.class);
        assertTrue(foo.getList().isEmpty(), "List should be empty");
    }

    // [databind#1805]
    @Test
    public void testViaReadOnly() throws Exception {
        UserWithReadOnly1805 user = new UserWithReadOnly1805();
        user.name = "foo";
        String json = MAPPER.writeValueAsString(user);
        UserWithReadOnly1805 result = MAPPER.readValue(json, UserWithReadOnly1805.class);
        assertNotNull(result);
    }

    // [databind#1805]
    @Test
    public void testUsingAllowGetters() throws Exception {
        UserAllowGetters1805 user = new UserAllowGetters1805();
        user.name = "foo";
        String json = MAPPER.writeValueAsString(user);
        assertTrue(json.contains("roles"));
        UserAllowGetters1805 result = MAPPER.readValue(json, UserAllowGetters1805.class);
        assertNotNull(result);
    }

    // [databind#2779]: ignorable property renaming
    @Test
    public void testIssue2779() throws Exception
    {
        Bean2779 bean = new Bean2779();
        bean.setWorks("works");

        String json = MAPPER.writeValueAsString(bean);
        Bean2779 newBean = MAPPER.readValue(json, Bean2779.class);
        assertNotNull(newBean);
    }

    // [databind#2951] add feature to inverse access logic
    @Test
    public void testInverseReadOnlyAndWriteOnly() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(MapperFeature.INVERSE_READ_WRITE_ACCESS)
                .build();

        String json = mapper.writeValueAsString(new ReadAWriteB());
        assertEquals("{\"b\":2}", json);

        ReadAWriteB result = mapper.readValue("{\"a\":5, \"b\":6}", ReadAWriteB.class);
        assertNotNull(result);
        assertEquals(5, result.a);
        assertEquals(2, result.b);
    }

    @Test
    public void writeOnlyRenamedCreatorParam() throws Exception
    {
        String json = MAPPER.writeValueAsString(new WriteOnlyCreatorParam("n", "secret"));
        assertEquals("""
                {"name":"n"}""", json);

        WriteOnlyCreatorParam result = MAPPER.readValue("""
                {"name":"n","password":"secret"}""", WriteOnlyCreatorParam.class);
        assertEquals("secret", result.getPassword());
    }

    @Test
    public void writeOnlyRenamedField() throws Exception
    {
        assertEquals("""
                {"name":"n"}""", MAPPER.writeValueAsString(new WriteOnlyRenamedField()));
    }

    @Test
    public void writeOnlyRenamedSetter() throws Exception
    {
        assertEquals("""
                {"name":"n"}""", MAPPER.writeValueAsString(new WriteOnlyRenamedSetter()));

        WriteOnlyRenamedSetter result = MAPPER.readValue("""
                {"password":"other"}""", WriteOnlyRenamedSetter.class);
        assertEquals("other", result.getPassword());
    }

    @Test
    public void writeOnlyRenamedSetterWithExistingSetter() throws Exception
    {
        assertEquals("{}",
                MAPPER.writeValueAsString(new WriteOnlyRenamedSetterWithSetter()));

        WriteOnlyRenamedSetterWithSetter result = MAPPER.readValue("""
                {"password":"other"}""", WriteOnlyRenamedSetterWithSetter.class);
        assertEquals("other", result.getPassword());
    }

    @Test
    public void writeOnlyRenamedFieldWithExistingField() throws Exception
    {
        assertEquals("{}",
                MAPPER.writeValueAsString(new WriteOnlyRenamedFieldWithField()));
    }

    @Test
    public void writeOnlyWithConflictingNames() throws Exception
    {
        assertEquals("{}", MAPPER.writeValueAsString(new WriteOnlyNameConflict()));
    }

    @Test
    public void writeOnlyWithSplitNames() throws Exception
    {
        assertEquals("{}", MAPPER.writeValueAsString(new WriteOnlySplitNames()));
    }

    @Test
    public void writeOnlyFieldWithRenamedGetter() throws Exception
    {
        assertEquals("""
                {"password":"s"}""",
                MAPPER.writeValueAsString(new WriteOnlyFieldRenamedGetter()));
    }

    @Test
    public void readOnlyGetterOverRenamedWriteOnly() throws Exception
    {
        assertEquals("""
                {"secret":"r"}""",
                MAPPER.writeValueAsString(new ReadOnlyGetterOverRenamedWriteOnly()));
    }

    @Test
    public void readWriteGetterOverRenamedWriteOnly() throws Exception
    {
        assertEquals("""
                {"password":"s"}""",
                MAPPER.writeValueAsString(new ReadWriteGetterOverRenamedWriteOnly()));
    }

    @Test
    public void readWriteSetterWithRenamedWriteOnly() throws Exception
    {
        assertEquals("{}",
                MAPPER.writeValueAsString(new ReadWriteSetterWithRenamedWriteOnly()));
    }

    @Test
    public void writeOnlyOneOfMultipleNames() throws Exception
    {
        assertEquals("""
                {"z":"Z"}""",
                MAPPER.writeValueAsString(new WriteOnlyOneOfMultipleNames()));
    }

    // With inverted access `READ_ONLY` means `WRITE_ONLY`
    @Test
    public void writeOnlyRenamedWithInvertedAccess() throws Exception
    {
        assertEquals("{}", jsonMapperBuilder()
                .enable(MapperFeature.INVERSE_READ_WRITE_ACCESS)
                .build()
                .writeValueAsString(new ReadOnlyRenamedInverted()));
    }
}
