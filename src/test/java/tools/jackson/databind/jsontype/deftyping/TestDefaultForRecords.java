package tools.jackson.databind.jsontype.deftyping;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.*;

public class TestDefaultForRecords
    extends DatabindTestUtil
{
    public record TestRecord(String value) { }

    static final class RecordHolder
    {
        public Object value;

        public RecordHolder() { }
        public RecordHolder(TestRecord r) { value = r; }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */
    private final ObjectMapper DEFTYPING_MAPPER = jsonMapperBuilder()
            .activateDefaultTyping(
                    NoCheckSubTypeValidator.instance,
                    DefaultTyping.NON_FINAL_AND_RECORDS
            )
            .build();

    @Test
    public void testRecordWithDefaultTyping() throws Exception
    {
        TestRecord rec = new TestRecord("test");
        String json = DEFTYPING_MAPPER.writeValueAsString(rec);
        assertEquals("[\"tools.jackson.databind.jsontype.deftyping.TestDefaultForRecords$TestRecord\",{\"value\":\"test\"}]", json);

        Object value = DEFTYPING_MAPPER.readValue(json, Object.class);
        assertInstanceOf(TestRecord.class, value);

        // As "untyped" field
        json = DEFTYPING_MAPPER.writeValueAsString(new RecordHolder(rec));
        assertEquals("{\"value\":[\"tools.jackson.databind.jsontype.deftyping.TestDefaultForRecords$TestRecord\",{\"value\":\"test\"}]}", json);
        RecordHolder holder = DEFTYPING_MAPPER.readValue(json, RecordHolder.class);
        assertEquals(rec, holder.value);

        // And in Object[]
        json = DEFTYPING_MAPPER.writeValueAsString(new Object[] { rec });
        assertEquals("[\"[Ljava.lang.Object;\",[[\"tools.jackson.databind.jsontype.deftyping.TestDefaultForRecords$TestRecord\",{\"value\":\"test\"}]]]", json);
        Object[] values = DEFTYPING_MAPPER.readValue(json, Object[].class);
        assertEquals(1, values.length);
        assertEquals(new TestRecord("test"), values[0]);
    }

    @Test
    public void testNonFinalExcludesRecord() throws Exception
    {
        ObjectMapper nonFinalMapper = jsonMapperBuilder()
                .activateDefaultTyping(NoCheckSubTypeValidator.instance,
                        DefaultTyping.NON_FINAL)
                .build();

        TestRecord rec = new TestRecord("test");
        String json = nonFinalMapper.writeValueAsString(rec);

        assertFalse(json.contains("TestDefaultForRecords$TestRecord"));
    }
}
