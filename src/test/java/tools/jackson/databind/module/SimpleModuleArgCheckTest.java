package tools.jackson.databind.module;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import tools.jackson.core.Version;
import tools.jackson.databind.jsontype.NamedType;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class SimpleModuleArgCheckTest extends DatabindTestUtil
{
    @Test
    public void testInvalidArguments() throws Exception
    {
        SimpleModule mod = new SimpleModule("test", Version.unknownVersion());

        // Invalid deserializers
        _verifyInvalid(() -> mod.addDeserializer(String.class, null),
                "Cannot pass `null` as deserializer");
        _verifyInvalid(() -> mod.addKeyDeserializer(String.class, null),
                "Cannot pass `null` as key deserializer");

        // Invalid abstract type mappings
        _verifyInvalid(() -> mod.addAbstractTypeMapping(null, String.class),
                "Cannot pass `null` as abstract type to map");
        _verifyInvalid(() -> mod.addAbstractTypeMapping(String.class, null),
                "Cannot pass `null` as concrete type to map to");

        // Invalid subtype mappings
        _verifyInvalid(() -> mod.registerSubtypes(String.class, null),
                "Cannot pass `null` as subtype to register");
        _verifyInvalid(() -> mod.registerSubtypes(new NamedType(Integer.class), (NamedType) null),
                "Cannot pass `null` as subtype to register");

        // Invalid value instantiators
        _verifyInvalid(() -> mod.addValueInstantiator(null, null),
                "Cannot pass `null` as class to register value instantiator for");
        _verifyInvalid(() -> mod.addValueInstantiator(CharSequence.class, null),
                "Cannot pass `null` as value instantiator");

        // Invalid mix-ins
        _verifyInvalid(() -> mod.setMixInAnnotation(null, String.class),
                "Cannot pass `null` as target type");
        _verifyInvalid(() -> mod.setMixInAnnotation(String.class, null),
                "Cannot pass `null` as mixin class");
    }

    private void _verifyInvalid(Executable call, String expMsg) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, call, expMsg);
        verifyException(e, expMsg);
    }
}
