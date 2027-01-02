package tools.jackson.databind.jsontype;

import org.junit.jupiter.api.RepeatedTest;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6705] review follow-up: a name registered programmatically, or given
// on the property, must keep precedence over a name inherited from the base type
public class RegisteredNamePrecedence6705Test
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = ItemV1.class, name = "item"))
    interface Item { }

    static class ItemV1 implements Item { public int a = 1; }
    static class ItemV2 implements Item { public int a = 2; }

    static class Order {
        public Item item;
        Order() { }
        Order(Item i) { item = i; }
    }

    // Property-level @JsonSubTypes name differs from the one on the base type
    static class PropertyNamed {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
        @JsonSubTypes(@JsonSubTypes.Type(value = ItemV1.class, name = "from-property"))
        public Item item = new ItemV1();
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = Impl.class, name = "from-Type"))
    interface Base { }

    @JsonTypeName("from-JsonTypeName")
    static class Impl implements Base { public int a = 1; }

    static class ConcreteProperty {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
        public Impl value = new Impl();
    }

    // registerSubtypes() renames ItemV1 and gives its old name to ItemV2
    private final JsonMapper REGISTERED = JsonMapper.builder()
            .registerSubtypes(new NamedType(ItemV1.class, "item-v1"),
                    new NamedType(ItemV2.class, "item"))
            .build();

    private final JsonMapper SHARED = JsonMapper.builder().build();

    @RepeatedTest(20)
    void registeredNameIsWritten() {
        assertEquals("{\"item\":{\"@type\":\"item-v1\",\"a\":1}}",
                REGISTERED.writeValueAsString(new Order(new ItemV1())));
    }

    @RepeatedTest(20)
    void registeredNameRoundTrip() {
        String json = REGISTERED.writeValueAsString(new Order(new ItemV1()));
        assertEquals(ItemV1.class, REGISTERED.readValue(json, Order.class).item.getClass());
    }

    @RepeatedTest(20)
    void propertyLevelNameIsWritten() {
        assertEquals("{\"item\":{\"@type\":\"from-property\",\"a\":1}}",
                SHARED.writeValueAsString(new PropertyNamed()));
    }

    @RepeatedTest(20)
    void concretePropertyRoundTrip() {
        String json = SHARED.writeValueAsString(new ConcreteProperty());
        assertEquals(Impl.class, SHARED.readValue(json, ConcreteProperty.class).value.getClass());
    }
}
