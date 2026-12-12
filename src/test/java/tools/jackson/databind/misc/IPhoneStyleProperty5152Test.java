package tools.jackson.databind.misc;

import java.util.function.Function;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#5152] Support "iPhone" style capitalized properties
public class IPhoneStyleProperty5152Test
    extends DatabindTestUtil
{
    static class IPhoneBean {
        private String iPhone;

        public String getIPhone() {
            return iPhone;
        }

        public void setIPhone(String value) {
            iPhone = value;
        }
    }

    static class RegularBean {
        private String phoneNumber;

        public String getPhoneNumber() {
            return phoneNumber;
        }

        public void setPhoneNumber(String value) {
            phoneNumber = value;
        }
    }

    // [databind#2835]: "dLogHeader" property
    static class DLogHeaderBean {
        private String DLogHeader;

        public String getDLogHeader() {
            return DLogHeader;
        }

        public void setDLogHeader(String value) {
            DLogHeader = value;
        }
    }

    static class KBSBroadCastingBean {
        private String KBSBroadCasting;

        public String getKBSBroadCasting() {
            return KBSBroadCasting;
        }

        public void setKBSBroadCasting(String value) {
            KBSBroadCasting = value;
        }
    }

    static class PhoneBean {
        private String Phone;

        public String getPhone() {
            return Phone;
        }
        public void setPhone(String value) {
            Phone = value;
        }
    }

    // [databind#2696]
    static class OAuthTokenBean {
        protected String oAuthToken;

        public OAuthTokenBean(String t) {
            oAuthToken = t;
        }

        public String getOAuthToken() {
            return this.oAuthToken;
        }

        public void setOAuthToken(String oAuthToken) {
            this.oAuthToken = oAuthToken;
        }
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            // Already enabled by default in 3.x, but let's be explicit
            .enable(MapperFeature.FIX_FIELD_NAME_UPPER_CASE_PREFIX)
            .build();

    @Test
    public void testUpperCasePrefixProperties() throws Exception {
        _verifyRoundTrip("iPhone", "iPhone 15", IPhoneBean.class, IPhoneBean::getIPhone);
        // regular POJO property
        _verifyRoundTrip("phoneNumber", "123-456-7890", RegularBean.class, RegularBean::getPhoneNumber);
        // [databind#2835]: "dLogHeader" property
        _verifyRoundTrip("DLogHeader", "Debug Log Header", DLogHeaderBean.class, DLogHeaderBean::getDLogHeader);
        _verifyRoundTrip("KBSBroadCasting", "Korean Broadcasting System",
                KBSBroadCastingBean.class, KBSBroadCastingBean::getKBSBroadCasting);
        _verifyRoundTrip("Phone", "iPhone 15", PhoneBean.class, PhoneBean::getPhone);
    }

    // [databind#2696]
    @Test
    public void testOAuthProperty() throws Exception {
        assertEquals(a2q("{'oAuthToken':'123'}"),
                MAPPER.writeValueAsString(new OAuthTokenBean("123")));
    }

    private <T> void _verifyRoundTrip(String name, String value, Class<T> type,
            Function<T, String> getter) throws Exception
    {
        final String json = "{\""+name+"\":\""+value+"\"}";
        T result = MAPPER.readValue(json, type);
        assertNotNull(result, name);
        assertEquals(value, getter.apply(result), name);
        assertEquals(json, MAPPER.writeValueAsString(result), name);
    }
}
