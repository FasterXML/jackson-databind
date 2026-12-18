package com.fasterxml.jackson.databind.deser.jdk;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.deser.ValueInstantiator;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertThrows;

// Tests for container types with `ValueInstantiator` that claims to support delegation
// but does not specify delegate type
public class ContainerDelegateTypeMissingTest extends DatabindTestUtil
{
    // Need custom types: instantiators of standard JDK types are not overridable
    static class IntList extends ArrayList<Integer> {
        private static final long serialVersionUID = 1L;
    }

    static class IntMap extends LinkedHashMap<String, Integer> {
        private static final long serialVersionUID = 1L;
    }

    static class ABCMap extends EnumMap<ABC, Integer> {
        private static final long serialVersionUID = 1L;

        public ABCMap() { super(ABC.class); }
    }

    static class BogusInstantiator extends ValueInstantiator.Base {
        private final boolean _array;

        BogusInstantiator(Class<?> type, boolean array) {
            super(type);
            _array = array;
        }

        @Override
        public boolean canCreateUsingDelegate() { return !_array; }

        @Override
        public boolean canCreateUsingArrayDelegate() { return _array; }
    }

    @Test
    public void collection() {
        _verifyFailure(IntList.class, "[1]");
    }

    @Test
    public void map() {
        _verifyFailure(IntMap.class, "{}");
    }

    @Test
    public void enumMap() {
        _verifyFailure(ABCMap.class, "{}");
    }

    private void _verifyFailure(Class<?> type, String json)
    {
        _verifyFailure(type, json, false,
                "returned true for 'canCreateUsingDelegate()', but null for 'getDelegateType()'");
        _verifyFailure(type, json, true,
                "returned true for 'canCreateUsingArrayDelegate()', but null for 'getArrayDelegateType()'");
    }

    private void _verifyFailure(Class<?> type, String json, boolean array, String expMessage)
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule()
                        .addValueInstantiator(type, new BogusInstantiator(type, array)))
                .build();
        InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                () -> mapper.readValue(json, type));
        verifyException(e, "Invalid delegate-creator definition for "+mapper.constructType(type)
                +": value instantiator ("+BogusInstantiator.class.getName()+") "+expMessage);
    }
}
