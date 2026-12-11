package tools.jackson.databind.ext.jdk8;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.*;

public class OptionalBasicTest
    extends DatabindTestUtil
{
    public static final class OptionalData {
        public Optional<String> myString;
    }

    @JsonAutoDetect(fieldVisibility = Visibility.ANY)
    public static final class OptionalGenericData<T> {
        Optional<T> myData;
    }

    @JsonIdentityInfo(generator=ObjectIdGenerators.IntSequenceGenerator.class)
    public static class Unit
    {
        public Optional<Unit> baseUnit;

		public Unit() {
		}

		public Unit(final Optional<Unit> u) {
			baseUnit = u;
		}

        public void link(final Unit u) {
            baseUnit = Optional.of(u);
        }
    }

    // To test handling of polymorphic value types

    public static class Container {
        public Optional<Contained> contained;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = As.PROPERTY)
    @JsonSubTypes({
        @JsonSubTypes.Type(name = "ContainedImpl", value = ContainedImpl.class),
    })
    public static interface Contained { }

    public static class ContainedImpl implements Contained { }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testOptionalTypeResolution() throws Exception {
		// With 2.6, we need to recognize it as ReferenceType
		JavaType t = MAPPER.constructType(Optional.class);
		assertNotNull(t);
		assertEquals(Optional.class, t.getRawClass());
		assertTrue(t.isReferenceType());
	}

    @Test
    public void testDeser() throws Exception {
        assertEquals(Optional.empty(), MAPPER.readValue("null",
                new TypeReference<Optional<String>>() { }));
        assertEquals(Optional.of("simpleString"), MAPPER.readValue(q("simpleString"),
                new TypeReference<Optional<String>>() { }));

        // inside Object
        OptionalData data = MAPPER.readValue("{\"myString\":\"simpleString\"}",
                OptionalData.class);
        assertEquals(Optional.of("simpleString"), data.myString);

        // complex Object
        Optional<OptionalData> optData = MAPPER.readValue("{\"myString\":\"simpleString\"}",
                new TypeReference<Optional<OptionalData>>() { });
        assertTrue(optData.isPresent());
        assertEquals(Optional.of("simpleString"), optData.get().myString);

        // generic
        Optional<OptionalGenericData<String>> genData = MAPPER.readValue(
                "{\"myData\":\"simpleString\"}",
                new TypeReference<Optional<OptionalGenericData<String>>>() { });
        assertTrue(genData.isPresent());
        assertEquals(Optional.of("simpleString"), genData.get().myData);
    }

    @Test
    public void testSer() throws Exception {
        assertEquals("null", MAPPER.writeValueAsString(Optional.empty()));
        assertEquals(q("simpleString"), MAPPER.writeValueAsString(Optional.of("simpleString")));

        // inside Object, and as complex Object
        OptionalData data = new OptionalData();
        data.myString = Optional.of("simpleString");
        assertEquals("{\"myString\":\"simpleString\"}", MAPPER.writeValueAsString(data));
        assertEquals("{\"myString\":\"simpleString\"}", MAPPER.writeValueAsString(Optional.of(data)));

        // generic
        OptionalGenericData<String> genData = new OptionalGenericData<String>();
        genData.myData = Optional.of("simpleString");
        assertEquals("{\"myData\":\"simpleString\"}", MAPPER.writeValueAsString(Optional.of(genData)));
    }

    @Test
    public void testSerWithInclusion() throws Exception {
        OptionalData data = new OptionalData();
        data.myString = Optional.empty();
        String value = jsonMapperBuilder().changeDefaultPropertyInclusion(
                incl -> incl.withValueInclusion(JsonInclude.Include.ALWAYS))
                .build()
                .writeValueAsString(data);
        assertEquals("{\"myString\":null}", value);

        data.myString = null;
        for (JsonInclude.Include incl : new JsonInclude.Include[] {
                JsonInclude.Include.NON_NULL, JsonInclude.Include.NON_EMPTY }) {
            value = jsonMapperBuilder().changeDefaultPropertyInclusion(
                    i -> i.withValueInclusion(incl))
                    .build().writeValueAsString(data);
            assertEquals("{}", value, "Inclusion: "+incl);
        }
    }

    @Test
	public void testWithTypingEnabled() throws Exception {
	    final ObjectMapper mapper = jsonMapperBuilder()
	            // ENABLE TYPING
	            .activateDefaultTyping(NoCheckSubTypeValidator.instance,
	                    DefaultTyping.OBJECT_AND_NON_CONCRETE)
	            .build();

		final OptionalData myData = new OptionalData();
		myData.myString = Optional.ofNullable("abc");

		final String json = mapper.writeValueAsString(myData);
		final OptionalData deserializedMyData = mapper.readValue(json,
				OptionalData.class);
		assertEquals(myData.myString, deserializedMyData.myString);
	}

    @Test
	public void testObjectId() throws Exception {
		final Unit input = new Unit();
		input.link(input);
		String json = MAPPER.writeValueAsString(input);
		Unit result = MAPPER.readValue(json, Unit.class);
		assertNotNull(result);
		assertNotNull(result.baseUnit);
		assertTrue(result.baseUnit.isPresent());
		Unit base = result.baseUnit.get();
		assertSame(result, base);
	}

    @Test
	public void testOptionalCollection() throws Exception {

		TypeReference<List<Optional<String>>> typeReference = new TypeReference<List<Optional<String>>>() {
		};

		List<Optional<String>> list = new ArrayList<Optional<String>>();
		list.add(Optional.of("2014-1-22"));
		list.add(Optional.<String> empty());
		list.add(Optional.of("2014-1-23"));

		String str = MAPPER.writeValueAsString(list);
		assertEquals("[\"2014-1-22\",null,\"2014-1-23\"]", str);

		List<Optional<String>> result = MAPPER.readValue(str, typeReference);
		assertEquals(list.size(), result.size());
		for (int i = 0; i < list.size(); ++i) {
			assertEquals(list.get(i), result.get(i), "Entry #" + i);
		}
	}

    @Test
	public void testPolymorphic() throws Exception
	{
	    final Container dto = new Container();
	    dto.contained = Optional.of((Contained) new ContainedImpl());

	    final String json = MAPPER.writeValueAsString(dto);

	    final Container fromJson = MAPPER.readValue(json, Container.class);
	    assertNotNull(fromJson.contained);
	    assertTrue(fromJson.contained.isPresent());
	    assertSame(ContainedImpl.class, fromJson.contained.get().getClass());
	}
}
