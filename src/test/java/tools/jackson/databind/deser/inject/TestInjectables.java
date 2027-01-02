package tools.jackson.databind.deser.inject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.exc.MissingInjectableValueException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.introspect.AnnotatedField;
import tools.jackson.databind.introspect.AnnotatedMember;
import tools.jackson.databind.introspect.AnnotatedMethod;
import tools.jackson.databind.introspect.AnnotatedParameter;
import tools.jackson.databind.introspect.BeanPropertyDefinition;
import tools.jackson.databind.introspect.JacksonAnnotationIntrospector;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class TestInjectables extends DatabindTestUtil
{
    static class InjectedBean
    {
        @JacksonInject
        protected String stuff;

        @JacksonInject("myId")
        protected String otherStuff;

        protected long third;

        public int value;

        @JacksonInject
        public void injectThird(long v) {
            third = v;
        }
    }

    static class CtorBean {
        protected String name;
        protected int age;

        public CtorBean(@JacksonInject String n, @JsonProperty("age") int a)
        {
            name = n;
            age = a;
        }
    }

    static class CtorBean2 {
        protected String name;
        protected Integer age;

        public CtorBean2(@JacksonInject String n, @JacksonInject("number") Integer a)
        {
            name = n;
            age = a;
        }
    }

    // [databind#77]
    static class TransientBean {
        @JacksonInject("transient")
        transient Object injected;

        public int value;
    }

    // [databind#471]
    static class Bean471 {

        protected final Object constructorInjected;
        protected final String constructorValue;

        @JacksonInject("field_injected") protected Object fieldInjected;
        @JsonProperty("field_value") protected String fieldValue;

        protected Object methodInjected;
        protected String methodValue;

        public int x;

        @JsonCreator
        private Bean471(@JacksonInject("constructor_injected") Object constructorInjected,
                @JsonProperty("constructor_value") String constructorValue) {
            this.constructorInjected = constructorInjected;
            this.constructorValue = constructorValue;
        }

        @JacksonInject("method_injected")
        private void setMethodInjected(Object methodInjected) {
            this.methodInjected = methodInjected;
        }

        @JsonProperty("method_value")
        public void setMethodValue(String methodValue) {
            this.methodValue = methodValue;
        }
    }

    // [databind#6695]: injectable Fields, Methods wrt logical properties

    static class PrivateFieldBean {
        @JacksonInject("v")
        private String value;
    }

    static class PublicFieldBean {
        @JacksonInject("v")
        public String value;
    }

    static class UseInputTrueFieldBean {
        @JacksonInject(value = "v", useInput = OptBoolean.TRUE)
        public String value;
    }

    static class UseInputTrueDelegatingBean {
        @JacksonInject(value = "v", useInput = OptBoolean.TRUE)
        public String value;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        UseInputTrueDelegatingBean(Map<String, Object> props) {
            value = (String) props.get("value");
        }
    }

    static class UseInputTrueSetterBean {
        String _value;

        @JacksonInject(value = "v", useInput = OptBoolean.TRUE)
        public void setValue(String v) { _value = v; }
    }

    static class SetterBean {
        String _value;

        @JacksonInject("v")
        public void setValue(String v) { _value = v; }
    }

    static class NonSetterMethodBean {
        String _value;

        @JacksonInject("v")
        public void inject(String v) { _value = v; }
    }

    static class RenamedFieldBean {
        @JacksonInject("v")
        @JsonProperty("renamed")
        private String value;
    }

    static class IgnoredFieldBean {
        @JacksonInject("v")
        @JsonIgnore
        public String value;
    }

    static class FieldWithSetterBean {
        @JacksonInject("v")
        private String value;

        public void setValue(String v) { value = v + "/setter"; }
    }

    static class FieldWithGetterBean {
        @JacksonInject("v")
        private String value;

        public String getValue() { return value; }
    }

    static class SnakeCaseBean {
        @JacksonInject("v")
        public String someValue;
    }

    // Field and Creator parameter with same injection id: Creator has precedence
    static class FieldAndCreatorBean {
        @JacksonInject("v")
        String value;

        @JsonCreator
        FieldAndCreatorBean(@JacksonInject("v") @JsonProperty("value") String value) {
            this.value = value;
        }
    }

    // As above, but with Field that needs renaming to be linked with Creator parameter
    static class RenamedFieldAndCreatorBean {
        @JacksonInject("v")
        @JsonProperty("value")
        String _value;

        @JsonCreator
        RenamedFieldAndCreatorBean(@JacksonInject("v") @JsonProperty("value") String v) {
            _value = v;
        }
    }

    // Creator parameter gets injection annotation merged from Field
    static class InjectableFieldAndPlainCreatorBean {
        @JacksonInject("v")
        @JsonProperty("value")
        String _value;

        String _fromCreator;

        @JsonCreator
        InjectableFieldAndPlainCreatorBean(@JsonProperty("value") String v) {
            _fromCreator = v;
        }
    }

    // Field and Creator parameter of same property, but with different injection ids
    static class FieldAndCreatorDifferentIdsBean {
        @JacksonInject("f")
        @JsonProperty("value")
        String _value;

        @JsonCreator
        FieldAndCreatorDifferentIdsBean(@JacksonInject("c") @JsonProperty("value") String v) {
            _value = v;
        }
    }

    // Records names of properties for which injectable values are requested
    // [databind#6201]: `useInput = OptBoolean.FALSE` must drop value from input for
    // Field- and Setter-backed properties too, not just Creator ones
    static class InjectOnlyFieldBean {
        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        public String tenant = "unset";

        public String title = "";
    }

    static class InjectOnlySetterBean {
        String tenant = "unset";
        public String title = "";

        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        public void setTenant(String t) { tenant = t; }
    }

    // Annotation on Field, but binding would use the plain Setter
    static class InjectOnlyFieldWithPlainSetterBean {
        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        String tenant = "unset";

        public String title = "";

        public void setTenant(String t) { tenant = t; }
    }

    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    @JsonPropertyOrder({ "title", "tenant" })
    static class InjectOnlyAsArrayBean {
        public String title = "";

        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        public String tenant = "unset";
    }

    @JsonDeserialize(builder = InjectOnlyBuiltBean.Builder.class)
    static class InjectOnlyBuiltBean {
        public final String tenant, title;

        InjectOnlyBuiltBean(String tenant, String title) {
            this.tenant = tenant;
            this.title = title;
        }

        @JsonPOJOBuilder(withPrefix = "set")
        static class Builder {
            @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
            public String tenant = "unset";

            String title = "";

            public Builder setTitle(String t) { title = t; return this; }

            public InjectOnlyBuiltBean build() { return new InjectOnlyBuiltBean(tenant, title); }
        }
    }

    static class InjectOnlyUnwrappedBean {
        @JsonUnwrapped
        public InjectOnlyFieldBean inner = new InjectOnlyFieldBean();
    }

    static class InjectOnlyAnySetterBean {
        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        public String tenant = "unset";

        public Map<String, Object> leftovers = new LinkedHashMap<>();

        @JsonAnySetter
        public void addLeftover(String name, Object value) { leftovers.put(name, value); }
    }

    static class InjectOnlyAliasBean {
        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        @JsonAlias("tenantId")
        public String tenant = "unset";

        public String title = "";
    }

    static class InjectOnlyAliasAnySetterBean {
        @JacksonInject(value = "tenant", useInput = OptBoolean.FALSE)
        @JsonAlias("tenantId")
        public String tenant = "unset";

        public Map<String, Object> leftovers = new LinkedHashMap<>();

        @JsonAnySetter
        public void addLeftover(String name, Object value) { leftovers.put(name, value); }
    }

    // [databind#5217] An injection id identifies a value, not a single target.
    static class TwoFields {
        @JacksonInject public String first, second;
    }

    static class TwoFieldsWithExplicitId {
        @JacksonInject("v") public String first, second;
    }

    record TwoParameters(@JacksonInject String first, @JacksonInject String second) { }
    record RenamedComponent(@JsonProperty("renamed") @JacksonInject("v") String original) { }

    static class CreatorAndField {
        final String first;
        @JacksonInject public String second;

        @JsonCreator
        CreatorAndField(@JsonProperty("first") @JacksonInject String first) {
            this.first = first;
        }
    }

    // From issue: (final) Fields annotated, Creator parameters (partially) not
    static class CreatorAndFinalField {
        final String s1;
        @JacksonInject private final String s2;

        @JsonCreator
        CreatorAndFinalField(@JacksonInject @JsonProperty("s1") String s1,
                @JsonProperty("s2") String s2) {
            this.s1 = s1;
            this.s2 = s2;
        }

        public String getS1() { return s1; }
        public String getS2() { return s2; }
    }

    static class TwoFinalFields {
        @JacksonInject private final String s1;
        @JacksonInject private final String s2;

        @JsonCreator
        TwoFinalFields(@JsonProperty("s1") String s1, @JsonProperty("s2") String s2) {
            this.s1 = s1;
            this.s2 = s2;
        }

        public String getS1() { return s1; }
        public String getS2() { return s2; }
    }

    // Field can not be associated with Creator parameter by name
    static class RenamedCreatorParameter {
        @JacksonInject("v") private final String tenant;

        @JsonCreator
        RenamedCreatorParameter(@JsonProperty("tenantId")
                @JacksonInject(value = "v", useInput = OptBoolean.TRUE) String t) {
            tenant = "creator:" + t;
        }

        public String getTenant() { return tenant; }
    }

    // Same, but Field not final; and with another, unrelated Field
    static class RenamedCreatorParameterNonFinal {
        @JacksonInject("v") private String tenant;
        @JacksonInject("v") public String other;

        @JsonCreator
        RenamedCreatorParameterNonFinal(@JsonProperty("tenantId")
                @JacksonInject(value = "v", useInput = OptBoolean.TRUE) String t) {
            tenant = "creator:" + t;
        }

        public String getTenant() { return tenant; }
    }

    static class RenamedCreatorParameterAndOtherField {
        @JacksonInject("v") private final String tenant;
        @JacksonInject("v") public String other;

        @JsonCreator
        RenamedCreatorParameterAndOtherField(@JsonProperty("tenantId")
                @JacksonInject(value = "v", useInput = OptBoolean.TRUE) String t) {
            tenant = "creator:" + t;
        }
    }

    // Property of Creator parameter gets removed
    static class IgnoredCreatorParameter {
        @JacksonInject("v") private String tenant;

        @JsonCreator
        IgnoredCreatorParameter(@ImplicitName("tenantId") @JacksonInject("v") String t,
                @ImplicitName("x") int x) {
            tenant = "creator:" + t;
        }

        @JsonIgnore
        public String getTenantId() { return tenant; }
    }

    static class TwoPrefixedFieldsAndCreator {
        @JacksonInject("v") private String _a, _b;

        @JsonCreator
        TwoPrefixedFieldsAndCreator(
                @JsonProperty("a") @JacksonInject(value = "v", useInput = OptBoolean.TRUE) String a,
                @JsonProperty("b") @JacksonInject(value = "v", useInput = OptBoolean.TRUE) String b) {
            _a = "creator:" + a;
            _b = "creator:" + b;
        }
    }

    static class PrefixedFieldAndSetter {
        @JacksonInject("v") private String _foo;
        String observed;

        @JacksonInject("v")
        public void setFoo(String v) { observed = _foo + ":" + v; }
    }

    // Non-visible Fields need to be matched with Setters before renaming
    static class HiddenFieldsWithRenamedSetters {
        @JacksonInject("v") private String foo, bar;
        String observedFoo, observedBar;

        @JsonProperty("s") @JacksonInject("v")
        public void setFoo(String v) { observedFoo = foo + ":" + v; }

        @JsonProperty("t") @JacksonInject("v")
        public void setBar(String v) { observedBar = bar + ":" + v; }
    }

    record RecordWithAlternateCreator(@JacksonInject("v") String a, int b) {
        @JsonCreator
        static RecordWithAlternateCreator of(@JsonProperty("x") @JacksonInject("v") String x) {
            return new RecordWithAlternateCreator("creator:" + x, 1);
        }
    }

    static class DifferentGetterAndSetterNames {
        @JacksonInject("v") private String foo;
        String observed;

        @JsonProperty("g")
        public String getFoo() { return foo; }

        @JsonProperty("s") @JacksonInject("v")
        public void setFoo(String v) { observed = foo + ":" + v; }
    }

    static class DifferentGetterAndCreatorNames {
        @JacksonInject("v") private String foo;

        @JsonCreator
        DifferentGetterAndCreatorNames(@JsonProperty("s") @JacksonInject("v") String foo) {
            this.foo = "creator:" + foo;
        }

        @JsonProperty("g")
        public String getFoo() { return foo; }
    }

    static class ImplicitlyNamedFields {
        @JacksonInject("v") private final String mFoo;
        @JacksonInject("v") private final String mBar;

        @JsonCreator
        ImplicitlyNamedFields(@JsonProperty("foo") @JacksonInject("v") String foo,
                @JsonProperty("bar") @JacksonInject("v") String bar) {
            mFoo = "creator:" + foo;
            mBar = "creator:" + bar;
        }
    }

    static class CreatorWithDifferentSetters {
        @JacksonInject("id") private String value, field;

        @JsonCreator
        CreatorWithDifferentSetters(@JsonProperty("value") @JacksonInject("id") String value,
                @JsonProperty("renamed") @JacksonInject("id") String renamed) {
            this.value = "creator:" + value;
            field = "creator:" + renamed;
        }

        @JacksonInject("other")
        public void setValue(String other) { value += ":" + other; }

        @JsonProperty("renamed") @JacksonInject("other")
        public void setField(String other) { field += ":" + other; }
    }

    static class FieldAndSetter {
        @JacksonInject("v") public String value, other;
        @JsonProperty("renamed") @JacksonInject("v") public String field;
        @JacksonInject("v") public final String fixed;
        String observed;
        @JacksonInject(value = "v", useInput = OptBoolean.FALSE)
        public final String plain;
        public void setPlain(String v) { input = v; }
        String input;

        FieldAndSetter() { fixed = plain = "initial"; }

        @JacksonInject("v")
        public void setFixed(String v) { observed = fixed + ":" + v; }

        @JacksonInject("v")
        public void setValue(String v) { value = "setter:" + v; }

        @JsonProperty("renamed") @JacksonInject("v")
        public void setItem(String v) {
            field = (field == null) ? "setter:" + v : "injected twice";
        }
    }

    static class SnakeCaseCreator {
        @JacksonInject("v") public String userId, other;
        @JacksonInject("v") private final String accountId;
        @JacksonInject("v") public final String orderId; // no getter

        @JsonCreator
        SnakeCaseCreator(@JsonProperty("user_id") @JacksonInject("v") String user,
                @JsonProperty("account_id") @JacksonInject("v") String account,
                @JsonProperty("order_id") @JacksonInject("v") String order) {
            orderId = "creator:" + order;
            userId = "creator:" + user;
            accountId = "creator:" + account;
        }

        public String getAccountId() { return accountId; }
    }

    static class DifferentIds {
        @JsonProperty("value") @JacksonInject(value = "field", useInput = OptBoolean.FALSE)
        public String field;

        @JsonProperty("value") @JacksonInject(value = "setter", useInput = OptBoolean.TRUE)
        public void setOther(String v) { field = v; }
    }

    static class MergedIntoPlainProperty {
        public String value;

        @JsonProperty("value") @JacksonInject(value = "field", useInput = OptBoolean.FALSE)
        public String other;

        @JsonProperty("value") @JacksonInject(value = "setter", useInput = OptBoolean.TRUE)
        public void setOther(String v) { other = v; }
    }

    static class SplitProperty {
        @JsonProperty("a") @JacksonInject("v") public String value;
        String other;

        @JsonProperty("b") @JacksonInject("v")
        public void setValue(String v) { other = v; }
    }

    static class TwoSetters extends UseInputTrueSetterBean {
        String other;

        @JacksonInject(value = "v", useInput = OptBoolean.TRUE)
        public void setOther(String value) { other = value; }
    }

    static class RecordingInjectableValues extends InjectableValues.Std
    {
        private static final long serialVersionUID = 1L;

        final List<String> propertyNames = new ArrayList<>();

        final List<Class<?>> propertyTypes = new ArrayList<>();

        @Override
        public Object findInjectableValue(DeserializationContext ctxt, Object valueId,
                BeanProperty forProperty, Object beanInstance,
                Boolean optional, Boolean useInput)
        {
            propertyNames.add(forProperty.getName());
            propertyTypes.add(forProperty.getType().getRawClass());
            return super.findInjectableValue(ctxt, valueId, forProperty, beanInstance,
                    optional, useInput);
        }
    }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    // [databind#6695]
    private final ObjectMapper STRICT_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final ObjectMapper SNAKE_CASE_MAPPER = jsonMapperBuilder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build();

    // [databind#6201]
    private final ObjectMapper INJECT_ONLY_MAPPER = jsonMapperBuilder()
            .injectableValues(new InjectableValues.Std().addValue("tenant", "injected"))
            .build();

    private final ObjectMapper INJECT_ONLY_STRICT_MAPPER = INJECT_ONLY_MAPPER.rebuild()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final String INJECT_ONLY_DOC = """
            {"tenant":"from-input","title":"x"}
            """;

    @Test
    public void testSimple() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
            .injectableValues(new InjectableValues.Std()
            .addValue(String.class, "stuffValue")
            .addValue("myId", "xyz")
            .addValue(Long.TYPE, Long.valueOf(37))
            )
            .build();
        InjectedBean bean = mapper.readValue("{\"value\":3}", InjectedBean.class);
        assertEquals(3, bean.value);
        assertEquals("stuffValue", bean.stuff);
        assertEquals("xyz", bean.otherStuff);
        assertEquals(37L, bean.third);
    }

    @Test
    public void testWithCtors() throws Exception
    {
        CtorBean bean = MAPPER.readerFor(CtorBean.class)
            .with(new InjectableValues.Std()
                .addValue(String.class, "Bubba"))
            .readValue("{\"age\":55}");
        assertEquals(55, bean.age);
        assertEquals("Bubba", bean.name);
    }

    @Test
    public void testTwoInjectablesViaCreator() throws Exception
    {
        CtorBean2 bean = MAPPER.readerFor(CtorBean2.class)
                .with(new InjectableValues.Std()
                    .addValue(String.class, "Bob")
                    .addValue("number", Integer.valueOf(13))
                ).readValue("{ }");
        assertEquals(Integer.valueOf(13), bean.age);
        assertEquals("Bob", bean.name);
    }

    // [databind#471]
    @Test
    public void testIssue471() throws Exception
    {
        final Object constructorInjected = "constructorInjected";
        final Object methodInjected = "methodInjected";
        final Object fieldInjected = "fieldInjected";

        ObjectMapper mapper = jsonMapperBuilder()
                .injectableValues(new InjectableValues.Std()
                                .addValue("constructor_injected", constructorInjected)
                                .addValue("method_injected", methodInjected)
                                .addValue("field_injected", fieldInjected))
                .build();
        Bean471 bean = mapper.readValue(a2q(
"{'x':13,'constructor_value':'constructor','method_value':'method','field_value':'field'}"),
                Bean471.class);

        /* Assert *SAME* instance */
        assertSame(constructorInjected, bean.constructorInjected);
        assertSame(methodInjected, bean.methodInjected);
        assertSame(fieldInjected, bean.fieldInjected);

        /* Check that basic properties still work (better safe than sorry) */
        assertEquals("constructor", bean.constructorValue);
        assertEquals("method", bean.methodValue);
        assertEquals("field", bean.fieldValue);

        assertEquals(13, bean.x);
    }

    // [databind#77]
    @Test
    public void testTransientField() throws Exception
    {
        TransientBean bean = MAPPER.readerFor(TransientBean.class)
                .with(new InjectableValues.Std()
                        .addValue("transient", "Injected!"))
                .readValue("{\"value\":28}");
        assertEquals(28, bean.value);
        assertEquals("Injected!", bean.injected);
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#6695]: injection without property
    /**********************************************************************
     */

    // Non-visible Field: injected, but not a property to bind
    @Test
    void privateFieldInjectedButNotBound() throws Exception
    {
        PrivateFieldBean bean = _reader(PrivateFieldBean.class).readValue("{}");
        assertEquals("injected", bean.value);

        assertThrows(UnrecognizedPropertyException.class,
                () -> _reader(PrivateFieldBean.class).readValue("""
                        {"value":"input"}
                        """));
    }

    // Method that is not a setter: injected, but not a property to bind
    @Test
    void nonSetterMethodInjectedButNotBound() throws Exception
    {
        NonSetterMethodBean bean = _reader(NonSetterMethodBean.class).readValue("{}");
        assertEquals("injected", bean._value);

        assertThrows(UnrecognizedPropertyException.class,
                () -> _reader(NonSetterMethodBean.class).readValue("""
                        {"inject":"input"}
                        """));
    }

    // Ignored Field is still injected: input value ignored
    @Test
    void ignoredFieldInjected() throws Exception
    {
        IgnoredFieldBean bean = _reader(IgnoredFieldBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("injected", bean.value);
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#6695]: injection with property
    /**********************************************************************
     */

    @Test
    void publicFieldInjectedAndBound() throws Exception
    {
        PublicFieldBean bean = _reader(PublicFieldBean.class).readValue("{}");
        assertEquals("injected", bean.value);

        bean = _reader(PublicFieldBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean.value);
    }

    // With `useInput` of TRUE, value from input has precedence; but without
    // one, value is to be injected
    @Test
    void useInputTrueField() throws Exception
    {
        UseInputTrueFieldBean bean = _reader(UseInputTrueFieldBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean.value);

        bean = _reader(UseInputTrueFieldBean.class).readValue("{}");
        assertEquals("injected", bean.value);
    }

    // Existing value not to be overwritten when updating
    @Test
    void useInputTrueFieldWhenUpdating() throws Exception
    {
        UseInputTrueFieldBean bean = new UseInputTrueFieldBean();
        bean.value = "existing";
        _reader(UseInputTrueFieldBean.class).withValueToUpdate(bean).readValue("{}");
        assertEquals("existing", bean.value);
    }

    // Nor value assigned by delegating Creator
    @Test
    void useInputTrueFieldWithDelegatingCreator() throws Exception
    {
        UseInputTrueDelegatingBean bean = _reader(UseInputTrueDelegatingBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean.value);
    }

    @Test
    void useInputTrueSetter() throws Exception
    {
        UseInputTrueSetterBean bean = _reader(UseInputTrueSetterBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean._value);

        bean = _reader(UseInputTrueSetterBean.class).readValue("{}");
        assertEquals("injected", bean._value);
    }

    @Test
    void setterInjectedAndBound() throws Exception
    {
        SetterBean bean = _reader(SetterBean.class).readValue("{}");
        assertEquals("injected", bean._value);

        bean = _reader(SetterBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean._value);
    }

    @Test
    void renamedFieldInjectedAndBound() throws Exception
    {
        RenamedFieldBean bean = _reader(RenamedFieldBean.class).readValue("{}");
        assertEquals("injected", bean.value);

        bean = _reader(RenamedFieldBean.class).readValue("""
                {"renamed":"input"}
                """);
        assertEquals("input", bean.value);
    }

    // Injection directly via annotated Field, binding via Setter
    @Test
    void fieldWithSetter() throws Exception
    {
        FieldWithSetterBean bean = _reader(FieldWithSetterBean.class).readValue("{}");
        assertEquals("injected", bean.value);

        bean = _reader(FieldWithSetterBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input/setter", bean.value);
    }

    // Field "pulled in" as mutator due to visible Getter
    @Test
    void fieldWithGetter() throws Exception
    {
        FieldWithGetterBean bean = _reader(FieldWithGetterBean.class).readValue("{}");
        assertEquals("injected", bean.value);

        bean = _reader(FieldWithGetterBean.class).readValue("""
                {"value":"input"}
                """);
        assertEquals("input", bean.value);
    }

    @Test
    void fieldWithNamingStrategy() throws Exception
    {
        SnakeCaseBean bean = _reader(SNAKE_CASE_MAPPER, SnakeCaseBean.class,
                new RecordingInjectableValues()).readValue("{}");
        assertEquals("injected", bean.someValue);

        bean = _reader(SNAKE_CASE_MAPPER, SnakeCaseBean.class,
                new RecordingInjectableValues()).readValue("""
                {"some_value":"input"}
                """);
        assertEquals("input", bean.someValue);
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#6695]: name of property passed to `InjectableValues`
    /**********************************************************************
     */

    @Test
    void propertyNamesForInjection() throws Exception
    {
        assertEquals(List.of("value"), _injectedNames(STRICT_MAPPER, PrivateFieldBean.class));
        assertEquals(List.of("value"), _injectedNames(STRICT_MAPPER, PublicFieldBean.class));
        assertEquals(List.of("value"), _injectedNames(STRICT_MAPPER, SetterBean.class));
        assertEquals(List.of("inject"), _injectedNames(STRICT_MAPPER, NonSetterMethodBean.class));
        assertEquals(List.of("renamed"), _injectedNames(STRICT_MAPPER, RenamedFieldBean.class));
        assertEquals(List.of("value"), _injectedNames(STRICT_MAPPER, IgnoredFieldBean.class));
        assertEquals(List.of("value"), _injectedNames(STRICT_MAPPER, FieldWithSetterBean.class));
        assertEquals(List.of("some_value"), _injectedNames(SNAKE_CASE_MAPPER, SnakeCaseBean.class));
    }

    // Type is that of value to inject: for Methods, parameter (not return) type
    @Test
    void propertyTypesForInjection() throws Exception
    {
        for (Class<?> type : List.of(PrivateFieldBean.class, PublicFieldBean.class,
                SetterBean.class, NonSetterMethodBean.class)) {
            RecordingInjectableValues injectables = new RecordingInjectableValues();
            _reader(STRICT_MAPPER, type, injectables).readValue("{}");
            assertEquals(List.of(String.class), injectables.propertyTypes, type.getName());
        }
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#6695]: introspection
    /**********************************************************************
     */

    @SuppressWarnings("deprecation") // findInjectables()
    @Test
    void injectablePropertiesIncludedInProperties() throws Exception
    {
        for (Class<?> type : List.of(PublicFieldBean.class, SetterBean.class,
                FieldWithSetterBean.class, FieldWithGetterBean.class)) {
            BeanDescription beanDesc = _introspect(type);
            List<BeanPropertyDefinition> injectables = beanDesc.findInjectableProperties();
            assertEquals(1, injectables.size(), type.getName());
            BeanPropertyDefinition prop = injectables.get(0);
            assertEquals("value", prop.getName());
            assertEquals("v", prop.findInjectionDefinition().getId());
            assertSame(beanDesc.findInjectables().get("v"), prop.findInjectionMember());

            // is one of regular properties
            assertEquals(1, beanDesc.findProperties().size());
            assertSame(beanDesc.findProperties().get(0), prop);
        }
        // Injection directly via Field, even with Setter
        assertInstanceOf(AnnotatedField.class, _introspect(FieldWithSetterBean.class)
                .findInjectableProperties().get(0).findInjectionMember());

        // Renaming should work too
        BeanDescription beanDesc = _introspect(RenamedFieldBean.class);
        assertEquals(1, beanDesc.findInjectableProperties().size());
        assertEquals("renamed", beanDesc.findInjectableProperties().get(0).getName());
        assertSame(beanDesc.findProperties().get(0), beanDesc.findInjectableProperties().get(0));
    }

    @SuppressWarnings("deprecation") // findInjectables()
    @Test
    void injectionOnlyPropertiesNotIncludedInProperties() throws Exception
    {
        for (Class<?> type : List.of(PrivateFieldBean.class, IgnoredFieldBean.class)) {
            BeanDescription beanDesc = _introspect(type);
            assertEquals(0, beanDesc.findProperties().size(), type.getName());
            List<BeanPropertyDefinition> injectables = beanDesc.findInjectableProperties();
            assertEquals(1, injectables.size(), type.getName());
            BeanPropertyDefinition prop = injectables.get(0);
            assertEquals("value", prop.getName());
            assertEquals("v", prop.findInjectionDefinition().getId());
            assertSame(beanDesc.findInjectables().get("v"), prop.findInjectionMember());
        }
        BeanDescription beanDesc = _introspect(NonSetterMethodBean.class);
        assertEquals(0, beanDesc.findProperties().size());
        assertEquals(1, beanDesc.findInjectableProperties().size());
        BeanPropertyDefinition prop = beanDesc.findInjectableProperties().get(0);
        assertEquals("inject", prop.getName());
        assertInstanceOf(AnnotatedMethod.class, prop.findInjectionMember());
    }

    // Injected via Creator, not Field: also when Field is explicitly renamed
    @SuppressWarnings("deprecation") // findInjectables()
    @Test
    void creatorPropertyWithInjection() throws Exception
    {
        for (Class<?> type : List.of(FieldAndCreatorBean.class,
                RenamedFieldAndCreatorBean.class)) {
            BeanDescription beanDesc = _introspect(type);
            assertEquals(0, beanDesc.findInjectableProperties().size(), type.getName());
            assertEquals(0, beanDesc.findInjectables().size(), type.getName());

            assertEquals(1, beanDesc.findProperties().size(), type.getName());
            BeanPropertyDefinition prop = beanDesc.findProperties().get(0);
            assertEquals("v", prop.findInjectionDefinition().getId());
            assertInstanceOf(AnnotatedParameter.class, prop.findInjectionMember());
        }
    }

    // Creator parameter has precedence for the property; Field still injected
    @Test
    void creatorPropertyAndFieldWithDifferentInjectionIds() throws Exception
    {
        BeanDescription beanDesc = _introspect(FieldAndCreatorDifferentIdsBean.class);
        assertEquals(1, beanDesc.findProperties().size());
        BeanPropertyDefinition prop = beanDesc.findProperties().get(0);
        assertEquals("c", prop.findInjectionDefinition().getId());
        assertInstanceOf(AnnotatedParameter.class, prop.findInjectionMember());

        assertEquals(1, beanDesc.findInjectableProperties().size());
        BeanPropertyDefinition injectable = beanDesc.findInjectableProperties().get(0);
        assertNotSame(prop, injectable);
        assertEquals("f", injectable.findInjectionDefinition().getId());
        assertInstanceOf(AnnotatedField.class, injectable.findInjectionMember());
    }

    // Creator parameter has injection annotation merged from Field: has precedence
    // for the property, with Field still injected, under name of the property
    @Test
    void creatorPropertyWithInjectionMergedFromField() throws Exception
    {
        BeanDescription beanDesc = _introspect(InjectableFieldAndPlainCreatorBean.class);
        assertEquals(1, beanDesc.findProperties().size());
        BeanPropertyDefinition prop = beanDesc.findProperties().get(0);
        assertEquals("v", prop.findInjectionDefinition().getId());
        assertInstanceOf(AnnotatedParameter.class, prop.findInjectionMember());

        assertEquals(1, beanDesc.findInjectableProperties().size());
        BeanPropertyDefinition injectable = beanDesc.findInjectableProperties().get(0);
        assertEquals("value", injectable.getName());
        assertEquals("v", injectable.findInjectionDefinition().getId());
        assertInstanceOf(AnnotatedField.class, injectable.findInjectionMember());

        RecordingInjectableValues injectables = new RecordingInjectableValues();
        InjectableFieldAndPlainCreatorBean bean = _reader(STRICT_MAPPER,
                InjectableFieldAndPlainCreatorBean.class, injectables).readValue("{}");
        assertEquals("injected", bean._fromCreator);
        assertEquals("injected", bean._value);
        assertEquals(List.of("value", "value"), injectables.propertyNames);
    }

    @Test
    void noInjectionForRegularProperties() throws Exception
    {
        BeanDescription beanDesc = _introspect(Point.class);
        assertEquals(0, beanDesc.findInjectableProperties().size());
        assertEquals(2, beanDesc.findProperties().size());
        for (BeanPropertyDefinition prop : beanDesc.findProperties()) {
            assertNull(prop.findInjectionDefinition());
            assertNull(prop.findInjectionMember());
        }
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#6201]: `useInput = OptBoolean.FALSE` for Fields, Methods
    /**********************************************************************
     */

    @Test
    void injectOnlyField() throws Exception {
        assertEquals("injected", INJECT_ONLY_MAPPER.readValue(INJECT_ONLY_DOC, InjectOnlyFieldBean.class).tenant);
    }

    @Test
    void injectOnlySetter() throws Exception {
        assertEquals("injected", INJECT_ONLY_MAPPER.readValue(INJECT_ONLY_DOC, InjectOnlySetterBean.class).tenant);
    }

    @Test
    void injectOnlyFieldWithPlainSetter() throws Exception {
        assertEquals("injected", INJECT_ONLY_MAPPER.readValue(INJECT_ONLY_DOC, InjectOnlyFieldWithPlainSetterBean.class).tenant);
    }

    @Test
    void injectOnlyAsArray() throws Exception {
        InjectOnlyAsArrayBean bean = INJECT_ONLY_MAPPER.readValue("""
                ["x","from-input"]
                """, InjectOnlyAsArrayBean.class);
        assertEquals("injected", bean.tenant);
        assertEquals("x", bean.title);
    }

    @Test
    void injectOnlyWithBuilder() throws Exception {
        assertEquals("injected", INJECT_ONLY_MAPPER.readValue(INJECT_ONLY_DOC, InjectOnlyBuiltBean.class).tenant);
    }

    @Test
    void injectOnlyWhenUnwrapped() throws Exception {
        assertEquals("injected", INJECT_ONLY_MAPPER.readValue(INJECT_ONLY_DOC, InjectOnlyUnwrappedBean.class).inner.tenant);
    }

    // Value from input must not reach the any-setter either
    @Test
    void injectOnlyWithAnySetter() throws Exception {
        InjectOnlyAnySetterBean bean = INJECT_ONLY_MAPPER.readValue("""
                {"tenant":"from-input"}
                """, InjectOnlyAnySetterBean.class);
        assertEquals("injected", bean.tenant);
        assertEquals(0, bean.leftovers.size());
    }

    @Test
    void injectOnlyWhenUpdating() throws Exception {
        InjectOnlyFieldBean bean = INJECT_ONLY_MAPPER.readerForUpdating(new InjectOnlyFieldBean()).readValue(INJECT_ONLY_DOC);
        assertEquals("injected", bean.tenant);
    }

    // Value from input under an alias must be dropped too
    @Test
    void injectOnlyWithAlias() throws Exception {
        InjectOnlyAliasBean bean = INJECT_ONLY_STRICT_MAPPER.readValue("""
                {"tenantId":"from-input","title":"x"}
                """, InjectOnlyAliasBean.class);
        assertEquals("injected", bean.tenant);
        assertEquals("x", bean.title);
    }

    @Test
    void injectOnlyWithAliasAndAnySetter() throws Exception {
        InjectOnlyAliasAnySetterBean bean = INJECT_ONLY_MAPPER.readValue("""
                {"tenantId":"from-input"}
                """, InjectOnlyAliasAnySetterBean.class);
        assertEquals("injected", bean.tenant);
        assertEquals(0, bean.leftovers.size());
    }

    @Test
    void injectOnlyCaseInsensitive() throws Exception {
        ObjectMapper mapper = INJECT_ONLY_STRICT_MAPPER.rebuild()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .build();
        InjectOnlyFieldBean bean = mapper.readValue("""
                {"TENANT":"from-input","title":"x"}
                """, InjectOnlyFieldBean.class);
        assertEquals("injected", bean.tenant);
        assertEquals("x", bean.title);
    }

    // [databind#5217] Shared injection ids and accessor precedence
    @Test
    void missingValueForSharedId() {
        for (Class<?> type : List.of(TwoFields.class, TwoParameters.class, CreatorAndField.class)) {
            MissingInjectableValueException e = assertThrows(MissingInjectableValueException.class,
                    () -> MAPPER.readValue("{}", type), type.getName());
            assertEquals(String.class.getName(), e.getValueId());
        }
    }

    @Test
    void sharedIdOnFields() {
        TwoFields implicit = MAPPER.readerFor(TwoFields.class)
                .with(new InjectableValues.Std().addValue(String.class, "injected")).readValue("{}");
        assertEquals("injected", implicit.first);
        assertEquals("injected", implicit.second);

        TwoFieldsWithExplicitId explicit = _reader(TwoFieldsWithExplicitId.class).readValue("{}");
        assertEquals("injected", explicit.first);
        assertEquals("injected", explicit.second);
    }

    @Test
    void sharedIdOnCreatorParametersAndFields() {
        ObjectReader reader = MAPPER.reader()
                .with(new InjectableValues.Std().addValue(String.class, "injected"));
        TwoParameters pair = reader.forType(TwoParameters.class).readValue("{}");
        assertEquals(new TwoParameters("injected", "injected"), pair);

        CreatorAndField bean = reader.forType(CreatorAndField.class).readValue("{}");
        assertEquals("injected", bean.first);
        assertEquals("injected", bean.second);

        CreatorAndFinalField mixed = reader.forType(CreatorAndFinalField.class).readValue("{}");
        assertEquals("injected", mixed.getS1());
        assertEquals("injected", mixed.getS2());

        TwoFinalFields fields = reader.forType(TwoFinalFields.class).readValue("{}");
        assertEquals("injected", fields.getS1());
        assertEquals("injected", fields.getS2());
    }

    @Test
    void creatorMasksFieldWithDifferentName() {
        ObjectReader reader = _reader(RenamedCreatorParameter.class);
        assertEquals("creator:injected",
                ((RenamedCreatorParameter) reader.readValue("{}")).tenant);
        assertEquals("creator:input",
                ((RenamedCreatorParameter) reader.readValue("{\"tenantId\":\"input\"}")).tenant);

        DifferentGetterAndCreatorNames names = _reader(DifferentGetterAndCreatorNames.class)
                .readValue("{}");
        assertEquals("creator:injected", names.foo);
    }

    @Test
    void creatorMasksFieldWithDifferentNameAndOtherField() {
        final String json = "{\"tenantId\":\"input\"}";
        RenamedCreatorParameterNonFinal nonFinal = _reader(RenamedCreatorParameterNonFinal.class)
                .readValue(json);
        assertEquals("creator:input", nonFinal.tenant);
        assertEquals("injected", nonFinal.other);

        RenamedCreatorParameterAndOtherField bean = _reader(RenamedCreatorParameterAndOtherField.class)
                .readValue(json);
        assertEquals("creator:input", bean.tenant);
        assertEquals("injected", bean.other);
    }

    @Test
    void creatorMasksMultipleFieldsWithDifferentNames() {
        TwoPrefixedFieldsAndCreator bean = _reader(TwoPrefixedFieldsAndCreator.class)
                .readValue("{\"a\":\"input\"}");
        assertEquals("creator:input", bean._a);
        assertEquals("creator:injected", bean._b);
    }

    @Test
    void ignoredCreatorParameterMasksField() {
        ObjectMapper mapper = jsonMapperBuilder()
                .annotationIntrospector(new ImplicitNameIntrospector())
                .build();
        IgnoredCreatorParameter bean = _reader(mapper, IgnoredCreatorParameter.class,
                new RecordingInjectableValues()).readValue("{}");
        assertEquals("creator:injected", bean.tenant);
    }

    @Test
    void setterMasksFieldWithDifferentName() {
        PrefixedFieldAndSetter prefixed = _reader(PrefixedFieldAndSetter.class).readValue("{}");
        assertEquals("null:injected", prefixed.observed);

        DifferentGetterAndSetterNames names = _reader(DifferentGetterAndSetterNames.class)
                .readValue("{}");
        assertEquals("null:injected", names.observed);
    }

    @Test
    void renamedSettersMaskHiddenFields() {
        HiddenFieldsWithRenamedSetters bean = _reader(HiddenFieldsWithRenamedSetters.class)
                .readValue("{}");
        assertEquals("null:injected", bean.observedFoo);
        assertEquals("null:injected", bean.observedBar);
    }

    @Test
    void creatorMasksFieldsWithImplicitNames() {
        ObjectMapper mapper = jsonMapperBuilder()
                .annotationIntrospector(new JacksonAnnotationIntrospector() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public String findImplicitPropertyName(MapperConfig<?> config, AnnotatedMember m) {
                        return switch (m.getName()) {
                        case "mFoo" -> "foo";
                        case "mBar" -> "bar";
                        default -> super.findImplicitPropertyName(config, m);
                        };
                    }
                }).build();
        ImplicitlyNamedFields bean = _reader(mapper, ImplicitlyNamedFields.class,
                new RecordingInjectableValues()).readValue("{}");
        assertEquals("creator:injected", bean.mFoo);
        assertEquals("creator:injected", bean.mBar);
    }

    @Test
    void recordFieldsNotInjected() {
        assertEquals(new RecordWithAlternateCreator("creator:injected", 1),
                _reader(RecordWithAlternateCreator.class).readValue("{}"));
    }

    @Test
    void renamedRecordComponentUsesCreator() {
        RenamedComponent bean = _reader(RenamedComponent.class).readValue("{}");
        assertEquals("injected", bean.original());
        assertTrue(_introspect(RenamedComponent.class).findInjectableProperties().isEmpty());
    }

    @Test
    void creatorMasksHiddenFieldsWithDifferentSetterId() {
        ObjectReader reader = MAPPER.reader()
                .with(new InjectableValues.Std().addValue("id", "one").addValue("other", "two"));
        CreatorWithDifferentSetters bean = reader.forType(CreatorWithDifferentSetters.class).readValue("{}");
        assertEquals("creator:one:two", bean.value);
        assertEquals("creator:one:two", bean.field);
    }

    @Test
    void setterMasksOnlyItsOwnField() {
        FieldAndSetter bean = _reader(FieldAndSetter.class).readValue("{\"plain\":\"input\"}");
        assertEquals("setter:injected", bean.value);
        assertEquals("injected", bean.other);
        assertEquals("setter:injected", bean.field);
        assertEquals("initial:injected", bean.observed);
        assertEquals("injected", bean.plain);
        assertEquals("input", bean.input);
        assertEquals(5, _introspect(FieldAndSetter.class).findInjectableProperties().size());
    }

    @Test
    void creatorMasksFieldAfterNamingStrategy() {
        RecordingInjectableValues values = new RecordingInjectableValues();
        SnakeCaseCreator bean = _reader(SNAKE_CASE_MAPPER, SnakeCaseCreator.class, values).readValue("{}");
        assertEquals(4, values.propertyNames.size());
        assertEquals("creator:injected", bean.userId);
        assertEquals("creator:injected", bean.getAccountId());
        assertEquals("creator:injected", bean.orderId);
        assertEquals("injected", bean.other);
    }

    @Test
    void mergingDifferentIdsPreservesInputPolicy() {
        ObjectReader reader = MAPPER.reader()
                .with(new InjectableValues.Std().addValue("field", "first").addValue("setter", "second"));
        String json = "{\"value\":\"input\"}";
        DifferentIds bean = reader.forType(DifferentIds.class).readValue(json);
        assertEquals("second", bean.field);

        MergedIntoPlainProperty merged = reader.forType(MergedIntoPlainProperty.class).readValue(json);
        assertEquals("input", merged.other);
    }

    @Test
    void distinctExplicitNamesKeepBothTargets() {
        SplitProperty bean = _reader(SplitProperty.class).readValue("{}");
        assertEquals("injected", bean.value);
        assertEquals("injected", bean.other);
        BeanDescription desc = _introspect(SplitProperty.class);
        assertEquals(List.of("a", "b"), desc.findInjectableProperties().stream()
                .map(BeanPropertyDefinition::getName).toList());
    }

    @Test
    void inputOnlyOverridesMatchingSetter() {
        ObjectReader reader = _reader(TwoSetters.class);
        TwoSetters empty = reader.readValue("{}");
        assertEquals("injected", empty._value);
        assertEquals("injected", empty.other);

        TwoSetters partial = reader.readValue("{\"value\":\"input\"}");
        assertEquals("input", partial._value);
        assertEquals("injected", partial.other);
    }

    @SuppressWarnings("deprecation")
    @Test
    void sharedIdExposesBothProperties() {
        BeanDescription desc = _introspect(TwoFields.class);
        List<BeanPropertyDefinition> props = desc.findInjectableProperties();
        assertEquals(List.of("first", "second"),
                props.stream().map(BeanPropertyDefinition::getName).toList());
        for (BeanPropertyDefinition prop : props) {
            assertEquals(String.class.getName(), prop.findInjectionDefinition().getId());
        }
        assertSame(props.get(0).findInjectionMember(), desc.findInjectables().get(String.class.getName()));
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private ObjectReader _reader(ObjectMapper mapper, Class<?> type,
            RecordingInjectableValues injectables) {
        return mapper.readerFor(type).with(injectables.addValue("v", "injected"));
    }

    private ObjectReader _reader(Class<?> type) {
        return _reader(STRICT_MAPPER, type, new RecordingInjectableValues());
    }

    private BeanDescription _introspect(Class<?> type) {
        return ObjectMapperTestAccess.beanDescriptionForDeser(STRICT_MAPPER, type);
    }

    private List<String> _injectedNames(ObjectMapper mapper, Class<?> type) throws Exception
    {
        RecordingInjectableValues injectables = new RecordingInjectableValues();
        _reader(mapper, type, injectables).readValue("{}");
        return injectables.propertyNames;
    }
}
