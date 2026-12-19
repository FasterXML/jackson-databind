package tools.jackson.databind.misc;

import java.util.*;
import java.util.concurrent.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

public class RaceCondition738Test extends DatabindTestUtil
{
    static abstract class AbstractHasSubTypes implements HasSubTypes { }

    public static class TypeOne extends AbstractHasSubTypes {
        private final String id;
        public TypeOne(String id) {
            this.id = id;
        }
        @JsonProperty
        public String getId() {
            return id;
        }
        @Override
        public String getType() {
            return TypeOne.class.getSimpleName();
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.WRAPPER_OBJECT)
    @JsonSubTypes({
        @JsonSubTypes.Type(value = TypeOne.class, name = "one")
    })
    public interface HasSubTypes {
        String getType();
    }

    public static class Wrapper {
        private final HasSubTypes hasSubTypes;

        Wrapper(HasSubTypes hasSubTypes) {
            this.hasSubTypes = hasSubTypes;
        }

        @JsonProperty
        public HasSubTypes getHasSubTypes() {
            return hasSubTypes;
        }
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    @Test
    public void testRepeatedly() throws Exception {
        final int COUNT = 3000;
        // Reuse threads across rounds: creating new ones for each round
        // dominates time taken
        ExecutorService executor = Executors.newFixedThreadPool(NUM_THREADS);
        try {
            for (int i = 0; i < COUNT; i++) {
                runOnce(executor, i, COUNT);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private final static int NUM_THREADS = 4;

    void runOnce(ExecutorService executor, int round, int max) throws Exception {
        final ObjectMapper mapper = newJsonMapper();
        Callable<String> writeJson = new Callable<String>() {
            @Override
            public String call() throws Exception {
                Wrapper wrapper = new Wrapper(new TypeOne("test"));
                return mapper.writeValueAsString(wrapper);
            }
        };

        List<Future<String>> jsonFutures = new ArrayList<Future<String>>();
        for (int i = 0; i < NUM_THREADS; i++) {
            jsonFutures.add(executor.submit(writeJson));
        }

        for (Future<String> jsonFuture : jsonFutures) {
            String json = jsonFuture.get(5, TimeUnit.SECONDS);
            JsonNode tree = mapper.readTree(json);
            JsonNode wrapped = tree.get("hasSubTypes");

            if (!wrapped.has("one")) {
                throw new IllegalStateException("Round #"+round+"/"+max+" ; missing property 'one', source: "+json);
            }
        }
    }
}
