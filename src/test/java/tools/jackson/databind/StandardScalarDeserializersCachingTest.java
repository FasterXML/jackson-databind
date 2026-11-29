package tools.jackson.databind;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import tools.jackson.databind.cfg.DeserializationContexts;
import tools.jackson.databind.deser.DeserializerCache;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Standard scalar deserializers for {@link BigDecimal}, {@link UUID} and
 * {@code java.time} values are immutable stateless instances, but (unlike
 * e.g. {@code Integer}/{@code Long} deserializers) they do not declare
 * {@code isCachable() == true}, so every root-level deserialization of these
 * types goes through deserializer construction instead of the per-mapper
 * {@link DeserializerCache}.
 *
 * Since the deserializers themselves are immutable and are additionally
 * contextualized per property (as required by the {@code isCachable()}
 * contract), they are safe to cache, same as the JDK number deserializers.
 */
public class StandardScalarDeserializersCachingTest extends DatabindTestUtil
{
    static Stream<Arguments> scalarTypesAndValues() {
        return Stream.of(
                // Already-cachable controls:
                Arguments.of(Integer.class, "3"),
                Arguments.of(Long.class, "42"),
                Arguments.of(String.class, "\"abc\""),
                // Not-cachable standard scalars:
                Arguments.of(BigDecimal.class, "1.50"),
                Arguments.of(UUID.class, "\"123e4567-e89b-12d3-a456-426614174000\""),
                Arguments.of(Duration.class, "\"PT1H2M3S\""),
                Arguments.of(Instant.class, "\"2020-06-15T12:00:00Z\""),
                Arguments.of(LocalDate.class, "\"2020-06-15\""),
                Arguments.of(LocalDateTime.class, "\"2020-06-15T12:00:00\""),
                Arguments.of(LocalTime.class, "\"12:00:00\""),
                Arguments.of(Month.class, "\"JUNE\""),
                Arguments.of(MonthDay.class, "\"--06-15\""),
                Arguments.of(OffsetDateTime.class, "\"2020-06-15T12:00:00+03:00\""),
                Arguments.of(OffsetTime.class, "\"12:00:00+03:00\""),
                Arguments.of(Period.class, "\"P1Y2M3D\""),
                Arguments.of(Year.class, "\"2026\""),
                Arguments.of(YearMonth.class, "\"2026-06\""),
                Arguments.of(ZoneId.class, "\"Europe/Paris\""),
                Arguments.of(ZoneOffset.class, "\"+03:00\""),
                Arguments.of(ZonedDateTime.class, "\"2020-06-15T12:00:00+03:00\"")
        );
    }

    @ParameterizedTest
    @MethodSource("scalarTypesAndValues")
    @DisplayName("Deserializing a standard scalar type populates the mapper's deserializer cache")
    void testDefaultScalarDeserializerIsCached(Class<?> type, String json)
    {
        ObjectMapper m = newJsonMapper();
        DeserializationContexts.DefaultImpl dc =
                (DeserializationContexts.DefaultImpl) m._deserializationContexts;
        DeserializerCache cache = dc.cacheForTests();

        assertTrue(cache.cachedDeserializersCount() == 0);

        Object value = m.readValue(json, type);
        assertNotNull(value);

        // Deserializer for 'type' must have been added to the mapper's cache
        // (cached entries may exceed 1 if a nested default type was needed too)
        assertTrue(cache.cachedDeserializersCount() >= 1,
                () -> type.getName() + " deserializer not cached; cache size = "
                        + cache.cachedDeserializersCount());
    }
}
