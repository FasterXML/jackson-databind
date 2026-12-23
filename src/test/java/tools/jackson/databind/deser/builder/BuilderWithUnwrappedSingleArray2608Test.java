package tools.jackson.databind.deser.builder;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

public class BuilderWithUnwrappedSingleArray2608Test
{
    // [databind#2608]
    @JsonDeserialize(builder = ExamplePOJO2608.ExamplePOJOBuilder.class)
    static class ExamplePOJO2608 {
      public int id;
      public POJOValue2608 value;

      public ExamplePOJO2608(int id, POJOValue2608 value) {
          this.id = id;
          this.value = value;
      }

      @JsonPOJOBuilder(withPrefix = "")
      static class ExamplePOJOBuilder {
          int id;
          POJOValue2608 value;

          public ExamplePOJOBuilder id(int i) {
              this.id = i;
              return this;
          }

          public ExamplePOJOBuilder value(POJOValue2608 v) {
              this.value = v;
              return this;
          }

          public ExamplePOJO2608 build() {
              return new ExamplePOJO2608(id, value);
          }
      }
    }

    // [databind#2608]
    @JsonDeserialize(builder = POJOValue2608.POJOValueBuilder.class)
    static class POJOValue2608 {
        public String subValue;

        public POJOValue2608(String s) {
            subValue = s;
        }

      @JsonPOJOBuilder(withPrefix = "")
      public static class POJOValueBuilder {
          String v;

          public POJOValueBuilder subValue(String s) {
              v = s;
              return this;
          }

          public POJOValue2608 build() {
              return new POJOValue2608(v);
          }
      }
    }

    // [databind#2608]
    @Test
    public void testDeserializationAndFail() throws Exception {
        final ObjectMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .build();

// Regular POJO would work:
//        final String serialized = "{\"value\": {\"subValue\": \"123\"}}";
        final String serialized = "{\"value\": [ {\"subValue\": \"123\"} ]}";
        final ExamplePOJO2608 result = mapper.readValue(serialized, ExamplePOJO2608.class);
        assertNotNull(result);
    }

    // [databind#6712]: nested Arrays not to be unwrapped
    @Test
    public void nestedArrayNotUnwrapped() throws Exception {
        final ObjectMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .build();
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue("""
                        {"value": [ [ {"subValue": "123"} ] ]}
                        """, ExamplePOJO2608.class));
        verifyException(e, "nested Arrays not allowed");
        // should refer to POJO, not Builder
        verifyException(e, "$POJOValue2608`");
        assertEquals(POJOValue2608.class, e.getTargetType());
    }

    // [databind#6712]: handler may replace nested Array with POJO; rest of content
    // must be processed normally
    @Test
    public void nestedArrayWithProblemHandler() throws Exception {
        final ObjectMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public Object handleUnexpectedToken(DeserializationContext ctxt,
                            JavaType targetType, JsonToken t, JsonParser p, String failureMsg) {
                        p.skipChildren();
                        return new POJOValue2608("handled");
                    }
                })
                .build();
        ExamplePOJO2608 result = mapper.readValue("""
                {"value": [ [ {"subValue": "123"} ] ], "id": 13}
                """, ExamplePOJO2608.class);
        assertEquals("handled", result.value.subValue);
        assertEquals(13, result.id);
    }
}
