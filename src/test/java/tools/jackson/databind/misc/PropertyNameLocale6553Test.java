package tools.jackson.databind.misc;

import java.util.Locale;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6553]: separate `Locale` for case folding of property names
public class PropertyNameLocale6553Test extends DatabindTestUtil
{
    static class FieldId {
        public int someId;
    }

    static class CreatorId {
        final int someId;

        @JsonCreator
        CreatorId(@JsonProperty("someId") int someId) {
            this.someId = someId;
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({ @JsonSubTypes.Type(WithId.class), @JsonSubTypes.Type(WithName.class) })
    interface Deduced { }

    static class WithId implements Deduced {
        public int someId;
    }

    static class WithName implements Deduced {
        public String name;
    }

    private final Locale LOCALE_TR = Locale.forLanguageTag("tr-TR");

    // Name upper-/lower-cased with Turkish rules: "SOMEİD" with dotted capital I
    // (from lower-case "i"), "someıd" with dotless small i (from upper-case "I")
    private final String UPPER_TR = "someid".toUpperCase(LOCALE_TR);
    private final String LOWER_TR = "someId".toLowerCase(LOCALE_TR);

    // Default: `Locale.ROOT` for names, regardless of default (value) Locale
    private final ObjectMapper DEFAULT_MAPPER = builder().build();

    private final ObjectMapper TR_NAMES_MAPPER = builder()
            .propertyNameLocale(LOCALE_TR)
            .build();

    private JsonMapper.Builder builder() {
        return JsonMapper.builder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .defaultLocale(LOCALE_TR);
    }

    @Test
    void defaultsToRootLocale() throws Exception
    {
        // sanity check: names do have non-ASCII letters
        assertEquals('\u0130', UPPER_TR.charAt(4));
        assertEquals('\u0131', LOWER_TR.charAt(4));

        assertEquals(Locale.ROOT, DEFAULT_MAPPER.deserializationConfig().getPropertyNameLocale());
        assertEquals(Locale.ROOT, DEFAULT_MAPPER.serializationConfig().getPropertyNameLocale());
        assertEquals(LOCALE_TR, DEFAULT_MAPPER.deserializationConfig().getLocale());

        assertEquals(LOCALE_TR, TR_NAMES_MAPPER.deserializationConfig().getPropertyNameLocale());
        // retained by `rebuild()`
        assertEquals(LOCALE_TR, TR_NAMES_MAPPER.rebuild().build()
                .deserializationConfig().getPropertyNameLocale());
    }

    @Test
    void rootLocale() throws Exception
    {
        _verifyRootLocale(FieldId.class, b -> b.someId);
        _verifyRootLocale(CreatorId.class, b -> b.someId);
    }

    @Test
    void configuredLocale() throws Exception
    {
        _verifyConfiguredLocale(FieldId.class, b -> b.someId);
        _verifyConfiguredLocale(CreatorId.class, b -> b.someId);
    }

    // Locale for values, changed for a call, has no effect on names
    @Test
    void perCallLocaleNotUsedForNames() throws Exception
    {
        ObjectMapper mapper = builder().build();
        assertThrows(UnrecognizedPropertyException.class,
                () -> mapper.readerFor(FieldId.class).with(LOCALE_TR)
                        .readValue(json(LOWER_TR)));
        assertEquals(1, mapper.readerFor(FieldId.class).with(Locale.US)
                .<FieldId>readValue(json("SOMEID")).someId);
    }

    @Test
    void deductionWithConfiguredLocale() throws Exception
    {
        assertInstanceOf(WithId.class,
                TR_NAMES_MAPPER.readValue(json(LOWER_TR), Deduced.class));
        assertInstanceOf(WithId.class,
                DEFAULT_MAPPER.readValue(json("SOMEID"), Deduced.class));
    }

    private <T> void _verifyRootLocale(Class<T> type, ToIntFunction<T> id) throws Exception
    {
        final String desc = type.getSimpleName();
        assertEquals(1, id.applyAsInt(DEFAULT_MAPPER.readValue(json("someId"), type)), desc);
        assertEquals(1, id.applyAsInt(DEFAULT_MAPPER.readValue(json("SOMEID"), type)), desc);

        // but not with Turkish dotted capital I or dotless small i
        assertThrows(UnrecognizedPropertyException.class,
                () -> DEFAULT_MAPPER.readValue(json(UPPER_TR), type), desc);
        assertThrows(UnrecognizedPropertyException.class,
                () -> DEFAULT_MAPPER.readValue(json(LOWER_TR), type), desc);
    }

    private <T> void _verifyConfiguredLocale(Class<T> type, ToIntFunction<T> id) throws Exception
    {
        final String desc = type.getSimpleName();
        assertEquals(1, id.applyAsInt(TR_NAMES_MAPPER.readValue(json("someId"), type)), desc);
        assertEquals(1, id.applyAsInt(TR_NAMES_MAPPER.readValue(json("SOMEID"), type)), desc);
        assertEquals(1, id.applyAsInt(TR_NAMES_MAPPER.readValue(json(LOWER_TR), type)), desc);
        // with Turkish rules dotted capital I is a different letter from "I"
        assertThrows(UnrecognizedPropertyException.class,
                () -> TR_NAMES_MAPPER.readValue(json(UPPER_TR), type), desc);
        // and "I" lower-cases to dotless small i, not "i"
        assertThrows(UnrecognizedPropertyException.class,
                () -> TR_NAMES_MAPPER.readValue(json("someid"), type), desc);
    }

    private String json(String name) {
        return """
                {"%s":1}""".formatted(name);
    }
}
