# AGENTS.md

This file provides guidance to AI coding agents (Claude Code, Codex, Copilot and others) when working with code in this repository.

## Project Overview

Jackson Databind is the general-purpose data-binding library for the Jackson data processor. It provides functionality for converting between JSON and Java POJOs (Plain Old Java Objects), as well as a Tree Model API via JsonNode. While originally designed for JSON, it can work with other data formats through the Jackson ecosystem.

- **Base JDK**: Java 8 (`javac.target.version` = 1.8)
- **Build Tool**: Maven (via `./mvnw`)
- **Main Package**: `com.fasterxml.jackson.databind`

This file describes the **Jackson 2.x line**, and must not hardcode a version number:
read the current one from `pom.xml`.

## Branches and Merge-Forward

This is the single most important thing to get right in this repo.

Branches form an ordered chain, oldest first. Each is a real maintenance branch,
and the version on each is whatever its `pom.xml` says:

```
2.18 → 2.19 → 2.20 → 2.21 → 2.22 → 2.23 → 2.x → 3.1 → 3.2 → 3.3 → 3.x
```

- Numbered `2.y` branches (`2.18` … `2.23`) are **patch** branches for already-released minors.
- `2.x` is the **next 2.x minor** under development.
- `3.1`/`3.2`/`3.3` are 3.x patch branches; `3.x` is the next major.
- There is no `master` branch any more. The default branch (`origin/HEAD`) is `3.x`, so a PR
  opened without choosing a base targets `3.x`: always set the base branch explicitly.

Verify the chain rather than trusting this diagram, since branches open and close:
`git log --merges --oneline origin/<branch>` shows what merges into what. Branches
older than `2.18` (`2.17`, `2.16`) still received merges as recently as Jun 2026, so
"oldest active" is not a settled question — ask before assuming `2.18` is the floor.

**Rules:**

1. **Land a fix on the oldest branch it applies to *and* is allowed on**, not on the newest.
   For 2.x fixes, the branch a PR targets directly must be one of `2.18`, `2.21` or `2.x`:
   - **Regular bug fixes** go no further back than `2.x`, even when the bug is present
     in older versions.
   - **`2.21`** accepts only **critical bug fixes**, security or otherwise.
   - **`2.18`** accepts only **critical security bug fixes**. A critical security bug
     present since 2.18 gets fixed on `2.18`; a critical non-security bug present since
     2.18 gets fixed on `2.21`.
   - A fix for new-in-2.x behavior goes on `2.x`.

   `2.19`, `2.20`, `2.22` and `2.23` are never targeted directly, but fixes still reach
   them as they are merged forward along the chain (see rule 2), and that is fine.
2. **Fixes are merged forward** along the chain (`git merge 2.20` while on `2.21`, etc.).
   Never cherry-pick or re-apply the same fix independently onto two branches — that
   creates conflicts on every subsequent merge-forward.
3. Which branch is "oldest applicable" depends on which branches are still open for
   maintenance; older ones are closed over time. Check recent commits on a branch before
   targeting it, and when in doubt, ask.
4. Security fixes are commonly backported further down the chain than ordinary bug fixes
   (see rule 1 for which branches accept them).

## Build and Test Commands

### Building the Project

```bash
# Full build with tests
./mvnw clean verify

# Build without tests (faster)
./mvnw clean install -DskipTests
```

The `java11`, `java17` and `java21` profiles **auto-activate** from the JDK you are
running (`<jdk>11</jdk>`, `<jdk>17</jdk>`, `<jdk>[21,)</jdk>`). They do not select a
Java version — they add the matching `src/test-jdkNN` sources and `--add-opens` flags
for the JDK already in use. Do not pass `-Pjava17` to "build for Java 17"; forcing a
profile that does not match the running JDK will fail to compile. To test another
Java version, switch JDKs (e.g. via `sdkman`) and rebuild.

Note that `<jdk>11</jdk>` and `<jdk>17</jdk>` prefix-match only 11.x and 17.x, so on
JDK 21 the `test-jdk11` and `test-jdk17` sources are not compiled.

### Running Tests

```bash
# Run all tests. Surefire is pinned to PrimarySuite, which selects the whole
# com.fasterxml.jackson.databind package tree except typepollution tests.
./mvnw test
```

**`-Dtest=...` does not work in this project.** `pom.xml` configures surefire with a
literal `<test>com.fasterxml.jackson.databind.PrimarySuite</test>`, and explicit POM
plugin configuration takes precedence over the `test` user property.
`./mvnw test -Dtest=ObjectMapperTest` silently runs the full ~3800-test suite and
reports success. This is a trap: `-Dtest=SomeTest#someMethod` will report BUILD SUCCESS
without ever running `someMethod`. To run a single class or method, use your IDE, or
temporarily remove the `<test>` element from `pom.xml`.

Surefire runs with `<parallel>classes</parallel>` and `<threadCount>4</threadCount>`:
up to 4 test *classes* execute concurrently, single-threaded within each class. Tests
must therefore not share mutable static state across classes.

`MapperFootprintTest` and the `typepollution` package are excluded from `PrimarySuite`.
Note that type-pollution tests still run during a plain `./mvnw test` on JDK 17, via a
separate surefire execution in the auto-activated `java17` profile.

### Other Useful Commands

```bash
# Check Android SDK compatibility (SDK 26+, via gummy-bears signatures)
./mvnw animal-sniffer:check

# Generate Javadocs
./mvnw javadoc:javadoc

# Run with ErrorProne static analysis
./mvnw clean verify -Perrorprone

# Generate code coverage report (jacoco)
./mvnw verify
# Report available at: target/site/jacoco/index.html
```

## Architecture Overview

### Core Components

Jackson databind is structured around three main responsibilities:

1. **Serialization (Java → JSON)**: Converting Java objects to JSON
2. **Deserialization (JSON → Java)**: Parsing JSON into Java objects
3. **Tree Model**: In-memory JSON representation via JsonNode

### Key Classes and Their Roles

- **`ObjectMapper`**: The main entry point for all databind operations. Thread-safe after configuration. Acts as factory for ObjectReader/ObjectWriter.
- **`ObjectReader`**: Immutable, configured reader for deserialization operations
- **`ObjectWriter`**: Immutable, configured writer for serialization operations
- **`JavaType`**: Represents Java type information with full generic type resolution
- **`JsonNode`**: Base class for tree model representation of JSON

### Package Structure

**`com.fasterxml.jackson.databind`** (root package)
- Core classes: ObjectMapper, ObjectReader, ObjectWriter
- Feature enums: SerializationFeature, DeserializationFeature, MapperFeature
- Base abstractions: JsonSerializer, JsonDeserializer

**`com.fasterxml.jackson.databind.ser`** (serialization)
- `BeanSerializer`: Main POJO serializer
- `BeanSerializerFactory`: Creates serializers for beans
- `BeanPropertyWriter`: Handles individual property serialization
- `std/`: Standard serializers for JDK types (collections, primitives, etc.)
- `impl/`: Implementation details

**`com.fasterxml.jackson.databind.deser`** (deserialization)
- `BeanDeserializer`: Main POJO deserializer
- `BeanDeserializerFactory`: Creates deserializers for beans
- `SettableBeanProperty`: Handles individual property deserialization
- `ValueInstantiator`: Controls object construction (constructors, factories, builders)
- `std/`: Standard deserializers for JDK types
- `impl/`: Implementation details

**`com.fasterxml.jackson.databind.introspect`** (reflection/introspection)
- `AnnotatedClass`, `AnnotatedMethod`, `AnnotatedField`: Reflection wrappers with annotation support
- `POJOPropertiesCollector`: Discovers properties from a class
- `BasicClassIntrospector`: Main introspection entry point
- `VisibilityChecker`: Controls which fields/methods are visible for serialization

**`com.fasterxml.jackson.databind.type`** (type system)
- Type hierarchy for representing Java types with full generics
- `TypeFactory`: Creates JavaType instances

**`com.fasterxml.jackson.databind.node`** (tree model)
- `ObjectNode`, `ArrayNode`, `TextNode`, etc.: Concrete JsonNode implementations

**`com.fasterxml.jackson.databind.jsontype`** (polymorphic types)
- Polymorphic type handling (type ids, type resolvers)
- `SubtypeResolver`: Resolves polymorphic subtypes

**`com.fasterxml.jackson.databind.cfg`** (configuration)
- Configuration objects and builders
- `MapperBuilder`: Modern builder pattern for ObjectMapper configuration

**`com.fasterxml.jackson.databind.module`** (extension mechanism)
- `Module` interface and implementations for extending Jackson

**`com.fasterxml.jackson.databind.util`** (utilities)
- Common utility classes used throughout databind

### Important Design Patterns

**Factory Pattern**: BeanSerializerFactory and BeanDeserializerFactory create serializers/deserializers

**Builder Pattern**: ObjectReader/ObjectWriter use builders for configuration. ValueInstantiator supports Builder-based deserialization.

**Introspection & Caching**: Heavy use of caching for introspected class information and created serializers/deserializers. Thread-safety is critical.

**Contextual Processing**: Serializers/deserializers can be contextual (ContextualSerializer/ContextualDeserializer) to handle different scenarios for the same Java type.

**Visitor Pattern**: JsonFormatVisitorWrapper for schema generation

## Test Organization

Tests are organized by feature area under `src/test/java/com/fasterxml/jackson/databind/`:

- Root package: Core ObjectMapper functionality
- `deser/`: Deserialization tests
- `ser/`: Serialization tests
- `introspect/`: Reflection/introspection tests
- `node/`: Tree model tests
- `type/`: Type system tests
- `jsontype/`: Polymorphic type tests
- `exc/`: Exception handling tests
- `convert/`: Conversion tests

**Test Suite**: `PrimarySuite` is the main JUnit 5 suite. It selects by *package*
(`@SelectPackages("com.fasterxml.jackson.databind")`), so a new test class under that
tree is picked up automatically — there is nothing to register.

**Conventions**:
- JUnit 5 (Jupiter) only: `org.junit.jupiter.api.Test`, `static org.junit.jupiter.api.Assertions.*`.
  JUnit 4 is not on the classpath at all (no `junit:junit` dependency, no vintage engine),
  so `import org.junit.Test` will not compile.
- Static-import shared helpers from `testutil.DatabindTestUtil` rather than reimplementing them.
- Annotate a test that reproduces a known-broken behavior with `@JacksonTestFailureExpected`.
  The interceptor inverts the outcome, so the test passes while the bug exists and starts
  failing once it is fixed — that is the signal to remove the annotation.

**JDK-Specific Tests** (added as test sources by the auto-activated profile for the
running JDK — see [Building the Project](#building-the-project)):
- `src/test-jdk11/`: Java 11 specific tests (`java11` profile, JDK 11.x)
- `src/test-jdk17/`: Java 17 specific tests (`java17` profile, JDK 17.x)
- `src/test-jdk21/`: Java 21+ specific tests (`java21` profile, JDK 21 and up)

## Common Development Patterns

### Adding a New Feature

1. Start with failing test in appropriate test package
2. Implement feature in relevant ser/deser/introspect package
3. Update relevant Feature enum if adding configuration option
4. Ensure thread-safety if modifying cached/shared state
5. Run full test suite across multiple JDK versions

### Fixing Deserialization Issues

Look at:
- `BeanDeserializer` and `BeanDeserializerFactory` for POJO deserialization
- Standard deserializers in `deser.std` for JDK types
- `ValueInstantiator` for object construction issues
- `SettableBeanProperty` for property setting issues

### Fixing Serialization Issues

Look at:
- `BeanSerializer` and `BeanSerializerFactory` for POJO serialization
- Standard serializers in `ser.std` for JDK types
- `BeanPropertyWriter` for property writing issues

### Type Resolution

Jackson's type system handles Java generics:
- Use `TypeFactory` to create `JavaType` instances
- `JavaType` preserves full generic type information
- Type resolution happens during introspection and (de)serializer creation

## Important Constraints

### No Additional Dependencies

Core components (annotations, streaming, databind) cannot add dependencies beyond:
- JDK itself (Java 8 for version 2.13+)
- Other Jackson core components

Extensions must be built as separate modules.

### Thread Safety

- `ObjectMapper` is thread-safe after initial configuration
- `ObjectReader` and `ObjectWriter` are fully immutable and thread-safe
- Serializers and deserializers must be thread-safe (they are cached and reused)
- Context classes (`SerializerProvider`, `DeserializationContext`) are NOT thread-safe.
  Note: in 2.x the serialization-side context is `SerializerProvider`; it is renamed to
  `SerializationContext` only in 3.x.

### Android Compatibility

As of 2.14+, maintain compatibility with Android SDK 26+. Verify with:
```bash
./mvnw animal-sniffer:check
```

## CI and Release

- **CI**: GitHub Actions (`.github/workflows/main.yml`) builds on Java 8, 17, 21 and 25
  on `ubuntu-24.04`; Java 8 additionally on `windows-latest`. The Java 8 Ubuntu job is
  the release build. Also: CodeQL, CIFuzz, and downstream dependent builds.
- **Target Branch for PRs**: the oldest branch the change applies to — see
  [Branches and Merge-Forward](#branches-and-merge-forward). Set the base explicitly:
  the repository default is `3.x`, which is wrong for a 2.x change.
- **PR Branch Naming**: `tatu-claude/<target-branch>/<issue-number>-<short-slug>`,
  e.g. `tatu-claude/2.21/6085-add-claude-md`. Omit the issue number if there is no issue.
- **Release Notes**: a user-visible change needs two entries, both added on the branch
  the fix lands on:
  - `release-notes/VERSION-2.x`, under the pending version:
    `#<issue>: <title>` followed by indented `(reported by @x)` / `(fix by @y)` lines.
  - `release-notes/CREDITS-2.x`, appended at the end:
    `Name (@handle)`, then ` * Reported[, fixed] #<issue>: <title>`, then `  [<version>]`.
- **Release Process**: coordinated across Jackson components via the `jackson-base` parent POM.
