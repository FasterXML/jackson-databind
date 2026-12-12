package tools.jackson.databind.interop;

import java.io.*;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

public class ExceptionJDKSerializable1195Test extends DatabindTestUtil
{
    static class ClassToRead {
        public int x;
    }

    static class ContainerClassToRead {
        public ClassToRead classToRead;
    }

    static class ContainerClassesToRead {
        public List<ClassToRead> classesToRead;
    }

    final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    public void testExceptionSerializability() throws Exception
    {
        _verifyFailAndSerializability("{\"x\": \"B\"}", ClassToRead.class);
        _verifyFailAndSerializability("{\"classToRead\": {\"x\": \"B\"}}", ContainerClassToRead.class);
        // and structured
        _verifyFailAndSerializability("{\"classesToRead\": [{\"x\": 1}, {\"x\": \"B\"}]}",
                ContainerClassesToRead.class);
    }

    /*
    /**********************************************************
    /* Helper methods
    /**********************************************************
     */

    private void _verifyFailAndSerializability(String json, Class<?> type) throws IOException
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(json, type), json);
        verifyException(e, "Cannot deserialize value of type `int` from String \"B\": not a valid `int` value");
        _testSerializability(e);
    }

    private void _testSerializability(Exception e) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1000);
        ObjectOutputStream stream = new ObjectOutputStream(bytes);
        try {
            stream.writeObject(e);
            stream.close();
        } catch (Exception e2) {
            fail("Failed to JDK serialize "+e.getClass().getName()+": "+e2);
        }
        // and then back...
        byte[] b = bytes.toByteArray();
        ObjectInputStream objIn = new ObjectInputStream(new ByteArrayInputStream(b));
        Object result = null;
        try {
            result = objIn.readObject();
        } catch (Exception e2) {
            fail("Failed to JDK deserialize "+e.getClass().getName()+": "+e2);
        }
        objIn.close();
        assertNotNull(result);
    }
}
