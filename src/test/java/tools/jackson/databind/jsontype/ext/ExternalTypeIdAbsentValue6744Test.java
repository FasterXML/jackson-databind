package tools.jackson.databind.jsontype.ext;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6744]: absent value with External Type Id must not override default value
// when properties-based Creator is used
public class ExternalTypeIdAbsentValue6744Test extends DatabindTestUtil
{
    static class Order6744 {
        final int id;

        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "paymentType",
                include = JsonTypeInfo.As.EXTERNAL_PROPERTY)
        public Object payment = "cash";

        @JsonCreator
        Order6744(@JsonProperty("id") int id) {
            this.id = id;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void typeIdWithoutValueRetainsDefault() throws Exception
    {
        Order6744 order = MAPPER.readerFor(Order6744.class)
                .without(DeserializationFeature.FAIL_ON_MISSING_EXTERNAL_TYPE_ID_PROPERTY)
                .readValue("""
                {"id": 1, "paymentType": "Object"}
                """);
        assertEquals(1, order.id);
        assertEquals("cash", order.payment);
    }

    @Test
    public void absentValueRetainsDefault() throws Exception
    {
        Order6744 order = MAPPER.readValue("""
                {"id": 1}
                """, Order6744.class);
        assertEquals(1, order.id);
        assertEquals("cash", order.payment);
    }

    @Test
    public void explicitNullOverridesDefault() throws Exception
    {
        Order6744 order = MAPPER.readValue("""
                {"id": 1, "payment": null}
                """, Order6744.class);
        assertEquals(1, order.id);
        assertNull(order.payment);
    }

    @Test
    public void presentValueOverridesDefault() throws Exception
    {
        Order6744 order = MAPPER.readValue("""
                {"id": 1, "payment": "card"}
                """, Order6744.class);
        assertEquals(1, order.id);
        assertEquals("card", order.payment);
    }
}
