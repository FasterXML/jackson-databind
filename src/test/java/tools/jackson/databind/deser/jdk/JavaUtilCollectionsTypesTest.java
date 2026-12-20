package tools.jackson.databind.deser.jdk;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import static tools.jackson.databind.testutil.DatabindTestUtil.jsonMapperBuilder;

// Unit tests for [databind#1868], [databind#1880], [databind#2265]
public class JavaUtilCollectionsTypesTest
{
    private final ObjectMapper DEFAULT_MAPPER = jsonMapperBuilder()
            .activateDefaultTyping(NoCheckSubTypeValidator.instance,
                    DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY)
            .build();

    /*
    /**********************************************************
    /* Unit tests, "empty" and "singleton" types
    /**********************************************************
     */

    @Test
    public void emptyTypes() throws Exception {
        _verifyCollection(Collections.emptyList());
        _verifyCollection(Collections.emptySet());
        _verifyMap(Collections.emptyMap());
    }

    @Test
    public void singletonTypes() throws Exception {
        _verifyCollection(Collections.singletonList("TheOne"));
        _verifyCollection(Collections.singleton("TheOne"));
        _verifyMap(Collections.singletonMap("foo", "bar"));
    }

    /*
    /**********************************************************
    /* Unit tests, "unmodifiable" types
    /**********************************************************
     */

    @Test
    public void unmodifiableTypes() throws Exception {
        _verifyCollection(Collections.unmodifiableList(Arrays.asList("first", "second")));
        _verifyCollection(Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList("first", "second"))));
        _verifyMap(Collections.unmodifiableMap(_stringMap()));

        // [databind#2265]
        final List<String> input = new LinkedList<>(List.of("first", "second"));

        // Can't use simple "_verifyCollection" as type may change; instead use
        // bit more flexible check:
        Collection<?> act = _writeReadCollection(Collections.unmodifiableList(input));
        assertEquals(input, act);

        // and this check may be bit fragile (may need to revisit), but is good enough for now:
        assertEquals(Collections.unmodifiableList(new ArrayList<>(input)).getClass(), act.getClass());
    }

    /*
    /**********************************************************
    /* Unit tests, "synchronized" types, [databind#3009]
    /**********************************************************
     */

    // [databind#3009]
    @Test
    public void synchronizedTypes() throws Exception
    {
        // 07-Jan-2021, tatu: Some oddities, need to inline checking:
        final Collection<?> input = Collections.synchronizedCollection(
                Arrays.asList("first", "second"));
        final Collection<?> output = _writeReadCollection(input);
        final Class<?> actType = output.getClass();
        if (!Collection.class.isAssignableFrom(actType)) {
            fail("Should be subtype of java.util.Collection, is: "+actType.getName());
        }

        // And for some reason iteration order varies or something: direct equality
        // check fails, so simply check contents:
        assertEquals(input.size(), output.size());
        assertEquals(new ArrayList<>(input),
                new ArrayList<>(output));

        _verifyCollection(Collections.synchronizedSet(new LinkedHashSet<>(Arrays.asList("first", "second"))));
        _verifyCollection(Collections.synchronizedList(Arrays.asList("first", "second")));
        _verifyApproxCollection(Collections.synchronizedList(new LinkedList<>(List.of("first", "second"))),
                List.class);
        _verifyMap(Collections.synchronizedMap(_stringMap()));
    }

    private static Map<String,String> _stringMap() {
        Map<String,String> input = new LinkedHashMap<>();
        input.put("a", "b");
        input.put("c", "d");
        return input;
    }

    /*
    /**********************************************************
    /* Unit tests, other
    /**********************************************************
     */

    @Test
    public void arraysAsList() throws Exception
    {
        // Here there are no semantics to preserve, so simply check that
        // contents remain the same
        List<String> input = Arrays.asList("a", "bc", "def");
        String json = DEFAULT_MAPPER.writeValueAsString(input);
        @SuppressWarnings("unchecked")
        List<String> result = (List<String>) DEFAULT_MAPPER.readValue(json, List.class);
        assertEquals(input, result);
        // 21-Aug-2022, tatu: [databind#3565] should try to NOT make it
        //   unmodifiable
        result.set(1, "b");
    }

    /*
    /**********************************************************
    /* Helper methods
    /**********************************************************
     */

    protected void _verifyCollection(Collection<?> exp) throws Exception {
        Collection<?> act = _writeReadCollection(exp);
        assertEquals(exp, act);
        assertEquals(exp.getClass(), act.getClass());
    }

    protected void _verifyApproxCollection(Collection<?> exp,
            Class<?> expType) throws Exception
    {
        Collection<?> act = _writeReadCollection(exp);
        assertEquals(exp, act);
        final Class<?> actType = act.getClass();
        if (!expType.isAssignableFrom(actType)) {
            fail("Should be subtype of "+expType.getName()+", is: "+actType.getName());
        }
    }

    protected Collection<?> _writeReadCollection(Collection<?> input) throws Exception {
        final String json = DEFAULT_MAPPER.writeValueAsString(input);
        return DEFAULT_MAPPER.readValue(json, Collection.class);
    }

    protected void _verifyMap(Map<?,?> exp) throws Exception
    {
        String json = DEFAULT_MAPPER.writeValueAsString(exp);
        Map<?,?> act = DEFAULT_MAPPER.readValue(json, Map.class);

        assertEquals(exp, act);
        assertEquals(exp.getClass(), act.getClass());
    }
}
