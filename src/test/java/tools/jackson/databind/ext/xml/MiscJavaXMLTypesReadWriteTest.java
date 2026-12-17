package tools.jackson.databind.ext.xml;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.xml.datatype.*;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.json.JsonWriteFeature;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.NoCheckSubTypeValidator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Core XML types (javax.xml) are considered "external" (or more precisely "optional")
 * since some Java(-like) platforms do not include them: specifically, Google AppEngine
 * and Android seem to skimp on their inclusion. As such, they are dynamically loaded
 * only as needed, and need bit special handling.
 */
public class MiscJavaXMLTypesReadWriteTest
    extends DatabindTestUtil
{
    /*
    /**********************************************************************
    /* Serializer tests
    /**********************************************************************
     */

    // [databind#4771]
    static class BeanWithQName {
        @JsonFormat(shape = JsonFormat.Shape.OBJECT)
        public QName qname;

        BeanWithQName() { }

        public BeanWithQName(QName qName) {
            this.qname = qName;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectMapper POLY_MAPPER = jsonMapperBuilder()
            .activateDefaultTyping(NoCheckSubTypeValidator.instance,
                    DefaultTyping.NON_FINAL)
            .build();

    @Test
    public void testQNameSer() throws Exception
    {
        QName qn = new QName("http://abc", "tag", "prefix");
        assertEquals(q(qn.toString()),
                MAPPER.writer()
                    .without(JsonWriteFeature.ESCAPE_FORWARD_SLASHES)
                    .writeValueAsString(qn));

        // and as Object
        ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(QName.class, cfg -> cfg.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.OBJECT)))
                .disable(JsonWriteFeature.ESCAPE_FORWARD_SLASHES)
                .build();
        assertEquals(a2q("{'localPart':'tag','namespaceURI':'http://abc','prefix':'prefix'}"),
                mapper.writeValueAsString(qn));
    }

    // [databind#4771]: all QName constructor variants round-trip via Object shape
    @Test
    public void testQNameAsObjectRoundTrip() throws Exception
    {
        for (QName original : new QName[] {
                new QName("test-local-part"),
                new QName("test-namespace-uri", "test-local-part"),
                new QName("test-namespace-uri", "test-local-part", "test-prefix") }) {
            String json = MAPPER.writeValueAsString(new BeanWithQName(original));
            assertQNameEquals(original, MAPPER.readValue(json, BeanWithQName.class).qname);
        }
    }

    @Test
    public void testDurationSerAndDeser() throws Exception
    {
        DatatypeFactory dtf = DatatypeFactory.newInstance();
        // arbitrary value
        Duration dur = dtf.newDurationDayTime(false, 15, 19, 58, 1);
        assertEquals(q(dur.toString()), MAPPER.writeValueAsString(dur));

        // arbitrary value, like... say, 27d5h15m59s
        dur = dtf.newDurationDayTime(true, 27, 5, 15, 59);
        String exp = dur.toString();
        assertEquals(dur, MAPPER.readValue(q(exp), Duration.class),
            "Should deserialize to equal Duration ('"+exp+"')");
    }

    @Test
    public void testXMLGregorianCalendarSerAndDeser() throws Exception
    {
        ObjectMapper withMapper = jsonMapperBuilder()
                .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        DatatypeFactory dtf = DatatypeFactory.newInstance();
        XMLGregorianCalendar cal = dtf.newXMLGregorianCalendar
            (1974, 10, 10, 18, 15, 17, 123, 0);

        long timestamp = cal.toGregorianCalendar().getTimeInMillis();
        String numStr = String.valueOf(timestamp);
        assertEquals(numStr, withMapper.writeValueAsString(cal));

        // [JACKSON-403] Needs to come back ok as well:
        XMLGregorianCalendar calOut = withMapper.readValue(numStr, XMLGregorianCalendar.class);
        assertNotNull(calOut);
        assertEquals(timestamp, calOut.toGregorianCalendar().getTimeInMillis());

        ObjectMapper mapper = new ObjectMapper();
        // and then textual variant
        // this is ALMOST same as default for XMLGregorianCalendar... just need to unify Z/+0000
        String exp = cal.toXMLFormat();
        String act = mapper.writer()
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writeValueAsString(cal);
        act = act.substring(1, act.length() - 1); // remove quotes
        exp = removeZ(exp);
        act = removeZ(act);
        assertEquals(exp, act);

        // and deserialization from default textual representation
        exp = cal.toXMLFormat();
        assertEquals(cal, MAPPER.readValue(q(exp), XMLGregorianCalendar.class),
            "Should deserialize to equal XMLGregorianCalendar ('"+exp+"')");
    }

    private String removeZ(String dateStr) {
        if (dateStr.endsWith("Z")) {
            return dateStr.substring(0, dateStr.length()-1);
        }
        if (dateStr.endsWith("+00:00")) {
            return dateStr.substring(0, dateStr.length()-6);
        }
        return dateStr;
    }

    /*
    /**********************************************************************
    /* Deserializer tests
    /**********************************************************************
     */

    @Test
    public void testQNameDeser() throws Exception
    {
        QName qn = new QName("http://abc", "tag", "prefix");
        String qstr = qn.toString();
        assertEquals(qn, MAPPER.readValue(q(qstr), QName.class),
            "Should deserialize to equal QName (exp serialization: '"+qstr+"')");

        // [databind#4450]
        qn = MAPPER.readValue(q(""), QName.class);
        assertNotNull(qn);
        assertEquals("", qn.getLocalPart());
    }

    @Test
    public void testQNameDeserFromObject() throws Exception
    {
        // Ok to read with standard ObjectMapper, no `@JsonFormat` needed
        _verifyQName("{'namespaceURI':'http://abc','localPart':'tag','prefix':'prefix'}",
                "http://abc", "tag", "prefix");

        // Explicit JSON `null` for optional 'namespaceURI' / 'prefix' means "not defined",
        // not a failure (unlike other non-STRING values)
        _verifyQName("{'localPart':'tag','namespaceURI':null}", "", "tag", "");
        _verifyQName("{'localPart':'tag','namespaceURI':'http://abc','prefix':null}",
                "http://abc", "tag", "");
        // and empty Strings similarly remain valid
        _verifyQName("{'localPart':'tag','namespaceURI':'','prefix':''}", "", "tag", "");

        // 'prefix' is retained even if 'namespaceURI' not defined
        _verifyQName("{'localPart':'tag','prefix':'p'}", "", "tag", "p");
    }

    @Test
    public void testQNameDeserFail() throws Exception
    {
        _verifyQNameFail("{}", "Object value for `QName` is missing required property 'localPart'");
        _verifyQNameFail("{'localPart': 123}",
                "Object value property 'localPart'", "must be of type STRING, not NUMBER");
        // Symmetric to localPart: namespaceURI / prefix must also reject non-STRING
        _verifyQNameFail("{'localPart':'tag','namespaceURI':123}",
                "namespaceURI", "must be of type STRING");
        _verifyQNameFail("{'localPart':'tag','namespaceURI':'http://abc','prefix':true}",
                "prefix", "must be of type STRING");
        // ... and 'prefix' is validated even when unusable due to missing 'namespaceURI'
        _verifyQNameFail("{'localPart':'tag','prefix':123}",
                "prefix", "must be of type STRING");
    }

    private void _verifyQName(String json, String expNs, String expLocal, String expPrefix)
        throws Exception
    {
        QName qn = MAPPER.readValue(a2q(json), QName.class);
        assertEquals(expNs, qn.getNamespaceURI(), json);
        assertEquals(expLocal, qn.getLocalPart(), json);
        assertEquals(expPrefix, qn.getPrefix(), json);
    }

    private void _verifyQNameFail(String json, String... expMsgs) throws Exception
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(a2q(json), QName.class), json);
        verifyException(e, expMsgs);
    }

    /*
    /**********************************************************************
    /* Polymorphic handling tests
    /**********************************************************************
     */

    @Test
    public void testPolymorphicXMLGregorianCalendar() throws Exception
    {
        XMLGregorianCalendar cal = DatatypeFactory.newInstance().newXMLGregorianCalendar
                (1974, 10, 10, 18, 15, 17, 123, 0);
        String json = POLY_MAPPER.writeValueAsString(cal);
        Object result = POLY_MAPPER.readValue(json, Object.class);
        if (!(result instanceof XMLGregorianCalendar)) {
            fail("Expected a `XMLGregorianCalendar`, got: "+result.getClass());
        }
        assertEquals(cal, result);
    }

    // [databind#6175] Object-shaped QName must round-trip when polymorphic type
    // id is written as a property (type deserializer consumes START_OBJECT);
    // WRAPPER_ARRAY / WRAPPER_OBJECT leave START_OBJECT for the QName deserializer
    @Test
    public void qnameObjectFormWithPolymorphicTyping() throws Exception
    {
        QName original = new QName("http://namespace", "test", "p");
        for (JsonTypeInfo.As inclusion : new JsonTypeInfo.As[] { JsonTypeInfo.As.PROPERTY,
                JsonTypeInfo.As.WRAPPER_ARRAY, JsonTypeInfo.As.WRAPPER_OBJECT }) {
            ObjectMapper mapper = mapperWithQNameObjectTyping(inclusion);
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("qname", original);
            QName back = (QName) mapper.readValue(mapper.writeValueAsString(value), Map.class)
                    .get("qname");
            assertQNameEquals(original, back);
        }
    }

    // [databind#6175] Type id as the only property leaves parser on END_OBJECT:
    // should still report the missing 'localPart', not an unexpected-token failure
    @Test
    public void qnameObjectFormWithOnlyTypeIdProperty() throws Exception
    {
        ObjectMapper mapper = mapperWithQNameObjectTyping(JsonTypeInfo.As.PROPERTY);
        String json = """
                {"@class":"java.util.LinkedHashMap",
                 "qname":{"@class":"javax.xml.namespace.QName"}}
                """;
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue(json, Map.class));
        verifyException(e, "missing required property 'localPart'");
    }

    private ObjectMapper mapperWithQNameObjectTyping(JsonTypeInfo.As inclusion) {
        return jsonMapperBuilder()
                .activateDefaultTyping(NoCheckSubTypeValidator.instance,
                        DefaultTyping.NON_FINAL, inclusion)
                .withConfigOverride(QName.class,
                        cfg -> cfg.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.OBJECT)))
                .build();
    }

    // QName.equals() ignores prefix
    private static void assertQNameEquals(QName expected, QName actual) {
        assertEquals(expected.getLocalPart(), actual.getLocalPart());
        assertEquals(expected.getNamespaceURI(), actual.getNamespaceURI());
        assertEquals(expected.getPrefix(), actual.getPrefix());
    }

    /*
    /**********************************************************************
    /* StreamReadConstraints validation tests
    /**********************************************************************
     */

    @Test
    public void testDurationNumberLengthConstraint() throws Exception
    {
        // Create a mapper with a small maxNumberLength to test the constraint
        JsonFactory jsonFactory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder().maxNumberLength(100).build())
                .build();
        ObjectMapper constrainedMapper = JsonMapper.builder(jsonFactory).build();

        // A Duration with a year component that has 120 digits should exceed the limit
        String bigDuration = "\"P" + repeatString("9", 120) + "Y\"";
        _verifyTooLong(constrainedMapper, bigDuration, Duration.class);

        // A normal-length Duration should still work
        Duration dur = constrainedMapper.readValue("\"P1Y2M3D\"", Duration.class);
        assertNotNull(dur);
        assertEquals(1, dur.getYears());
        assertEquals(2, dur.getMonths());
        assertEquals(3, dur.getDays());
    }

    @Test
    public void testXMLGregorianCalendarNumberLengthConstraint() throws Exception
    {
        // Create a mapper with a small maxNumberLength to test the constraint
        JsonFactory jsonFactory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder().maxNumberLength(100).build())
                .build();
        ObjectMapper constrainedMapper = JsonMapper.builder(jsonFactory).build();

        // Time-only value (valid xs:time lexical form, not handled by _parseDate):
        // without the constraint check this falls through to
        // DatatypeFactory.newXMLGregorianCalendar(), which parses the fractional
        // seconds via the O(n^2) BigDecimal(String) constructor.
        String bigCalendar = "\"00:00:00." + repeatString("9", 120) + "\"";
        _verifyTooLong(constrainedMapper, bigCalendar, XMLGregorianCalendar.class);

        // A normal-length XMLGregorianCalendar should still work
        XMLGregorianCalendar cal = constrainedMapper.readValue("\"2023-01-01T00:00:00\"", XMLGregorianCalendar.class);
        assertNotNull(cal);
        assertEquals(2023, cal.getYear());
        assertEquals(1, cal.getMonth());
        assertEquals(1, cal.getDay());
        assertEquals(0, cal.getHour());
        assertEquals(0, cal.getMinute());
        assertEquals(0, cal.getSecond());

        // Use a standard ISO-8601 date-time format (the kind _parseDate handles) but
        // with an excessively long year component. The validation fires before _parseDate
        // is reached, so this should be rejected by the constraint check.
        String bigDateTime = "\"" + repeatString("9", 120) + "-01-01T00:00:00\"";
        _verifyTooLong(constrainedMapper, bigDateTime, XMLGregorianCalendar.class);
    }

    // Same checks but relying on default StreamReadConstraints (1000), without
    // any explicit configuration
    @Test
    public void testDefaultNumberLengthConstraints() throws Exception
    {
        final int len = StreamReadConstraints.DEFAULT_MAX_NUM_LEN + 100;

        _verifyTooLong(MAPPER, q("P" + repeatString("9", len) + "Y"), Duration.class);
        _verifyTooLong(MAPPER, q("00:00:00." + repeatString("9", len)), XMLGregorianCalendar.class);
    }

    private void _verifyTooLong(ObjectMapper mapper, String json, Class<?> type) {
        StreamConstraintsException e = assertThrows(StreamConstraintsException.class,
                () -> mapper.readValue(json, type), type.getName());
        verifyException(e, "exceeds the maximum allowed");
    }

    // QName has no numeric components, so the number-length check must not
    // apply to it: long local parts remain bound by max String length only
    @Test
    public void testQNameNotConstrainedByNumberLength() throws Exception
    {
        String localPart = repeatString("a", StreamReadConstraints.DEFAULT_MAX_NUM_LEN + 100);
        QName qn = MAPPER.readValue(q(localPart), QName.class);
        assertEquals(localPart, qn.getLocalPart());
    }
}
