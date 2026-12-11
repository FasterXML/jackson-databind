package tools.jackson.databind.cfg;

import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import tools.jackson.databind.*;
import tools.jackson.databind.deser.DeserializerCache;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ser.SerializerCache;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.util.LookupCache;
import tools.jackson.databind.util.SimpleLookupCache;
import tools.jackson.databind.util.TypeKey;

import static org.junit.jupiter.api.Assertions.*;

/**
 * <a href="https://github.com/FasterXML/jackson-databind/issues/2502">
 * [databind#2502] Test for adding a way to configure Caches Jackson uses</a>
 */
public class CacheProviderTest
{
    static class RandomBean {
        public int point;
    }

    static class AnotherBean {
        public int height;
    }

    static class SerBean {
        public int slide = 123;
    }

    static class SimpleTestCache implements LookupCache<JavaType, ValueDeserializer<Object>> {

        final HashMap<JavaType, ValueDeserializer<Object>> _cachedDeserializers;

        boolean invokedAtLeastOnce = false;

        public SimpleTestCache(int cacheSize) {
            _cachedDeserializers = new HashMap<>(cacheSize);
        }

        @Override
        public int size() {
            return _cachedDeserializers.size();
        }

        @Override
        public ValueDeserializer<Object> get(JavaType key) {
            invokedAtLeastOnce = true;
            return _cachedDeserializers.get(key);
        }

        @Override
        public ValueDeserializer<Object> put(JavaType key, ValueDeserializer<Object> value) {
            invokedAtLeastOnce = true;
            return _cachedDeserializers.put(key, value);
        }

        @Override
        public ValueDeserializer<Object> putIfAbsent(JavaType key, ValueDeserializer<Object> value) {
            invokedAtLeastOnce = true;
            return _cachedDeserializers.putIfAbsent(key, value);
        }

        @Override
        public void clear() {
            _cachedDeserializers.clear();
        }

        boolean isInvokedAtLeastOnce() {
            return invokedAtLeastOnce;
        }

        @Override
        public LookupCache<JavaType, ValueDeserializer<Object>> snapshot() {
            return this;
        }

        @Override
        public LookupCache<JavaType, ValueDeserializer<Object>> emptyCopy() {
            return this;
        }
    }

    /**
     * Provider that uses given caches, if any; or new default ones if not.
     */
    static class TestCacheProvider implements CacheProvider {
        private static final long serialVersionUID = 1L;

        final LookupCache<JavaType, ValueDeserializer<Object>> _deserCache;
        final LookupCache<TypeKey, ValueSerializer<Object>> _serCache;
        final LookupCache<Object, JavaType> _typeFactoryCache;

        int createCacheCount = 0;

        TestCacheProvider(LookupCache<JavaType, ValueDeserializer<Object>> deserCache,
                LookupCache<TypeKey, ValueSerializer<Object>> serCache,
                LookupCache<Object, JavaType> typeFactoryCache) {
            _deserCache = deserCache;
            _serCache = serCache;
            _typeFactoryCache = typeFactoryCache;
        }

        @Override
        public LookupCache<JavaType, ValueDeserializer<Object>> forDeserializerCache(DeserializationConfig config) {
            createCacheCount++;
            return (_deserCache == null) ? new SimpleLookupCache<>(16, 64) : _deserCache;
        }

        @Override
        public LookupCache<TypeKey, ValueSerializer<Object>> forSerializerCache(SerializationConfig config) {
            return (_serCache == null) ? new SimpleLookupCache<>(16, 64) : _serCache;
        }

        @Override
        public LookupCache<Object, JavaType> forTypeFactory() {
            return (_typeFactoryCache == null) ? new SimpleLookupCache<>(16, 64) : _typeFactoryCache;
        }
    }

    static class CustomTestSerializerCache extends SimpleLookupCache<TypeKey, ValueSerializer<Object>> {
        private static final long serialVersionUID = 1L;

        public boolean _isInvoked = false;
        public CustomTestSerializerCache() {
            super(8, 64);
        }

        @Override
        public ValueSerializer<Object> put(TypeKey key, ValueSerializer<Object> value) {
            _isInvoked = true;
            return super.put(key, value);
        }
    }

    static class CustomTestTypeFactoryCache extends SimpleLookupCache<Object,JavaType> {
        private static final long serialVersionUID = 1L;

        public boolean _isInvoked = false;

        public CustomTestTypeFactoryCache() {
            super(8, 16);
        }

        @Override
        public JavaType putIfAbsent(Object key, JavaType value) {
            _isInvoked = true;
            return super.putIfAbsent(key, value);
        }

        // Needed to retain identity for tests
        @Override
        public CustomTestTypeFactoryCache snapshot() {
            return this;
        }

        @Override
        public CustomTestTypeFactoryCache emptyCopy() {
            return this;
        }
    }

    /*
    /**********************************************************************
    /* Unit tests
    /**********************************************************************
     */

    /**
     * Sanity test for deserialization with {@link CacheProvider#forDeserializerCache(DeserializationConfig)}
     */
    @Test
    public void sanityCheckDeserializerCacheSize() throws Exception
    {
        // with positive value
        _verifyDeserializeSuccess(DefaultCacheProvider.builder()
                .maxDeserializerCacheSize(1234).build());
        // with zero value
        _verifyDeserializeSuccess(DefaultCacheProvider.builder()
                .maxDeserializerCacheSize(0).build());

        // custom
        SimpleTestCache cache = new SimpleTestCache(123);
        _verifyDeserializeSuccess(new TestCacheProvider(cache, null, null));
        assertTrue(cache.isInvokedAtLeastOnce());
    }

    private void _verifyDeserializeSuccess(CacheProvider cacheProvider) throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .cacheProvider(cacheProvider)
                .build();
        assertNotNull(mapper.readValue("{\"point\":24}", RandomBean.class));
    }

    @Test
    public void testDefaultCacheProviderSharesCache() throws Exception
    {
        // Arrange
        // 1. shared CacheProvider
        TestCacheProvider cacheProvider = new TestCacheProvider(new SimpleTestCache(123), null, null);
        // 2. two different mapper instances
        ObjectMapper mapper1 = JsonMapper.builder()
                .cacheProvider(cacheProvider)
                .build();
        ObjectMapper mapper2 = JsonMapper.builder()
                .cacheProvider(cacheProvider)
                .build();

        // Act
        // 3. Add two different types to each mapper cache
        mapper1.readValue("{\"point\":24}", RandomBean.class);
        mapper2.readValue("{\"height\":24}", AnotherBean.class);

        // Assert
        // 4. Should have created two cache instance
        assertEquals(2, cacheProvider.createCacheCount);
    }

    @Test
    public void testBuilderCacheSizes() throws Exception
    {
        // defaults for unspecified sizes
        _verifySizes(DefaultCacheProvider.builder().build(),
                DeserializerCache.DEFAULT_MAX_CACHE_SIZE,
                SerializerCache.DEFAULT_MAX_CACHE_SIZE,
                TypeFactory.DEFAULT_MAX_CACHE_SIZE);
        _verifySizes(DefaultCacheProvider.builder().maxSerializerCacheSize(1234).build(),
                DeserializerCache.DEFAULT_MAX_CACHE_SIZE,
                1234,
                TypeFactory.DEFAULT_MAX_CACHE_SIZE);
        // can disable individual caches
        _verifySizes(DefaultCacheProvider.builder().maxDeserializerCacheSize(0).build(),
                0,
                SerializerCache.DEFAULT_MAX_CACHE_SIZE,
                TypeFactory.DEFAULT_MAX_CACHE_SIZE);
        // and use extreme values
        _verifySizes(DefaultCacheProvider.builder()
                .maxDeserializerCacheSize(0)
                .maxSerializerCacheSize(0)
                .maxTypeFactoryCacheSize(0)
                .build(),
                0, 0, 0);
        _verifySizes(DefaultCacheProvider.builder()
                .maxDeserializerCacheSize(Integer.MAX_VALUE)
                .maxSerializerCacheSize(Integer.MAX_VALUE)
                .maxTypeFactoryCacheSize(Integer.MAX_VALUE)
                .build(),
                Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);

        // but not negative ones
        _verifyNegativeFails(() -> DefaultCacheProvider.builder().maxDeserializerCacheSize(-1),
                "maxDeserializerCacheSize");
        _verifyNegativeFails(() -> DefaultCacheProvider.builder().maxSerializerCacheSize(-1),
                "maxSerializerCacheSize");
        _verifyNegativeFails(() -> DefaultCacheProvider.builder().maxTypeFactoryCacheSize(-1),
                "maxTypeFactoryCacheSize");
    }

    private void _verifySizes(DefaultCacheProvider provider,
            int expDeser, int expSer, int expTypeFactory)
    {
        assertEquals(expDeser, provider._maxDeserializerCacheSize);
        assertEquals(expSer, provider._maxSerializerCacheSize);
        assertEquals(expTypeFactory, provider._maxTypeFactoryCacheSize);
    }

    private void _verifyNegativeFails(Executable action, String sizeName)
    {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action);
        assertTrue(e.getMessage().contains("Cannot set "+sizeName+" to a negative value"));
    }

    /**
     * Sanity test for serialization with {@link CacheProvider#forSerializerCache(SerializationConfig)}
     */
    @Test
    public void sanityCheckSerializerCacheSize() throws Exception
    {
        // with positive value
        _verifySerializeSuccess(_defaultProviderWithSerCache(1234));
        // with zero value
        _verifySerializeSuccess(_defaultProviderWithSerCache(0));

        // custom
        CustomTestSerializerCache cache = new CustomTestSerializerCache();
        _verifySerializeSuccess(new TestCacheProvider(null, cache, null));
        assertTrue(cache._isInvoked); // -- verify that custom cache is actually used
    }

    private CacheProvider _defaultProviderWithSerCache(int maxSerializerCacheSize)
    {
        return DefaultCacheProvider.builder()
                .maxSerializerCacheSize(maxSerializerCacheSize)
                .build();
    }

    private void _verifySerializeSuccess(CacheProvider cacheProvider) throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
                .cacheProvider(cacheProvider)
                .build();
        assertEquals("{\"slide\":123}",
                mapper.writeValueAsString(new SerBean()));
    }

    /**
     * Sanity test for serialization with {@link CacheProvider#forTypeFactory()}
     */
    @Test
    public void sanityCheckTypeFactoryCacheSize() throws Exception
    {
        // custom
        CustomTestTypeFactoryCache cache = new CustomTestTypeFactoryCache();
        ObjectMapper mapper = JsonMapper.builder()
                .cacheProvider(new TestCacheProvider(null, null, cache))
                .build();
        mapper.getTypeFactory().constructParametricType(List.class, HashMap.class);
        assertTrue(cache._isInvoked);
    }
}
