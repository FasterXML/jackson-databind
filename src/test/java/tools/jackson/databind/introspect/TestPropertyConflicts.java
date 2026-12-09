package tools.jackson.databind.introspect;

import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests verifying handling of potential and actual
 * conflicts, regarding property handling.
 */
public class TestPropertyConflicts extends DatabindTestUtil
{
    // error message for conflicting getters sub-optimal
    static class BeanWithConflict
    {
        public int getX() { return 3; }
        public boolean getx() { return false; }
    }

    // [databind#238]
    protected static class Getters1A
    {
        @JsonProperty
        protected int value = 3;

        public int getValue() { return value+1; }
        public boolean isValue() { return false; }
    }

    // variant where order of declarations is reversed; to try to
    // ensure declaration order won't break things
    protected static class Getters1B
    {
        public boolean isValue() { return false; }

        @JsonProperty
        protected int value = 3;

        public int getValue() { return value+1; }
    }

    protected static class InferingIntrospector extends JacksonAnnotationIntrospector
    {
        private static final long serialVersionUID = 1L;

        @Override
        public String findImplicitPropertyName(MapperConfig<?> config, AnnotatedMember member) {
            String name = member.getName();
            if (name.startsWith("_")) {
                return name.substring(1);
            }
            return null;
        }
    }

    static class Infernal {
        public String _name() { return "foo"; }
        public String getName() { return "Bob"; }

        public void setStuff(String value) { ; // ok
        }

        public void _stuff(String value) {
            throw new UnsupportedOperationException();
        }
    }

    // For [databind#541]
    static class Bean541 {
        protected String str;

        @JsonCreator
        public Bean541(@JsonProperty("str") String str) {
            this.str = str;
        }

        @JsonProperty("s")
        public String getStr() {
            return str;
        }
     }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testFailWithDupProps() throws Exception
    {
        BeanWithConflict bean = new BeanWithConflict();
        // Must allow "getx"
        ObjectMapper mapper = jsonMapperBuilder()
                .accessorNaming(new DefaultAccessorNamingStrategy.Provider()
                        .withFirstCharAcceptance(true, false))
                .build();
        InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                () -> mapper.writeValueAsString(bean));
        verifyException(e, "Conflicting getter definitions");
    }

    // [databind#238]: ok to have getter, "isGetter"
    @Test
    public void testRegularAndIsGetter() throws Exception
    {
        final ObjectWriter writer = MAPPER.writer();

        // first, serialize without probs:
        assertEquals("{\"value\":4}", writer.writeValueAsString(new Getters1A()));
        assertEquals("{\"value\":4}", writer.writeValueAsString(new Getters1B()));

        // and similarly, deserialize
        ObjectMapper mapper = newJsonMapper();
        assertEquals(1, mapper.readValue("{\"value\":1}", Getters1A.class).value);
        assertEquals(2, mapper.readValue("{\"value\":2}", Getters1B.class).value);
    }

    @Test
    public void testInferredNameConflictsWithGetters() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .annotationIntrospector(new InferingIntrospector())
                .build();
        String json = mapper.writeValueAsString(new Infernal());
        assertEquals(a2q("{'name':'Bob'}"), json);
    }

    @Test
    public void testInferredNameConflictsWithSetters() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .annotationIntrospector(new InferingIntrospector())
                .build();
        Infernal inf = mapper.readValue(a2q("{'stuff':'Bob'}"), Infernal.class);
        assertNotNull(inf);
    }

    @Test
    public void testIssue541() throws Exception {
        ObjectMapper mapper = jsonMapperBuilder()
                .disable(MapperFeature.USE_GETTERS_AS_SETTERS)
                .build();
        Bean541 data = mapper.readValue("{\"str\":\"the string\"}", Bean541.class);
        if (data == null) {
            throw new IllegalStateException("data is null");
        }
        if (!"the string".equals(data.getStr())) {
            throw new IllegalStateException("bad value for data.str");
        }
    }

    interface CollectionValues {
        Collection<String> getValues();
    }

    interface ListValues {
        List<String> getValues();
    }

    interface CollectionThenList extends CollectionValues, ListValues {}

    interface ListThenCollection extends ListValues, CollectionValues {}

    @Test
    public void covariantReturnTypeGettersPreferMostSpecific() {
        AnnotatedClass colFirst = AnnotatedClassResolver.resolve(
                MAPPER.serializationConfig(),
                MAPPER.constructType(CollectionThenList.class),
                MAPPER.serializationConfig());
        AnnotatedClass listFirst = AnnotatedClassResolver.resolve(
                MAPPER.serializationConfig(),
                MAPPER.constructType(ListThenCollection.class),
                MAPPER.serializationConfig());

        assertEquals(List.class, colFirst.findMethod("getValues", new Class<?>[0]).getRawReturnType());
        assertEquals(List.class, listFirst.findMethod("getValues", new Class<?>[0]).getRawReturnType());
    }

    interface GenericValue<T> {
        T getValue();
    }

    interface CharSequenceValue {
        CharSequence getValue();
    }

    interface GenericThenCharSequence extends GenericValue<String>, CharSequenceValue {}

    interface CharSequenceThenGeneric extends CharSequenceValue, GenericValue<String> {}

    // [databind#6555]: must compare resolved return types, not erased ones
    // (`T` erases to `Object`, but resolves to more specific `String` here)
    @Test
    public void covariantGenericReturnTypePrefersMostSpecific() {
        for (Class<?> type : new Class<?>[] {
                GenericThenCharSequence.class, CharSequenceThenGeneric.class }) {
            AnnotatedClass ac = AnnotatedClassResolver.resolve(
                    MAPPER.serializationConfig(),
                    MAPPER.constructType(type),
                    MAPPER.serializationConfig());
            AnnotatedMethod getter = ac.findMethod("getValue", new Class<?>[0]);
            assertEquals(String.class, getter.getType().getRawClass(), type.getName());
        }
    }

    interface TypeVarValueA<T> {
        T getValue();
    }

    interface TypeVarValueB<U> {
        U getValue();
    }

    interface CharSequenceVarThenStringVar
        extends TypeVarValueA<CharSequence>, TypeVarValueB<String> {}

    interface StringVarThenCharSequenceVar
        extends TypeVarValueB<String>, TypeVarValueA<CharSequence> {}

    // [databind#6555]: same erased return type (`Object`) but different resolved types
    @Test
    public void covariantTypeVariableReturnTypesPreferMostSpecific() {
        for (Class<?> type : new Class<?>[] {
                CharSequenceVarThenStringVar.class, StringVarThenCharSequenceVar.class }) {
            AnnotatedClass ac = AnnotatedClassResolver.resolve(
                    MAPPER.serializationConfig(),
                    MAPPER.constructType(type),
                    MAPPER.serializationConfig());
            AnnotatedMethod getter = ac.findMethod("getValue", new Class<?>[0]);
            assertEquals(String.class, getter.getType().getRawClass(), type.getName());
        }
    }

    static class PrivateGetterBase {
        @SuppressWarnings("unused")
        private String getX() { return "base"; }
    }

    static class PrivateGetterSub extends PrivateGetterBase {
        @JsonProperty
        @SuppressWarnings("unused")
        private Object getX() { return "sub"; }
    }

    // [databind#6555]: non-overridden (private) super-class method with more
    // specific return type must not replace sub-class method
    @Test
    public void privateSuperClassGetterNotPreferredForReturnType() throws Exception {
        assertEquals("""
                {"x":"sub"}""", MAPPER.writeValueAsString(new PrivateGetterSub()));
    }

    static class GenericValueBase<T> {
        public T getValue() { return null; }
    }

    static class StringValueImpl extends GenericValueBase<String> { }

    static abstract class GenericThenCharSequenceImpl
        implements GenericValue<String>, CharSequenceValue { }

    static abstract class GetValueMixIn {
        @JsonProperty("renamed")
        public abstract Object getValue();
    }

    // [databind#6555]: mix-in placeholder filled by a super-type method must use type
    // resolution context of that super-type (not of the mixed-in class)
    @Test
    public void mixInGetterGenericReturnTypeResolved() {
        for (Class<?> type : new Class<?>[] {
                StringValueImpl.class, GenericThenCharSequenceImpl.class }) {
            ObjectMapper mapper = jsonMapperBuilder()
                    .addMixIn(type, GetValueMixIn.class)
                    .build();
            AnnotatedClass ac = AnnotatedClassResolver.resolve(
                    mapper.serializationConfig(),
                    mapper.constructType(type),
                    mapper.serializationConfig());
            AnnotatedMethod getter = ac.findMethod("getValue", new Class<?>[0]);
            assertEquals(String.class, getter.getType().getRawClass(), type.getName());
        }
    }
}
