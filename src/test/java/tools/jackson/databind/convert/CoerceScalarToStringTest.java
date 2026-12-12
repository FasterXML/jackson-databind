package tools.jackson.databind.convert;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.convert.CoercionTestUtil.coercionMapper;
import static tools.jackson.databind.convert.CoercionTestUtil.verifyCoerceFail;
import static tools.jackson.databind.testutil.DatabindTestUtil.*;

/**
 * Tests for coercion of scalar (Integer, Float, Boolean) values into
 * {@code String}: [databind#3013] / PR #3608
 */
public class CoerceScalarToStringTest
{
    /**
     * Scalar input shape to test, with sample values (as JSON) to use as
     * root value, (another) root value, property value and array element.
     */
    record Input(CoercionInputShape shape, String desc,
            String root1, String root2, String prop, String elem) { }

    private final static List<Input> INPUTS = List.of(
            new Input(CoercionInputShape.Integer, "Integer", "3", "-2", "-5", "2"),
            new Input(CoercionInputShape.Float, "Float", "3.0", "-2.0", "-5.0", "2.0"),
            new Input(CoercionInputShape.Boolean, "Boolean", "false", "true", "false", "true"));

    private final ObjectMapper DEFAULT_MAPPER = newJsonMapper();

    @Test
    public void testDefaultScalarToStringCoercion() throws Exception
    {
        for (Input input : INPUTS) {
            _verifySuccessfulCoercion(DEFAULT_MAPPER, input);
        }
    }

    @Test
    public void testCoerceConfigToConvert() throws Exception
    {
        for (Input input : INPUTS) {
            _verifySuccessfulCoercion(_mapper(input, CoercionAction.TryConvert), input);
        }
    }

    @Test
    public void testCoerceConfigToNull() throws Exception
    {
        for (Input input : INPUTS) {
            ObjectMapper mapper = _mapper(input, CoercionAction.AsNull);
            assertNull(mapper.readValue(input.root1(), String.class));
            StringWrapper w = mapper.readValue(_propDoc(input), StringWrapper.class);
            assertNull(w.str);
            String[] arr = mapper.readValue(_arrayDoc(input), String[].class);
            assertEquals(1, arr.length);
            assertNull(arr[0]);
        }
    }

    @Test
    public void testCoerceConfigToEmpty() throws Exception
    {
        for (Input input : INPUTS) {
            ObjectMapper mapper = _mapper(input, CoercionAction.AsEmpty);
            assertEquals("", mapper.readValue(input.root1(), String.class));
            StringWrapper w = mapper.readValue(_propDoc(input), StringWrapper.class);
            assertEquals("", w.str);
            String[] arr = mapper.readValue(_arrayDoc(input), String[].class);
            assertEquals(1, arr.length);
            assertEquals("", arr[0]);
        }
    }

    @Test
    public void testCoerceConfigToFail() throws Exception
    {
        for (Input input : INPUTS) {
            ObjectMapper mapper = _mapper(input, CoercionAction.Fail);
            verifyCoerceFail(mapper, input.desc(), String.class, input.root1());
            verifyCoerceFail(mapper, input.desc(), StringWrapper.class, _propDoc(input),
                    "string");
            verifyCoerceFail(mapper, input.desc(), String[].class, _arrayDoc(input),
                    "to `java.lang.String` value");
        }
    }

    /*
    /********************************************************
    /* Helper methods
    /********************************************************
     */

    private ObjectMapper _mapper(Input input, CoercionAction action) {
        return coercionMapper(LogicalType.Textual, input.shape(), action);
    }

    private String _propDoc(Input input) {
        return "{\"str\": " + input.prop() + "}";
    }

    private String _arrayDoc(Input input) {
        return "[ " + input.elem() + " ]";
    }

    private void _verifySuccessfulCoercion(ObjectMapper mapper, Input input)
    {
        assertEquals(input.root1(), mapper.readValue(input.root1(), String.class));
        assertEquals(input.root2(), mapper.readValue(input.root2(), String.class));
        StringWrapper w = mapper.readValue(_propDoc(input), StringWrapper.class);
        assertEquals(input.prop(), w.str);
        String[] arr = mapper.readValue(_arrayDoc(input), String[].class);
        assertEquals(input.elem(), arr[0]);
    }
}
