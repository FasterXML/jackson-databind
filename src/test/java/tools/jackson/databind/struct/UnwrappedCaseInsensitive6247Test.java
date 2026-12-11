package tools.jackson.databind.struct;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6247]: `ACCEPT_CASE_INSENSITIVE_PROPERTIES` not applied to `@JsonUnwrapped` properties
public class UnwrappedCaseInsensitive6247Test extends DatabindTestUtil
{
    static class Inner {
        public String myName;
    }

    static class Outer {
        @JsonUnwrapped(prefix = "inner-")
        public Inner inner;
    }

    static class OuterNoPrefix {
        @JsonUnwrapped
        public Inner inner;
    }

    static class CreatorInner {
        final String myName;

        @JsonCreator
        CreatorInner(@JsonProperty("myName") String myName) {
            this.myName = myName;
        }
    }

    static class CreatorOuter {
        @JsonUnwrapped(prefix = "inner-")
        public CreatorInner inner;
    }

    static class CreatorOuterNoPrefix {
        @JsonUnwrapped
        public CreatorInner inner;
    }

    static class AliasInner {
        @JsonAlias("nickName")
        public String myName;
    }

    static class AliasOuter {
        @JsonUnwrapped
        public AliasInner inner;
    }

    static class Middle {
        @JsonUnwrapped
        public Inner inner;
    }

    static class NestedOuter {
        @JsonUnwrapped
        public Middle middle;
    }

    static class IgnoringInner {
        public String myName;
        public String secret;
    }

    static class IgnoringOuter {
        @JsonUnwrapped
        @JsonIgnoreProperties("secret")
        public IgnoringInner inner;
    }

    // Case-insensitivity enabled for one unwrapped type only
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
    static class CIInner {
        public String title;
    }

    static class CSInner {
        public String foo;
    }

    static class MixedOuter {
        @JsonUnwrapped
        public CIInner ci;

        @JsonUnwrapped
        public CSInner cs;
    }

    static class MixedOuterWithAnySetter {
        @JsonUnwrapped
        public CIInner ci;

        @JsonUnwrapped
        public CSInner cs;

        @JsonAnySetter
        public Map<String, Object> any = new LinkedHashMap<>();
    }

    // Case-sensitive type that unwraps case-insensitive one
    static class CSMiddle {
        @JsonUnwrapped
        public CIInner ci;
    }

    static class OuterOfCSMiddle {
        @JsonUnwrapped
        public CSMiddle middle;
    }

    // Case-insensitive type that unwraps case-sensitive one
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
    static class CIMiddle {
        public String label;

        @JsonUnwrapped
        public CSInner cs;
    }

    static class OuterOfCIMiddle {
        @JsonUnwrapped
        public CIMiddle middle;

        @JsonAnySetter
        public Map<String, Object> any = new LinkedHashMap<>();
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes(@JsonSubTypes.Type(value = PolySub.class, name = "sub"))
    static class PolyBase {
        public int value;
    }

    static class PolySub extends PolyBase { }

    static class PolyOuter {
        @JsonUnwrapped
        public PolyBase poly;
    }

    static class IdCreatorInner {
        final int id;

        @JsonCreator
        IdCreatorInner(@JsonProperty("id") int id) {
            this.id = id;
        }
    }

    static class IdCreatorOuter {
        @JsonUnwrapped
        public IdCreatorInner inner;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes(@JsonSubTypes.Type(value = KindSub.class, name = "sub"))
    static class KindBase {
        public int value;
    }

    static class KindSub extends KindBase { }

    static class KindOuter {
        @JsonUnwrapped
        public KindBase poly;
    }

    static class UpperIdInner {
        public int ID;
    }

    static class UpperIdOuter {
        @JsonUnwrapped
        public UpperIdInner inner;
    }

    static class UpperIdCreatorInner {
        final int id;

        @JsonCreator
        UpperIdCreatorInner(@JsonProperty("ID") int id) {
            this.id = id;
        }
    }

    static class UpperIdCreatorOuter {
        @JsonUnwrapped
        public UpperIdCreatorInner inner;
    }

    @JsonIgnoreProperties("TITLE")
    static class OuterIgnoringCaseVariant {
        @JsonUnwrapped
        public CIInner ci;
    }

    private final ObjectMapper CI_MAPPER = JsonMapper.builder()
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
            .build();

    private final ObjectMapper STRICT_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    @Test
    void fieldWithPrefix() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"INNER-MYNAME":"b"}""", Outer.class).inner.myName);
        assertEquals("b", CI_MAPPER.readValue("""
                {"inner-MYNAME":"b"}""", Outer.class).inner.myName);
        assertEquals("b", CI_MAPPER.readValue("""
                {"inner-myName":"b"}""", Outer.class).inner.myName);
    }

    @Test
    void fieldWithoutPrefix() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"MYNAME":"b"}""", OuterNoPrefix.class).inner.myName);
        assertEquals("b", CI_MAPPER.readValue("""
                {"myName":"b"}""", OuterNoPrefix.class).inner.myName);
    }

    @Test
    void creatorWithPrefix() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"INNER-MYNAME":"b"}""", CreatorOuter.class).inner.myName);
        assertEquals("b", CI_MAPPER.readValue("""
                {"inner-myName":"b"}""", CreatorOuter.class).inner.myName);
    }

    @Test
    void creatorWithoutPrefix() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"MYNAME":"b"}""", CreatorOuterNoPrefix.class).inner.myName);
    }

    @Test
    void alias() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"NICKNAME":"b"}""", AliasOuter.class).inner.myName);
    }

    @Test
    void nestedUnwrapped() throws Exception
    {
        assertEquals("b", CI_MAPPER.readValue("""
                {"MYNAME":"b"}""", NestedOuter.class).middle.inner.myName);
    }

    // Properties ignored for the unwrapped property are not matched in any case
    @Test
    void ignoredProperties() throws Exception
    {
        ObjectMapper mapper = CI_MAPPER.rebuild()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        IgnoringOuter result = mapper.readValue("""
                {"MYNAME":"b"}""", IgnoringOuter.class);
        assertEquals("b", result.inner.myName);
        assertNull(result.inner.secret);

        assertThrows(UnrecognizedPropertyException.class,
                () -> mapper.readValue("""
                        {"SECRET":"x"}""", IgnoringOuter.class));
        assertThrows(UnrecognizedPropertyException.class,
                () -> mapper.readValue("""
                        {"secret":"x"}""", IgnoringOuter.class));
    }

    // Case-insensitivity only applies to the unwrapped value that has it enabled
    @Test
    void mixedSiblings() throws Exception
    {
        MixedOuter result = STRICT_MAPPER.readValue("""
                {"TITLE":"t","foo":"f"}""", MixedOuter.class);
        assertEquals("t", result.ci.title);
        assertEquals("f", result.cs.foo);

        // but not for case-sensitive sibling
        assertThrows(UnrecognizedPropertyException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"FOO":"f"}""", MixedOuter.class));
    }

    @Test
    void mixedSiblingsWithAnySetter() throws Exception
    {
        MixedOuterWithAnySetter result = STRICT_MAPPER.readValue("""
                {"TITLE":"t","FOO":"f"}""", MixedOuterWithAnySetter.class);
        assertEquals("t", result.ci.title);
        assertNull(result.cs.foo);
        assertEquals(Map.of("FOO", "f"), result.any);
    }

    // Case-insensitive type unwrapped via case-sensitive one
    @Test
    void nestedCaseInsensitiveInCaseSensitive() throws Exception
    {
        assertEquals("t", STRICT_MAPPER.readValue("""
                {"TITLE":"t"}""", OuterOfCSMiddle.class).middle.ci.title);
    }

    // Case-sensitive type unwrapped via case-insensitive one: only names of
    // the case-insensitive one are matched regardless of case
    @Test
    void nestedCaseSensitiveInCaseInsensitive() throws Exception
    {
        OuterOfCIMiddle result = STRICT_MAPPER.readValue("""
                {"LABEL":"l","FOO":"x","foo":"f"}""", OuterOfCIMiddle.class);
        assertEquals("l", result.middle.label);
        assertEquals("f", result.middle.cs.foo);
        assertEquals(Map.of("FOO", "x"), result.any);
    }

    // Type id property of polymorphic unwrapped value
    @Test
    void polymorphicTypeId() throws Exception
    {
        PolyOuter result = CI_MAPPER.readValue("""
                {"TYPE":"sub","VALUE":1}""", PolyOuter.class);
        assertInstanceOf(PolySub.class, result.poly);
        assertEquals(1, result.poly.value);

        // but not unless enabled
        assertThrows(DatabindException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"TYPE":"sub","value":1}""", PolyOuter.class));
    }

    // Names are lower-cased with Locale configured for property names
    // ([databind#6553]), not one for values
    @Test
    void localeWithSpecialCasing() throws Exception
    {
        final Locale turkish = Locale.forLanguageTag("tr-TR");
        ObjectMapper mapper = JsonMapper.builder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .defaultLocale(turkish)
                .build();
        assertEquals(1, mapper.readValue("""
                {"ID":1}""", IdCreatorOuter.class).inner.id);

        KindOuter result = mapper.readValue("""
                {"KIND":"sub","value":2}""", KindOuter.class);
        assertInstanceOf(KindSub.class, result.poly);
        assertEquals(2, result.poly.value);

        // With Turkish rules for names, "I" lower-cases to dotless small i
        final String dotless = "id".toUpperCase(Locale.ROOT).toLowerCase(turkish);
        assertEquals('\u0131', dotless.charAt(0));
        final String json = """
                {"%s":1}""".formatted(dotless);
        assertThrows(UnrecognizedPropertyException.class,
                () -> mapper.readValue(json, UpperIdOuter.class));
        ObjectMapper trNamesMapper = mapper.rebuild()
                .propertyNameLocale(turkish)
                .build();
        assertEquals(1, trNamesMapper.readValue(json, UpperIdOuter.class).inner.ID);
        assertEquals(1, trNamesMapper.readValue(json, UpperIdCreatorOuter.class).inner.id);
    }

    // Name ignored for enclosing type is not passed to unwrapped value that would
    // only match it case-insensitively
    @Test
    void caseVariantIgnoredByEnclosingType() throws Exception
    {
        OuterIgnoringCaseVariant result = STRICT_MAPPER.readValue("""
                {"TITLE":"x"}""", OuterIgnoringCaseVariant.class);
        assertNull(result.ci.title);

        // but other variants are
        assertEquals("t", STRICT_MAPPER.readValue("""
                {"Title":"t"}""", OuterIgnoringCaseVariant.class).ci.title);
        assertEquals("t", STRICT_MAPPER.readValue("""
                {"title":"t"}""", OuterIgnoringCaseVariant.class).ci.title);
    }

    // Without case-insensitivity, names that differ in case are not unwrapped
    @Test
    void caseSensitiveByDefault() throws Exception
    {
        assertThrows(UnrecognizedPropertyException.class,
                () -> STRICT_MAPPER.readValue("""
                        {"MYNAME":"b"}""", OuterNoPrefix.class));
    }
}
