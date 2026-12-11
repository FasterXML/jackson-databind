package tools.jackson.databind.deser.builder;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static tools.jackson.databind.testutil.DatabindTestUtil.a2q;

public class BuilderWithUnwrappedTest
{
    final static class Name {
        private final String first;
        private final String last;

        @JsonCreator
        Name(
                @JsonProperty("first_name") String first,
                @JsonProperty("last_name") String last
        ) {
            this.first = first;
            this.last = last;
        }

        String getFirst() {
            return first;
        }

        String getLast() {
            return last;
        }
    }

    @JsonDeserialize(builder = Person.Builder.class)
    final static class Person {
        private final long id;
        private final Name name;
        private final int age;
        private final boolean alive;

        Person(Builder builder) {
            id = builder.id;
            name = builder.name;
            age = builder.age;
            alive = builder.alive;
        }

        long getId() {
            return id;
        }

        Name getName() {
            return name;
        }

        int getAge() {
            return age;
        }

        boolean isAlive() {
            return alive;
        }

        @JsonPOJOBuilder(withPrefix = "set")
        final static class Builder {
            final long id;
            Name name;
            int age;
            boolean alive;

            public Builder(@JsonProperty("person_id") long id) {
                this.id = id;
            }

            @JsonUnwrapped
            void setName(Name name) {
                this.name = name;
            }

            @JsonProperty("years_old")
            void setAge(int age) {
                this.age = age;
            }

            @JsonProperty("living")
            void setAlive(boolean alive) {
                this.alive = alive;
            }

            Person build() {
                return new Person(this);
            }
        }
    }

    @JsonDeserialize(builder = Animal.Builder.class)
    final static class Animal {
        private final long id;
        private final Name name;
        private final int age;
        private final boolean alive;

        Animal(Builder builder) {
            id = builder.id;
            name = builder.name;
            age = builder.age;
            alive = builder.alive;
        }

        long getId() {
            return id;
        }

        Name getName() {
            return name;
        }

        int getAge() {
            return age;
        }

        boolean isAlive() {
            return alive;
        }

        @JsonPOJOBuilder(withPrefix = "set")
        final static class Builder {
            final long id;
            Name name;
            int age;
            final boolean alive;

            public Builder(
                    @JsonProperty("animal_id") long id,
                    @JsonProperty("living") boolean alive
            ) {
                this.id = id;
                this.alive = alive;
            }

            @JsonUnwrapped
            void setName(Name name) {
                this.name = name;
            }

            @JsonProperty("years_old")
            void setAge(int age) {
                this.age = age;
            }

            Animal build() {
                return new Animal(this);
            }
        }
    }

    @JsonDeserialize(builder = AnimalNoCreator.Builder.class)
    final static class AnimalNoCreator {
        private final long id;
        private final Name name;
        private final String age;

        AnimalNoCreator(Builder builder) {
            id = builder.id;
            name = builder.name;
            age = builder.age;
        }

        long getId() {
            return id;
        }

        Name getName() {
            return name;
        }

        String getAge() {
            return age;
        }

        @JsonPOJOBuilder(withPrefix = "set")
        final static class Builder {
            long id;
            Name name;
            String age;

            Builder() { }

            @JsonProperty("animal_id")
            public void setId(long i) {
                id = i;
            }

            @JsonUnwrapped
            void setName(Name name) {
                this.name = name;
            }

            @JsonProperty("years_old")
            void setAge(String age) {
                this.age = age;
            }

            AnimalNoCreator build() {
                return new AnimalNoCreator(this);
            }
        }
    }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = new ObjectMapper();

    // Creator property at beginning, in middle, at end
    @Test
    public void testWithUnwrappedAndCreatorSingleParameter() throws Exception {
        for (String json : new String[] {
                "{'person_id':1234,'first_name':'John','last_name':'Doe','years_old':30,'living':true}",
                "{'first_name':'John','last_name':'Doe','person_id':1234,'years_old':30,'living':true}",
                "{'first_name':'John','last_name':'Doe','years_old':30,'living':true,'person_id':1234}",
        }) {
            Person person = MAPPER.readValue(a2q(json), Person.class);
            assertEquals(1234, person.getId());
            _verifyName(person.getName());
            assertEquals(30, person.getAge());
            assertTrue(person.isAlive());
        }
    }

    // Creator properties at beginning, in middle, at end
    @Test
    public void testWithUnwrappedAndCreatorMultipleParameters() throws Exception {
        for (String json : new String[] {
                "{'animal_id':1234,'living':true,'first_name':'John','last_name':'Doe','years_old':30}",
                "{'first_name':'John','animal_id':1234,'last_name':'Doe','living':true,'years_old':30}",
                "{'first_name':'John','last_name':'Doe','years_old':30,'living':true,'animal_id':1234}",
        }) {
            Animal animal = MAPPER.readValue(a2q(json), Animal.class);
            assertEquals(1234, animal.getId());
            _verifyName(animal.getName());
            assertEquals(30, animal.getAge());
            assertTrue(animal.isAlive());
        }
    }

    @Test
    public void testWithUnwrappedNoCreator() throws Exception {
        final String json = a2q("{'first_name':'John','last_name':'Doe','years_old':'30','animal_id':1234}");

        AnimalNoCreator animal = MAPPER.readValue(json, AnimalNoCreator.class);
        assertEquals(1234, animal.getId());
        _verifyName(animal.getName());
        assertEquals("30", animal.getAge());
    }

    private void _verifyName(Name name) {
        assertNotNull(name);
        assertEquals("John", name.getFirst());
        assertEquals("Doe", name.getLast());
    }
}
