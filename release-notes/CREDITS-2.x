Here are people who have contributed to the development of Jackson JSON processor
databind core component, version 2.x
(version numbers in brackets indicate release in which the problem was fixed)

(note: for older credits, check out release notes for 1.x versions)

Author: Tatu Saloranta, tatu.saloranta@iki.fi

Co-Authors (with only partial listings below):

* Joo Hyuk Kim (@JooHyukKim)
* PJ Fanning (@pjfanning)
* Sim Yih Tsern (@yihtsern)
* wrongwrong (@k163377)

----------------------------------------------------------------------------

Pascal Gélinas:
  * Contributed fixes to 'MappingIterator' handling (Pull#58 and Pull#59)
   (2.1.0)
  * Reported #220: ContainerNode missing 'createNumber(BigInteger)'
   (2.2.2)

Joern Huxhorn: (huxi@github)
  * Suggested [JACKSON-636]: Add 'SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS' to allow
    forced sorting of Maps during serialization
   (2.0.0)
  * Reported #479: NPE on trying to deserialize a `String[]` that contains null
   (2.4.1)
  * Reported #1411: MapSerializer._orderEntries should check for null keys
   (2.7.9)

James Roper:
 * Requested [JACKSON-732]: Allow 'AnnotationIntrospector.findContentDeserializer()'
    (and similar) to return instance, not just Class<?> for instance
  (2.0.0)
 * Suggested [JACKSON-800]: Adding a method for letting modules register
    DeserializationProblemHandlers
  (2.0.0)

Casey Lucas:
 * Reported [JACKSON-798]: Problem with external type id, creators
  (2.0.0)

Tammo van Lessen:
 * Reported [JACKSON-811]: Problems with @JsonIdentityInfo, abstract types
  (2.0.0)
 * Reported [JACKSON-814]: Parsing RFC822/RFC1123 dates failes on non-US locales
  (2.0.0)

Raymond Myers:
 * Suggested [JACKSON-810]: Deserialization Feature: Allow unknown Enum values via
    'DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL'
  (2.0.0)

Ryan Gardner:
 * Contributed #5 -- Add support for maps with java.util.Locale keys
    to the set of StdKeyDeserializers
  (2.0.1)

Razvan Dragut:
 * Suggested [JACKSON-850]: Allow use of zero-arg factory methods as "default creator"
  (2.1.0)

Duncan Atkinson:
 * Reported [JACKSON-851]: State corruption with ObjectWriter, DefaultPrettyPrinter
  (2.1.0)

Mark Wolfe:
 * Suggested #45: Add `@JsonNaming()` for per-class naming strategy overrides
  (2.1.0)

Dmitry Katsubo:
 * Contributed patch for #65: Add getters to `ObjectMapper`, DeserializationContext,
   DeserializationFactory.
  (2.1.0)

Francis Galiegue:
 * Reported #93 (and suggested fix): bug in `ObjectMapper.setAll(...)'
  implementation
  (2.1.1)
 * Reported #433: `ObjectMapper`'s `.valueToTree()` wraps `JsonSerializable` objects
  into a POJONode
  (2.3.3)
 * Contributed #434: Ensure that DecimalNodes with mathematically equal values are equal
  (2.4.0)

kelaneren@github:
 * Reported #157, contributed unit test: NPE when registering same module twice.
  (2.1.4)

Eric Tschetter (cheddar@github):
  * Reported issues #166, #167, #170 (regressions from 1.9.x to 2.x)
   (2.1.4)

Thierry D (thierryd@github)
  * Reported #214: Problem with LICENSE, NOTICE, Android packaging
   (2.2.2)

Luke G-H (lukegh@github)
  * Reported #223: Duplicated nulls with @JsonFormat(shape=Shape.ARRAY)
   (2.2.2)

Karl Moore (karldmoore@github)
  * Reported #217: JsonProcessingExceptions not all wrapped as expected
   (2.2.2)

David Phillips:
  * Requested #308: Improve serialization and deserialization speed of `java.util.UUID`
   (2.3.0)

Seth Pellegrino (jivesoft):
  * Contributed #317: Fix `JsonNode` support for nulls bound to	`ObjectNode`, `ArrayNode`
   (2.3.0)

Florian Schoppmann (fschopp@github)
  * Reported #357: StackOverflowError with contentConverter that returns array type
   (2.7.0)
  * Reported #358: `IterableSerializer` ignoring	annotated content serializer
   (2.3.1)
  * Reported #359: Converted object not using explicitly annotated serializer
   (2.4.0)

Martin Traverso:
  * Reported #406: Cannot use external type id + @JsonTypeIdResolver
   (2.3.2)

Matthew Morrissette:
  * Contributed #381: Allow inlining/unwrapping of value from single-component JSON array
   (2.4.0)

Will Palmeri: (wpalmeri@github)
  * Contributed #407: Make array and Collection serializers use configured value null handler
   (2.4.0)

Cemalettin Koc: (cemo@github)
  * Reported #353: Problems with polymorphic types, `JsonNode` (related to #88)
   (2.4.0)

Ben Fagin: (UnquietCode@github)
  * Suggested #442: Make `@JsonUnwrapped` indicate property inclusion
   (2.4.0)
  * Contributed #81/#455: Allow use of @JsonUnwrapped with typed (@JsonTypeInfo) classes,
    provided that (new) feature `SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS`
    is disabled
   (2.4.0)

Chris Cleveland:
  * Suggested #463: Add 'JsonNode.asText(String defaultValue)`
   (2.4.0)

Benson Margulies:
  * Reported #467: Unwanted POJO's embedded in tree via serialization to tree
   (2.4.0)
  * Reported #562: Allow `@JsonAnySetter` to flow through Creators
   (2.18.0)
  * Reported #601: ClassCastException for a custom serializer for enum key in `EnumMap`
   (2.4.4)
  * Contributed 944: Failure to use custom deserializer for key deserializer
   (2.6.3)
  * Reported #1120: String value omitted from weirdStringException
   (2.6.6)
  * Reported, fixed #1235: `java.nio.file.Path` support incomplete
   (2.8.0)
  * Reported #1270: Generic type returned from type id resolver seems to be ignored
   (2.8.0)

Steve Sanbeg: (sanbeg@github)
  * Contributed #482: Make date parsing error behavior consistent with JDK
   (2.4.1)

Ian Barfield: (tea-dragon@github)
  * Reported #580: delegate deserializers choke on a (single) abstract/polymorphic parameter
   (2.4.4)
  * Reported #844: Using JsonCreator still causes invalid path references in JsonMappingException
   (2.5.5)

Eugene Lukash
  * Reported #592: Wrong `TokenBuffer` delegate deserialization using `@JsonCreator`
   (2.4.4)

Fernando Otero (zeitos@github)
  * Contributed fix for #610: Problem with forward reference in hierarchies
   (2.4.4)

Lovro Pandžić (lpandzic@github)
  * Reported #421: @JsonCreator not used in case of multiple creators with parameter names
   (2.5.0)
  * Requested #1498: Allow handling of single-arg constructor as property based by default
   (2.12.0)

Adam Stroud (adstro@github)
  * Contributed	#576: Add fluent API for adding mixins
   (2.5.0)

David Fleeman (fleebytes@github)
  * Contributed #528 implementation: Add support for `JsonType.As.EXISTING_PROPERTY`
   (2.5.0)

Aurélien Leboulanger (herau@github)
  * Contributed improvement for #597: Improve error messaging for cases	where JSON Creator
    returns null (which is illegal)
   (2.5.0)

Michael Spiegel (mspiegel@githib)
  * Contributed #636: `ClassNotFoundException` for classes not (yet) needed during serialization
   (2.5.0)

Michael Ressler (mressler@github)
  * Contributed #566: Add support for case-insensitive deserialization
   (`MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES`)
   (2.5.0)

Konstantin Labun (kulabun@github)
  * Reported #647: Deserialization fails when @JsonUnwrapped property contains an object with same property name
   (2.5.0)

Christopher Smith (chrylis@github)
  * Reported #594: `@JsonValue` on enum not used when enum value is a Map key
   (2.5.0)

Alexandre Santana Campelo (alexqi200@github):
  * Contributed #671: Adding `java.util.Currency` deserialization support for maps
   (2.5.1)

Zoltan Farkas (zolyfarkas@github)
  * Reported #674: Spring CGLIB proxies not handled as intended
   (2.5.1)

Ludevik@github:
  * Reported #682: Class<?>-valued Map keys not serialized properly
   (2.5.1)

Antibrumm@github:
  * Reported #691: Jackson 2.5.0. NullSerializer for MapProperty failing
   (2.5.2)
  * Reported #984: JsonStreamContexts are not build the same way for write.. and convert methods
   (2.6.4)

Shumpei Akai (flexfrank@github)
  * Reported #703: Multiple calls to ObjectMapper#canSerialize(Object.class) returns different values
   (2.5.2)

Francisco A. Lozano (flozano@github)
  * Contributed fix for #703 (see above)
   (2.5.2)

Dylan Scott (dylanscott@github)
  * Reported #738: #738: @JsonTypeInfo non-deterministically ignored in 2.5.1 (concurrency
    issue)
   (2.5.2)

Alain Gilbert (agilbert314@github)
  * Reporter, contributed #766: Fix Infinite recursion (StackOverflowError) when
    serializing a SOAP object
   (2.5.3)

Alexey Gavrilov (Alexey1Gavrilov@github)
  * Reported, contributed fix for #761: Builder deserializer: in-compatible type exception
    when return type is super type
   (2.5.3)

Dmitry Spikhalskiy (Spikhalskiy@github)
  * Reported #731, suggested the way to fix it: XmlAdapter result marshaling error in
    case of ValueType=Object
   (2.5.3)
  * Reported #1456: `TypeFactory` type resolution broken in 2.7 for generic types
   when using `constructType` with context
   (2.7.9 / 2.8.6)

John Meyer (jpmeyer@github)
  * Reported, contributed fix for #745: EnumDeserializer.deserializerForCreator() fails
    when used to deserialize a Map key
   (2.5.3)

Andrew Duckett (andrewduckett@github)
  * Reported #771: Annotation bundles ignored when added to Mixin
   (2.5.4)

Charles Allen:
  * Contributed #785: Add handlings for classes which are available in
    `Thread.currentThread().getContextClassLoader()`
   (2.5.4)

Andrew Goodale (newyankeecodeshop@github)
  * Contributed #816: Allow date-only ISO strings to have no time zone
   (2.5.4)

Kamil Benedykciński (Kamil-Benedykcinski@github)
  * Contributed #801: Using `@JsonCreator` cause generating invalid path reference
   in `JsonMappingException`
   (2.5.4)

Chi Kim (chikim79@github)
  * Reported #878: serializeWithType on BeanSerializer does not setCurrentValue
   (2.5.5 / 2.6.1)

Charles Allen (drcrallen@github):
  * Reported #696: Copy constructor does not preserve `_injectableValues`
   (2.6.0)

Chris Pimlott (pimlottc@github):
  * Suggested #348: ObjectMapper.valueToTree does not work with @JsonRawValue
   (2.6.0)

Laird Nelson (ljnelson@github)
  * Suggested #688: Provide a means for an ObjectMapper to discover mixin annotation
    classes on demand
   (2.6.0)
  * Reported #1088: NPE possibility in SimpleMixinResolver
   (2.6.6)

Derk Norton (derknorton@github)
  * Suggested #689: Add `ObjectMapper.setDefaultPrettyPrinter(PrettyPrinter)`
   (2.6.0)

Michal Letynski (mletynski@github)
  * Suggested #296: Serialization of transient fields with public getters (add
    MapperFeature.PROPAGATE_TRANSIENT_MARKER)
   (2.6.0)

Jeff Schnitzer (stickfigure@github)
  * Suggested #504: Add `DeserializationFeature.USE_LONG_FOR_INTS`
   (2.6.0)
  * Requested #4533: Add `MapperFeature.REQUIRE_HANDLERS_FOR_JAVA8_TIMES` to disable
    the "Java 8 date/time XYZ not supported by default" error
   (2.19.0)

Jerry Yang (islanderman@github)
  * Contributed #820: Add new method for `ObjectReader`, to bind from JSON Pointer position
   (2.6.0)

Lars Pfannenschmidt (larsp@github)
  * Contributed #826: Replaced synchronized HashMap with ConcurrentHashMap in
   TypeDeserializerBase._findDeserializer
   (2.6.0)

Stephen A. Goss (thezerobit@github)
  * Contributed #828: Respect DeserializationFeatures.WRAP_EXCEPTIONS in CollectionDeserializer
   (2.6.0)

Andy Wilkinson (wilkinsona@github)
  * Reported #889: Configuring an ObjectMapper's DateFormat changes time zone
   (2.6.1)

lufe66@github:
  * Reported 894: When using withFactory on ObjectMapper, the created Factory has a TypeParser
    which still has the original Factory
   (2.6.2)

Daniel Walker (dsw2127@github)
  * Reported, contributed fix for #913: `ObjectMapper.copy()` does not preserve
   `MappingJsonFactory` features
   (2.6.2)

Sadayuki Furuhashi (frsyuki@github)
  * Reported #941: Deserialization from "{}" to ObjectNode field causes
    "out of END_OBJECT token" error
   (2.6.3)
  * Reported #2077: `JsonTypeInfo` with a subtype having `JsonFormat.Shape.ARRAY`
    and no fields generates `{}` not `[]`
   (2.10.0)

David Haraburda (dharaburda@github)
  * Contributed #918: Add `MapperFeature.ALLOW_EXPLICIT_PROPERTY_RENAMING`
   (2.7.0)

Sergio Mira (Sergio-Mira@github)
  * Contributed #940: Add missing `hashCode()` implementations for `JsonNode` types that did not have them
   (2.6.3)

Andreas Pieber (anpieber@github)
  * Reported #939: Regression: DateConversionError in 2.6.x	
   (2.6.3)

Jesse Wilson (swankjesse@github)
  * Contributed #948: Support leap seconds, any number of millisecond digits for ISO-8601 Dates.
   (2.6.3)
  * Contributed #949: Report the offending substring when number parsing fails
   (2.6.3)

Warren Bloomer (stormboy@github)
  * Reported #942: Handle null type id for polymorphic values that use external type id
   (2.6.3)

Ievgen Pianov (pyanoveugen@github)
  * Reported #989: Deserialization from "{}" to java.lang.Object causes "out of END_OBJECT token" error
   (2.6.3)

Jayson Minard (apatrida@github)
  * Reported #1005: Synthetic constructors confusing Jackson data binding
   (2.6.4)
  * Reported #1438: `ACCEPT_CASE_INSENSITIVE_PROPERTIES` is not respected for creator properties
   (2.8.5)

David Bakin (david-bakin@github)
* Reported #1013: `@JsonUnwrapped` is not treated as assuming `@JsonProperty("")`
   (2.6.4)
  * Suggested #1011: Change ObjectWriter::withAttributes() to take a Map with some kind of wildcard types
   (2.7.0)
  * Reported #962: `@JsonInject` fails on trying to find deserializer even if inject-only
   (2.11.0)

Dmitry Romantsov (DmRomantsov@github)
  * Reported #1036: Problem with case-insensitive deserialization
   (2.6.4)

Daniel Norberg (danielnorberg@github)
  * Contributed #1099: Fix custom comparator container node traversal
   (2.6.6)

Miles Kaufmann (milesk-amzn@github)
  * Reported #432: `StdValueInstantiator` unwraps exceptions, losing context
   (2.7.0)

Thomas Mortagne (tmortagne@github)
  * Suggested #857: Add support for java.beans.Transient
   (2.7.0)

Jonas Konrad (yawkat@github)
  * Suggested #905: Add support for `@ConstructorProperties`
   (2.7.0)
  * Contributed #3417: Allow (de)serializing records using Bean(De)SerializerModifier
    even when reflection is unavailable
   (2.14.0)
  * Contributed fix for #3655: `Enum` values can not be read from single-element array even
    with `DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS`
   (2.14.1)
  * Contributed fix for #3655: `ObjectMapper` default heap consumption increased significantly
    from 2.13.x to 2.14.0
   (2.14.1)
  * Contributed fix for #4848: Avoid type pollution in `StringCollectionDeserializer`
   (2.18.3)
  * Fixed #5729: (regression due to #5429) ISO-8601 change prevents parsing
    negative timestamps (dates before 1970)
   (2.21.2)

Jirka Kremser (Jiri-Kremser@github)
  * Suggested #924: SequenceWriter.writeAll() could accept Iterable
   (2.7.0)

Daniel Mischler (danielmischler@github)
  * Requested #963: Add PropertyNameStrategy `KEBAB_CASE`
   (2.7.0)

Shumpei Akai (flexfrank@github)
  * Reported #978: ObjectMapper#canSerialize(Object.class) returns false even though
   FAIL_ON_EMPTY_BEANS is disabled
   (2.7.0)

Hugo Wood (hgwood@github)
  * Contributed #1010: Support for array delegator
   (2.7.0)

Julian Hyde (julianhyde@github)
  * Reported #1083: Field in base class is not recognized, when using `@JsonType.defaultImpl`
   (2.7.1)

Thibault Kruse (tkruse@github)
  * Reported #1102: Handling of deprecated `SimpleType.construct()` too minimalistic
   (2.7.1)

Aleks Seovic (aseovic@github)
  * Reported #1109: @JsonFormat is ignored by the DateSerializer unless either a custom pattern
    or a timezone are specified
   (2.7.1)

Timur Shakurov (saladinkzn@github)
  * Reported #1134: Jackson 2.7 doesn't work with jdk6 due to use of `Collections.emptyIterator()`
   (2.7.2)

Jiri Mikulasek (pirkogdc@github)
  * Reported #1124: JsonAnyGetter ignores JsonSerialize(contentUsing=...)
   (2.7.2)

Xavi Torrens (xavitorrens@github)
  * Reported #1150: Problem with Object id handling, explicit `null` token
   (2.7.3)

Yoann Rodière (fenrhil@github)
  * Reported #1154: @JsonFormat.pattern on dates is now ignored if shape is not
    explicitely provided
   (2.7.3)

Mark Woon (markwoon@github)
  * Reported #1178: `@JsonSerialize(contentAs=superType)` behavior disallowed in 2.7
   (2.7.4)
  * Reported #1231: `@JsonSerialize(as=superType)` behavior disallowed in 2.7.4
   (2.7.5)
  * Suggested #507: Support for default `@JsonView` for a class
   (2.9.0)

Tom Mack (tommack@github)
  * Reported #1208: treeToValue doesn't handle POJONodes that contain exactly
    the requested value type
   (2.7.4)

William Headrick (headw01@github)
   * Reported#1223: `BasicClassIntrospector.forSerialization(...).findProperties` should
    respect MapperFeature.AUTO_DETECT_GETTERS/SETTERS?
   (2.7.5)

Nick Babcock (nickbabcock)
  * Reported #1225: `JsonMappingException` should override getProcessor()
   (2.7.5)
  * Suggested #1356: Differentiate between input and code exceptions on deserialization
   (2.9.0)

Andrew Joseph (apjoseph@github)
  * Reported #1248: `Annotated` returns raw type in place of Generic Type in 2.7.x
   (2.7.5)

Erich Schubert (kno10@github)
  * Reported #1260: `NullPointerException` in `JsonNodeDeserializer`, provided fix
   (2.7.5)

Brian Pontarelli (voidmain@github)
  * Reported #1301: Problem with `JavaType.toString()` for recursive (self-referential) types
   (2.7.6)

Max Drobotov (fizmax@github)
  * Reported, contributed fix for #1332: `ArrayIndexOutOfBoundException` for enum by index deser
   (2.7.7)

Stuart Douglas (stuartwdouglas@github)
  * Reported #1363: The static field ClassUtil.sCached can cause a class loader leak
   (2.7.8)

Josh Caplan (jecaplan@github)
  * Reported, suggested fix for #1368: Problem serializing `JsonMappingException` due to addition
    of non-ignored `processor` property (added in 2.7)
   (2.7.8)

Diego de Estrada (diegode@github)
  * Contributed fix for #1367: No Object Id found for an instance when using `@ConstructorProperties`
   (2.7.9)

Kevin Hogeland (khogeland@github)
  * Reported #1501: `ArrayIndexOutOfBoundsException` on non-static inner class constructor
   (2.7.9)

xiexq (xiexq@knownsec.com)
  * Reported #2389: Block one more gadget type (CVE-2019-14361)
   (2.7.9.6)

Artur Jonkisz (ajonkisz@github)
  * Reported #960: `@JsonCreator` not working on a factory with no arguments for ae enum type
   (2.8.0)

Mikhail Kokho (mkokho@github)
  * Contributed impl for #990: Allow failing on `null` values for creator (add
  `DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES`)
   (2.8.0)

Aleksandr Oksenenko (oleksandr-oksenenko@github)
  * Reported #999: External property is not deserialized
   (2.8.0)

Lokesh Kumar (LokeshN@github)
  * Contributed impl for #1082: Can not use static Creator factory methods for `Enum`s,
    with JsonCreator.Mode.PROPERTIES
   (2.8.0)
  * Reported #1217: `@JsonIgnoreProperties` on Pojo fields not working for deserialization
   (2.8.0)

Ross Goldberg
  * Reported #1165, provided fix for: `CoreXMLDeserializers` does not handle
    time-only `XMLGregorianCalendar`s
   (2.8.0)

Maarten Billemont (lhunath@github)
  * Suggested #1184: Allow overriding of `transient` with explicit inclusion with `@JsonProperty`
   (2.8.0)

Vladimir Kulev (lightoze@github)
  * Reported #1028: Ignore USE_BIG_DECIMAL_FOR_FLOATS for NaN/Infinity
   (2.8.0)

Ari Fogel (arifogel@github)
  * Reported #1261, contributed fix for: `@JsonIdentityInfo` deserialization fails with
    combination of forward references, `@JsonCreator`
   (2.8.0)

Andriy Plokhotnyuk (plokhotnyuk@github)
  * Requested #1277: Add caching of resolved generic types for `TypeFactory`
   (2.8.0)

Arek Gabiga (arekgabiga@github)
  * Reported #1297: Deserialization of generic type with Map.class
   (2.8.1)

Chris Jester-Young (cky@github)
  * Contributed #1335: Unconditionally call `TypeIdResolver.getDescForKnownTypeIds`
   (2.8.2)

Andrew Snare (asnare@github)
  * Reported #1315: Binding numeric values can BigDecimal lose precision
   (2.8.2)

Gili Tzabari (cowwoc@github)
  * Reported #1351: `@JsonInclude(NON_DEFAULT)` doesn't omit null fields
   (2.8.3)

Oleg Zhukov (OlegZhukov@github)
  * Reported #1384: `@JsonDeserialize(keyUsing = ...)` does not work correctly
   together with `DefaultTyping.NON_FINAL`
   (2.8.4)

Pavel Popov (tolkonepiu@github)
  * Contributed fix #1389: Problem with handling of multi-argument creator with Enums
   (2.8.4)

Josh Gruenberg (joshng@github)
  * Reported #1403: Reference-chain hints use incorrect class-name for inner classes
   (2.8.4)

Kevin Donnelly (kpdonn@github)
  * Reported #1432: Off by 1 bug in PropertyValueBuffer
   (2.8.5)

Nathanial Ofiesh (ofiesh@github)
  * Reported #1441: Failure with custom Enum key deserializer, polymorphic types
   (2.8.5)

Frédéric Camblor (fcamblor@github)
  * Reported #1451: Type parameter not passed by `ObjectWriter` if serializer pre-fetch disabled
   (2.8.6)

Stephan Schroevers (Stephan202@github)
  * Reported #1505: @JsonEnumDefaultValue should take precedence over FAIL_ON_NUMBERS_FOR_ENUMS
   (2.8.7)
  * Contributed fix for #2509: `AnnotatedMethod.getValue()/setValue()` doesn't have useful
    exception message
   (2.13.0)

Alex Panchenko (panchenko@github)
  * Reported #1543: JsonFormat.Shape.NUMBER_INT does not work when defined on enum type in 2.8
   (2.8.8)

Joshua Jones
  * Reported #1573, contributed fix: Missing properties when deserializing using a builder class
   with a non-default constructor and a mutator annotated with `@JsonUnwrapped`
   (2.8.8)

Ivo Studens (istudens@redhat.com)
  * Contributed #1585: Invoke ServiceLoader.load() inside of a privileged block
    when loading modules using `ObjectMapper.findModules()`
   (2.8.9)
  * Contributed fix for #2482: `JSONMappingException` `Location` column number
    is one line Behind the actual location
   (2.10.3)

Javy Luo (AnywnYu@github)
  * Reported #1595: `JsonIgnoreProperties.allowSetters` is not working in Jackson 2.8
   (2.8.9)

Marco Catania (catanm@github.com)
  * Contributed #1597: Escape JSONP breaking characters
   (2.8.9)

Andrew Joseph (apjoseph@github)
  * Reported #1629 `FromStringDeserializer` ignores registered `DeserializationProblemHandler`
    for `java.util.UUID`
   (2.8.9)

Joe Littlejohn (joelittlejohn@github)
  * Contributed #1642: Support `READ_UNKNOWN_ENUM_VALUES_AS_NULL` with `@JsonCreator`
   (2.8.9)

Slobodan Pejic (slobo-showbie@github)
  * Reported #1647, contributed fix: Missing properties from base class when recursive
    types are involved
   (2.8.9)

Bertrand Renuart (brenuart@github)
  * Reported #1648: `DateTimeSerializerBase` ignores configured date format when creating contextual
   (2.8.9)
  * Reported #1651: `StdDateFormat` fails to parse 'zulu' date when TimeZone other than UTC
   (2.8.9)
  * Suggested #1745: StdDateFormat: accept and truncate millis larger than 3 digits
   (2.9.1)
  * Contributed #1749: StdDateFormat: performance improvement of '_format(..)' method
   (2.9.1)
  * Contributed #1759: Reuse `Calendar` instance during parsing by `StdDateFormat`
   (2.9.1)

Kevin Gallardo (newkek@github)
  * Reported #1658: Infinite recursion when deserializing a class extending a Map,
    with a recursive value type
   (2.8.10)
  * Reported #1729: Integer bounds verification when calling `TokenBuffer.getIntValue()`
   (2.9.4)

Lukas Euler
  * Reported #1735: Missing type checks when using polymorphic type ids

Guixiong Wu (吴桂雄)
  * Reported #2032: Blacklist another serialization gadget (ibatis)
   (2.8.11.2)

svarzee@github
  * Reported #2109, suggested fix: Canonical string for reference type is built incorrectly
   (2.8.11.3 / 2.9.7)

Connor Kuhn (ckuhn@github)
  * Contributed #1341: FAIL_ON_MISSING_EXTERNAL_TYPE_ID_PROPERTY
   (2.9.0)

Jan Lolling (jlolling@github)
  * Contributed #1319: Add `ObjectNode.put(String, BigInteger)`
   (2.9.0)

Michael R Fairhurst (MichaelRFairhurst@github)
  * Reported #1035: `@JsonAnySetter` assumes key of `String`, does not consider declared type.
   (2.9.0)

Fabrizio Cucci (fabriziocucci@github)
  * Reported #1406: `ObjectMapper.readTree()` methods do not return `null` on end-of-input
   (2.9.0)

Emiliano Clariá (emilianogc@github)
  * Contributed #1434: Explicitly pass null on invoke calls with no arguments
   (2.9.0)

Ana Eliza Barbosa (AnaEliza@github)
  * Contributed #1520: Case insensitive enum deserialization feature.
   (2.9.0)

Lyor Goldstein (lgoldstein@github)
  * Reported #1544: `EnumMapDeserializer` assumes a pure `EnumMap` and does not support
    derived classes
   (2.9.0)

Harleen Sahni (harleensahni@github)
  * Reported #403: Make FAIL_ON_NULL_FOR_PRIMITIVES apply to primitive arrays and other
    types that wrap primitives
   (2.9.0)

Jared Jacobs (2is10@github)
  * Requested #1605: Allow serialization of `InetAddress` as simple numeric host address
   (2.9.0)

Patrick Gunia (pgunia@github)
  * Reported #1440: Wrong `JsonStreamContext` in `DeserializationProblemHandler` when reading
  `TokenBuffer` content
   (2.9.0)

Carsten Wickner (CarstenWickner@github)
  * Contributed #1522: Global `@JsonInclude(Include.NON_NULL)` for all properties with a specific type
   (2.9.0)

Chris Plummer (strmer15@github)
  * Reported #1637: `ObjectReader.at()` with `JsonPointer` stops after first collection
   (2.9.0)

Christian Basler (Dissem@github)
  * Reported #1688: Deserialization fails for `java.nio.file.Path` implementations when
    default typing enabled
   (2.9.0)

Tim Bartley (tbartley@github)
  * Reported, suggested fix for #1705: Non-generic interface method hides type resolution info
    from generic base class
   (2.9.1)

Luís Cleto (luiscleto@github)
  * Suggested 1768: Improve `TypeFactory.constructFromCanonical()` to work with
   `java.lang.reflect.Type.getTypeName()` format
   (2.9.2)

Vincent Demay (vdemay@github)
  * Reported #1793: `java.lang.NullPointerException` in `ObjectArraySerializer.acceptJsonFormatVisitor()`
    for array value with `@JsonValue`
   (2.9.2)

Peter Jurkovic (peterjurkovic@github)
  * Reported #1823: ClassNameIdResolver doesn't handle resolve Collections$SingletonMap,
    Collections$SingletonSet
   (2.9.3)

alinakovalenko@github:
  * Reported #1844: Map "deep" merge only adds new items, but not override existing values
   (2.9.3)

Pier-Luc Whissell (pwhissell@github):
  * Reported #1673: Serialising generic value classes via Reference Types (like Optional) fails
    to include type information
   (2.9.4)

Alexander Skvortcov (askvortcov@github)
  * Reported #1853: Deserialise from Object (using Creator methods) returns field name
    instead of value
   (2.9.4)

Joe Schafer (jschaf@github)
  * Reported #1906: Add string format specifier for error message in `PropertyValueBuffer`
   (2.9.4)
  * Reported #1907: Remove `getClass()` from `_valueType` argument for error reporting
   (2.9.4)

Deblock Thomas (deblockt@github)
  * Reported, contributed fix for #1912: `BeanDeserializerModifier.updateBuilder()` does not
    work to set custom  deserializer on a property (since 2.9.0)
   (2.9.5)
  * Reported, suggested fix for #2280: JsonMerge not work with constructor args
   (2.10.0)

lilei@venusgroup.com.cn:
  * Reported #1931: Two more `c3p0` gadgets to exploit default typing issue
   (2.9.5)

Aniruddha Maru (maroux@github)
  * Reported #1940: `Float` values with integer value beyond `int` lose precision if
    bound to `long`
   (2.9.5)

Timur Shakurov (saladinkzn@github)
  * Reported #1947: `MapperFeature.AUTO_DETECT_XXX` do not work if all disabled
   (2.9.5)

roeltje25@github
  * Reported #1978: Using @JsonUnwrapped annotation in builderdeserializer hangs in
    infinite loop
   (2.9.5)

Freddy Boucher (freddyboucher@github)
  * Reported #1990: MixIn `@JsonProperty` for `Object.hashCode()` is ignored
   (2.9.6)

Ondrej Zizka (OndraZizk@github)
  * Reported #1999: "Duplicate property" issue should mention which class it complains about
   (2.9.6)
  * Repoted #4145: NPE when transforming a tree to a model class object,
    at `ArrayNode.elements()`
   (2.16.0)

Jakub Skierbiszewski (jskierbi@github)
  * Reported, contributed fix for #2001: Deserialization issue with `@JsonIgnore` and
    `@JsonCreator` + `@JsonProperty` for same property name
   (2.9.6)

Carter Kozak (carterkozak@github)
  * Reported #2016: Delegating JsonCreator disregards JsonDeserialize info
   (2.9.6)
  * Contributed #2895: Improve static factory method generic type resolution logic
    (as well as better test coverage)
   (2.12.0)
  * Contributed #2928: `AnnotatedCreatorCollector` should avoid processing synthetic static
    (factory) methods
   (2.12.0)
  * Contributed #2931: Add errorprone static analysis profile to detect bugs at build time
   (2.12.0)
  * Contributed #2978: Fix failing `double` JsonCreators in jackson 2.12.0
   (2.12.1)
  * Contributed #3624: Legacy `ALLOW_COERCION_OF_SCALARS` interacts poorly with Integer to
   Float coercion
   (2.14.0)
  * Contributed #3876: `TypeFactory` cache performance degradation with
    `constructSpecializedType()`
   (2.15.0)
  * Contributed #4688: Should allow deserializing with no-arg `@JsonCreator(mode = DELEGATING)`
   (2.18.0)

Reinhard Prechtl (dnno@github)
  * Reported #2034: Serialization problem with type specialization of nested generic types
   (2.9.6)

Chetan Narsude (243826@github)
  * Reported #2038: JDK Serializing and using Deserialized `ObjectMapper` loses linkage
    back from `JsonParser.getCodec()`
   (2.9.6)

Petar Tahchiev (ptahchiev@github)
  * Reported #2060: `UnwrappingBeanPropertyWriter` incorrectly assumes the found
    serializer is of type `UnwrappingBeanSerializer`
   (2.9.6)

Brandon Krieger (bkrieger@github)
  * Reported #2064: Cannot set custom format for `SqlDateSerializer` globally
   (2.9.7)

Thibaut Robert (trobert@github)
  * Requested #2059: Remove `final` modifier for `TypeFactory`
   (2.10.0)

Christopher Smith (chrylis@github)
  * Suggested #2115: Support naive deserialization of `Serializable` values as "untyped",
    same as `java.lang.Object`		     
   (2.10.0)

Édouard Mercier (edouardmercier@github)
  * Requested #2116: Make NumberSerializers.Base public and its inherited classes not final
   (2.9.6)

Semyon Levin (remal@github)
  * Contributed #2120: `NioPathDeserializer` improvement
   (2.9.7)
  * Contributed #2133: Improve `DeserializationProblemHandler.handleUnexpectedToken()`
    to allow handling of Collection problems
   (2.10.0)

Pavel Nikitin (morj@github)
  * Requested #2181: Don't re-use dynamic serializers for property-updating copy constructors
   (2.9.8)

Thomas Krieger (ThomasKrieger@github)
  * Reported #1408: Call to `TypeVariable.getBounds()` without synchronization unsafe on
    some platforms
   (2.9.9)

René Kschamer (flawi@github)
  * Reported #2197: Illegal reflective access operation warning when using `java.lang.Void`
   as value type
   (2.9.8)

Joffrey Bion (joffrey-bion@github)
  * Reported #2265: Inconsistent handling of Collections$UnmodifiableList vs 
    Collections$UnmodifiableRandomAccessList
   (2.9.9)

Christoph Fiehe (cfiehe@github.com)
  * Contributed #2299: Fix for using jackson-databind in an OSGi environment under Android
   (2.9.9)

Cyril Martin (mcoolive@github.com)
  * Reported #2303: Deserialize null, when java type is "TypeRef of TypeRef of T",
    does not provide "Type(Type(null))"
   (2.9.9)

Daniil Barvitsky (dbarvitsky@github)
  * Reported #2324: `StringCollectionDeserializer` fails with custom collection
   (2.9.9)

Edgar Asatryan (nstdio@github)
  * Reported #2374: `ObjectMapper. getRegisteredModuleIds()` throws NPE if no modules registered
   (2.9.9.1)

Michael Simons (michael-simons@github)
  * Reported #2395: `NullPointerException` from `ResolvedRecursiveType` (regression due to
    fix for #2331)
   (2.9.9.3)

Joe Barnett (josephlbarnett@github)
  * Reported, contributed fix for #2404: FAIL_ON_MISSING_EXTERNAL_TYPE_ID_PROPERTY setting
    ignored when creator properties are buffered
   (2.9.10)
  * Reported, contributed fix for #3146: Merge findInjectableValues() results in
    AnnotationIntrospectorPair
   (2.12.4)

Kaki King (kingkk9279@g)
  * Reported #2449: Block one more gadget type (cve CVE-2019-14540)
   (2.9.10)

Jon Anderson (Jon901@github)
  * Reported #2544: java.lang.NoClassDefFoundError Thrown for compact profile1
   (2.9.10.2)

Zihui Ren (renzihui@github)
  * Suggested #2129: Add `SerializationFeature.WRITE_ENUM_KEYS_USING_INDEX`, separate from value setting
   (2.10.0)

Yiqiu Huang (huangyq23@github
  * Reported #2164: `FactoryBasedEnumDeserializer` does not respect
   `DeserializationFeature.WRAP_EXCEPTIONS`
   (2.10.0)
   
Alexander Saites (saites@github)
  * Reported #2189: `TreeTraversingParser` does not check int bounds
   (2.10.0)

Christoph Breitkopf (bokesan@github)
  * Reported #2217: Suboptimal memory allocation in `TextNode.getBinaryValue()`
   (2.10.0)

Pavel Chervakov (pacher@github)
  * Reported #2230: `WRITE_BIGDECIMAL_AS_PLAIN` is ignored if `@JsonFormat` is used
   (2.10.0)

Ben Anderson (andersonbd1@github)
  * Reported, suggested fix for #2309: READ_ENUMS_USING_TO_STRING doesn't support null values
   (2.10.0)

Manuel Hegner (manuel-hegner@github)
  * Suggested #2311: Unnecessary MultiView creation for property writers
   (2.10.0)

Chris Mercer (cmercer@github)
  * Reported #2331: `JsonMappingException` through nested getter with generic wildcard return type
   (2.10.0)

Robert Greig (rgreig@github)
  * Reported #2336: `MapDeserializer` can not merge `Map`s with polymorphic values
   (2.10.0)

Victor Noël (victornoel@github)
  * Reported #2338: Suboptimal return type for `JsonNode.withArray()`
   (2.10.0)
  * Reported #2339: Suboptimal return type for `ObjectNode.set()`
   (2.10.0)

David Harris (toadzky@github)
  * Reported #2378: `@JsonAlias` doesn't work with AutoValue
   (2.10.0)

Sam Smith (Oracle Security Researcher)
  * Suggested #2398: Replace recursion in `TokenBuffer.copyCurrentStructure()` with iteration

Vladimir Tsanev (tsachev@github)
  * Contributed #2415: Builder-based POJO deserializer should pass builder instance, not type,
    to `handleUnknownVanilla()` to fix earlier #822
   (2.10.0)

Marcos Passos (marcospassos@github(
  * Contributed #2432: Add support for module bundles
   (2.10.0)
  * Reported #2795: Cannot detect creator arguments of mixins for JDK types
   (2.11.3)
  * Reported #3220: (regression) Factory method generic type resolution does not use
    Class-bound type parameter
   (2.12.5)

David Becker (dsbecker@github)
  * Suggested #2433: Improve `NullNode.equals()`
   (2.10.0)

Hesham Massoud (heshamMassoud@github)
  * Reported, contributed fix for #2442: `ArrayNode.addAll()` adds raw `null` values
    which cause NPE on `deepCopy()`
   (2.10.0)

David Connelly (dconnelly@github)
  * Reported #2446: Java 11: Unable to load JDK7 types (annotations, java.nio.file.Path):
    no Java7 support added
   (2.10.0)

XakepSDK@github
  * Reported #2458: `Nulls` property metadata ignored for creators
   (2.10.0)
  * Contributed #2910: Make some java platform modules optional
   (2.12.0)

Wahey (KevynBct@github)
  * Reported #2466: Didn't find class "java.nio.file.Path" below Android api 26
   (2.10.0)

Martín Coll (colltoaction@github)
  * Contributed #2467: Accept `JsonTypeInfo.As.WRAPPER_ARRAY` with no second argument to
    deserialize as "null value"
   (2.10.0)

Andrey Kulikov (ankulikov@github)
  * Reported #2457: Extended enum values are not handled as enums when used as Map keys
   (2.10.1)

João Guerra (joca-bt@github)
 * Reported #2473: Array index missing in path of `JsonMappingException` for `Collection<String>`,
    with custom deserializer
  (2.10.1)
 * Reported #2567: Incorrect target type for arrays when providing nulls and nulls are disabled
  (2.10.2)
 * Reported #2635: JsonParser cannot getText() for input stream on MismatchedInputException
  (2.11.0)
 * Reported #2770: JsonParser from MismatchedInputException cannot getText() for
    floating-point value
  (2.11.1)
 * Reported #3227: Content `null` handling not working for root values
  (2.13.0)
 * Reported #3241: `constructorDetector` seems to invalidate `defaultSetterInfo`
   for nullability
  (2.18.0)
* Reported #3690: Incorrect target type for arrays when disabling coercion
  (2.15.0)
 * Reported #3924: Incorrect target type when disabling coercion, trying to deserialize
    String from Array/Object
  (2.16.0)
 * Reported, fixed #6077: `FAIL_ON_UNEXPECTED_VIEW_PROPERTIES` not being respected
   with constructor-backed properties (nor with Builders, `@JsonUnwrapped`,
   external type ids or `Shape.ARRAY`)
  [2.23.0]

Ryan Bohn (bohnman@github)
  * Reported #2475: `StringCollectionSerializer` calls `JsonGenerator.setCurrentValue(value)`,
    which messes up current value for sibling properties
  (2.10.1)

Johan Haleby (johanhaleby@github)
  * Reported #2513: BigDecimalAsStringSerializer in NumberSerializer throws IllegalStateException
    in 2.10
  (2.10.1)

Richard Wise (Woodz@github)
  * Reported #2519: Serializing `BigDecimal` values inside containers ignores shape override	
  (2.10.1)

Mark Schäfer (mark--@github)
  * Reported #2520: Sub-optimal exception message when failing to deserialize non-static inner classes
  (2.10.1)

Ruud Welling (WellingR@github)
  * Contributed fix for #2102: `FAIL_ON_NULL_FOR_PRIMITIVES` failure does not indicate
    field name in exception message
  (2.10.2)

Fabian Lange (CodingFabian@github)
  * Reported #2556: Contention in `TypeNameIdResolver.idFromClass()`
  (2.10.2)

Stefan Wendt (stewe@github)
  * Reported #2560: Check `WRAP_EXCEPTIONS` in `CollectionDeserializer.handleNonArray()`
  (2.10.2)

Greg Arakelian (arakelian@github)
  * Reported #2566: `MissingNode.toString()` returns `null` (4 character token) instead
    of empty string
  (2.10.2)

Kamal Aslam (aslamkam@github)
  * Reported #2482: `JSONMappingException` `Location` column number is one line
    Behind the actual location
  (2.10.3)

Tobias Preuss (johnjohndoe@github)
  * Reported #2599: NoClassDefFoundError at DeserializationContext.<init> on Android 4.1.2
    and Jackson 2.10.0
  (2.10.3)

Eduard Tudenhöfner (nastra@github)
 * Reported #2602, contributed fix for: ByteBufferSerializer produces unexpected results with
   a duplicated ByteBuffer and a position > 0
  (2.10.3)

Alexander Shilov (ashlanderr@github)
 * Reported, suggested fix for #2610: `EXTERNAL_PROPERTY` doesn't work with `@JsonIgnoreProperties`
  (2.10.3)

Endre Stølsvik (stolsvik@github)
 * Reported #2679: `ObjectMapper.readValue("123", Void.TYPE)` throws "should never occur"
  (2.10.4)
 * Reported #3906: Regression: 2.15.0 breaks deserialization for records when
   `mapper.setVisibility(PropertyAccessor.ALL, Visibility.NONE)`
  (2.16.0)

Denis Kostousov (kostousov-ds@github)
 * Reported #2787 (partial fix): NPE after add mixin for enum
  (2.10.5)

Máté Rédecsi (rmatesz@github)
  * Reported #953: i-I case convertion problem in Turkish locale with case-insensitive deserialization
  (2.11.0)

Ville Koskela (vjkoskela@github)
  * Contributed #2487: BeanDeserializerBuilder Protected Factory Method for Extension
  (2.11.0)
  * Reported #2486: Builder Deserialization with JsonCreator Value vs Array
  (2.11.1)
  * Contributed fix for #792: Deserialization Not Working Right with Generic Types and Builders
  (2.12.0)

Fitz (Joongsoo.Park) (joongsoo@github)
  * Contributed #2511: Add `SerializationFeature.WRITE_SELF_REFERENCES_AS_NULL`
  (2.11.0)

Antonio Petrelli (apetrelli@github)
  * Reported #2049: TreeTraversingParser and UTF8StreamJsonParser create contexts differently
  (2.11.0)

Robert Diebels (RobertDiebels@github)
  * Contributed #2352: Support use of `@JsonAlias` for enum values
  (2.11.0)

Joseph Koshakow (jkosh44@github)
  * Contributed fix for #2515: `ObjectMapper.registerSubtypes(NamedType...)` doesn't allow registering
    the same POJO for two different type ids
  (2.11.0)

Haowei Wen (yushijinhun@github)
  * Reported #2565: Java 8 `Optional` not working with `@JsonUnwrapped` on unwrappable type
  (2.11.0)

Bartosz Baranowski (baranowb@github)
  * Reported #2589: `DOMDeserializer`: setExpandEntityReferences(false) may not prevent
   external entity expansion in all cases
  (2.11.0)

Oleksii Khomchenko (gagoman@github)
  * Reported, contributed fix for #2592: `ObjectMapper.setSerializationInclusion()` is
   ignored for `JsonAnyGetter`
  (2.11.0)

Oleksandr Poslavskyi (alevskyi@github)
  * Contributed fix for #1983: Polymorphic deserialization should handle case-insensitive Type Id
    property name if `MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES` is enabled
  (2.11.0)

Simone D'Avico (simonedavico@github)
  * Reported #2632: Failure to resolve generic type parameters on serialization
  (2.11.0)
 
Robin Roos (robinroos@github)
  * Contributed #2636: ObjectReader readValue lacks Class<T> argument
  (2.11.0)

Michael Cramer (BigMichi1@github)
  * Reported #2725: JsonCreator on static method in Enum and Enum used as key in map
   fails randomly
  (2.11.1)
 
Frank Schmager (fschmager@github)
  * Reported #2757: "Conflicting setter definitions for property" exception for `Map`
   subtype during deserialization
  (2.11.1)

Johannes Kuhn (DasBrain@github)
  * Reported #2758: Fail to deserialize local Records
  (2.11.1)
  * Reported #2760: Jackson doesn't respect `CAN_OVERRIDE_ACCESS_MODIFIERS=false` for
    deserializer properties
  (2.11.1)

Oleg Chtchoukine (oshatrk@github)
  * Reported #2759: Rearranging of props when property-based generator is in use leads
    to incorrect output
  (2.11.1)

Lavender Shannon (retrodaredevil@github)
  * Reported, contributed fix for #2785: Polymorphic subtypes not registering on copied
    ObjectMapper (2.11.1)
  (2.11.2)
  * Requested #3072: Allow specifying `@JacksonInject` does not fail when there's no
    corresponding value
  (2.20.0)

Daniel Hrabovcak (TheSpiritXIII@github)
  * Reported #2796: `TypeFactory.constructType()` does not take `TypeBindings` correctly
  (2.11.2)
  * Reported #2900: Jackson does not support deserializing new Java 9 unmodifiable collections
  (2.13.0)

Lari Hotari (lhotari@github)
  * Reported #2821: Json serialization fails or a specific case that contains generics and
   static methods with generic parameters (2.11.1 -> 2.11.2 regression)
  (2.11.3)

Nils Christian Ehmke (nils-christian@github)
  * Reported #2822: Using JsonValue and JsonFormat on one field does not work as expected
  (2.11.3)

Daniel Wu (DanielYWoo@github)
  * Reported #2840: `ObjectMapper.activateDefaultTypingAsProperty()` is not using
  (2.11.3)

Łukasz Walkiewicz (lukasz-walkiewicz@github)
  * Reported #2894: Fix type resolution for static methods (regression in 2.11.3)
  (2.11.4)

Lucian H (symposion@github)
  * Reported, suggested fix for #2944: `@JsonCreator` on constructor not compatible
    with `@JsonIdentityInfo`, `PropertyGenerator`
  (2.11.4)

Gian Merlino (gianm@github)
  * Reported #3022: Property ignorals cause `BeanDeserializer `to forget how to read
   from arrays (not copying `_arrayDelegateDeserializer`)
  (2.11.5 / 2.12.2)

Marc Carter (drekbour@github)
  * Contributed #43 implementation: Add option to resolve type from multiple existing properties,
   `@JsonTypeInfo(use=DEDUCTION)`
  (2.12.0)
  * Contributed #3055: Polymorphic subtype deduction ignores `defaultImpl` attribute
  (2.12.2)
  * Contributed #3139: Deserialization of "empty" subtype with DEDUCTION failed

Mike Gilbode (gilbode@github)
  * Reported #792: Deserialization Not Working Right with Generic Types and Builders
  (2.12.0)

Baptiste Pernet (sp4ce@github)
  * Contributed #1296 implementation: Add `@JsonIncludeProperties(propertyNames)` (reverse
    of `@JsonIgnoreProperties`)
  (2.12.0)

Dominik Krebhan (dominikrebhan@github)
  * Contributed #1458: `@JsonAnyGetter` should be allowed on a field
  (2.12.0)
 
Patrick Jungermann (pjungermann@github)
  * Requested #1852: Allow case insensitive deserialization of String value into
  `boolean`/`Boolean` (esp for Excel)
  (2.12.0)
 
Nate Bauernfeind (nbauernfeind@github)
  * Reported #2091: `ReferenceType` does not expose valid containedType
  (2.12.0)

Xiang Zhang (zhangyangyu@github)
  * Reported #2118: `JsonProperty.Access.READ_ONLY` does not work with "getter-as-setter"
    Collections
  (2.12.0)

David Nelson (eatdrinksleepcode@github)
  * Requested #2215: Support `BigInteger` and `BigDecimal` creators in `StdValueInstantiator`
  (2.12.0)

Tiago Martins (upsidedownsmile@github)
  * Contributed #2215: Support `BigInteger` and `BigDecimal` creators in `StdValueInstantiator`
  (2.12.0)

Yona Appletree (Yona-Appletree@github)
  * Reported #2283: `JsonProperty.Access.READ_ONLY` fails with collections when a
    property name is specified
  (2.12.0)

Youri Bonnaffé (youribonnaffe@github)
  * Contributed #2709: Support for JDK 14 record types
  (2.12.0)

David Bidorff (bidorffOL@github)
  * Reported, contributed fix for #2719: `FAIL_ON_IGNORED_PROPERTIES` does not throw
    on `READONLY` properties with an explicit name
  (2.12.0)

Jendrik Johannes (jjohannes@github)
  * Contributed #2726: Add Gradle Module Metadata for version alignment with Gradle 6
  (2.12.0)

Swayam Raina (swayamraina@github)
  * Contributed #2761: Support multiple names in `JsonSubType.Type`
  (2.12.0)

Oguzhan Unlu (oguzhanunlu@github)
  * Requested #2855: Add `JsonNode.canConvertToExactIntegral()` to indicate whether
    floating-point/BigDecimal values could be converted to integers losslessly
  (2.12.0)

Siavash Soleymani (siavashsoleymani@github)
  * Contributed implementation for #2855: Add `JsonNode.canConvertToExactIntegral()` to
    indicate whether floating-point/BigDecimal values could be converted to integers losslessly
  (2.12.0)

Kevin Binswanger (Anusien@github)
  * Contributed implementation for #2871: Add `@JsonKey` annotation (similar to `@JsonValue`)
    for customizable serialization of Map keys
  (2.12.0)

Ilya Golovin (ilgo0413@github)
  * Contributed #2873: `MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS` should work for enum as keys
  (2.12.0)

Sergiy Yevtushenko (siy@github)
  * Contributed #2879: Add support for disabling special handling of "Creator properties" wrt
    alphabetic property ordering
  (2.12.0)

M Rizky Satrio (rsatrio@github)
  * Contributed #2925: Add support for `java.sql.Blob`
   (2.12.0)

Halil İbrahim Şener (hisener@github)
  * Reported #2962: Auto-detection of constructor-based creator method skipped if there is
   an annotated factory-based creator method (regression from 2.11)
   (2.12.1)
  * Reported #3143: String-based `Map` key deserializer is not deterministic when there is no
   single arg constructor
   (2.13.0)

Faron Dutton (fdutton@github)
  * Contributed fix for #2990: Breaking API change in `BasicClassIntrospector` (2.12.0)
   (2.12.1)

SunYiJun (xiaosunzhu@github)
  * Reported, suggested fix for #2979: Conflicting in POJOPropertiesCollector when
    having namingStrategy
   (2.12.1)

Vassil Dichev (vdichev@github)
  * Reported #754: EXTERNAL_PROPERTY does not work well with `@JsonCreator` and
    `FAIL_ON_UNKNOWN_PROPERTIES`
   (2.12.2)

Miguel G (Migwel@github)
  * Reported, contributed fix for #3025: UntypedObjectDeserializer` mixes multiple unwrapped
    collections (related to #2733)
   (2.12.2)

Jelle Voost (jellevoost@github)
  * Reported #3038: Two cases of incorrect error reporting about DeserializationFeature
   (2.12.2)

JoeWoo (xJoeWoo@github)
  * Reported #3139: Deserialization of "empty" subtype with DEDUCTION failed
   (2.12.4)

Asaf Romano (asaf-romano@github)
  * Reported #3080: configOverrides(boolean.class) silently ignored, whereas .configOverride(Boolean.class)
    works for both primitives and boxed boolean values
   (2.13.0)

David Hoffman (dhofftgt@github)
  * Contributed #3082: Dont track unknown props in buffer if `ignoreAllUnknown` is true
   (2.13.0)

Eric Sirianni (sirianni@github)
  * Reported #3122: Deep merge for `JsonNode` using `ObjectReader.readTree()`
   (2.13.0)

Tarekk Mohamed Abdalla (TarekkMA@github)
  * Contributed #3154: Add ArrayNode#set(int index, primitive_type value)
   (2.13.0)

Aritz Bastida (aritzbastida@github)
  * Reported #3160: JsonStreamContext "currentValue" wrongly references to @JsonTypeInfo
   annotated object
   (2.13.0)

Morten Andersen-Gott (magott@github)
  * Contributed #3174: DOM `Node` serialization omits the default namespace declaration
   (2.13.0)

Klaas Dellschaft (klaasdellschaft@github)
  * Contributed #3177: Support `suppressed` property when deserializing `Throwable`
   (2.13.0)
  * Contributed #3187: `AnnotatedMember.equals()` does not work reliably
   (2.13.0)

Nick Benoit (nick-benoit14@github)
  * Proposed #3193: Add `MapperFeature.APPLY_DEFAULT_VALUES`, initially for Scala module
   (2.13.0)

Xinzhe Yang (xinzheyang@github)
  * Reported #3217: `XMLGregorianCalendar` doesn't work with default typing
   (2.13.0)

Kenneth Jorgensen (kennethjor@github)
  * Requested #3238: Add PropertyNamingStrategies.UpperSnakeCaseStrategy
    (and UPPER_SNAKE_CASE constant)
   (2.13.0)

Tanvesh Takawale (TanveshT@github)
  * Contributed implementation for #3238: Add PropertyNamingStrategies.UpperSnakeCaseStrategy
    (and UPPER_SNAKE_CASE constant)
   (2.13.0)

Hyeonho Kim (proost@github)
  * Contributed fix for #3227: Content `null` handling not working for root values
   (2.13.0)

Peter Burka (pburka@github)
  * Reported #3234: StdDeserializer rejects blank (all-whitespace) strings for ints
   (2.13.0)

Abishek Ravichandran (abrav9595@github)
  * Contributed #3259: Support for BCP 47 `java.util.Locale` serialization/deserialization
   (2.13.0)

李孟宁 (limengning@github)
  * Contributed fix for #1850: `@JsonValue` with integer for enum does not deserialize correctly
  (2.13.0)

Joel Berger (jberger@github)
  * Reported #3299: Do not automatically trim trailing whitespace from `java.util.regex.Pattern`
    values
  (2.13.1)

Sergey Chernov (seregamorph@github)
  * Suggested the fix for #3305: ObjectMapper serializes `CharSequence` subtypes as POJO
    instead of as String (JDK 15+)
  (2.13.1)

Sam Kruglov (Sam-Kruglov@github)
  * Reported #3344: `Set.of()` (Java 9) cannot be deserialized with polymorphic handling
  (2.13.2)

Krishna Ghimire (Krishnaghimir@github)
  * Reported #3369: Deserialization ignores other Object fields when Object or Array
  value used for enum
  (2.13.2)

Christoph Dreis (dreis2211@github)
  * Suggested #3293: Use Method.getParameterCount() where possible
  (2.13.2)

Matthieu Finiasz (finiasz@github)
  * Reported #3412: Version 2.13.2 uses `Method.getParameterCount()` which is not
   supported on Android before API 26
  (2.13.3)

Taylor S Marks (TaylorSMarks@github)
  * Contributed fix for #2816: Optimize UntypedObjectDeserializer wrt recursion
  (2.13.3)

Spence Nace (snace98@github)
  * Contributed fix for #2816: Optimize UntypedObjectDeserializer wrt recursion
  (2.13.3)

Jason Harper (jsharper@github)
  * Reported #3275: JDK 16 Illegal reflective access for `Throwable.setCause()` with
   `PropertyNamingStrategy.UPPER_CAMEL_CASE`
  (2.13.4)

Matthew Altman (matthew-altman@github)
  * Reported #2541: Cannot merge polymorphic objects
  (2.14.0)

James Wang (jameswangz@github)
  * Contributed fix for #2541: Cannot merge polymorphic objects
  (2.14.0)

ZeyuCai@github:
  * Contributed #3314: Four Flaky Tests Detected in 2.14
  (2.14.0)

Ernst-Jan van der Laan (ejl888@github)
  * Reported #3338: `configOverride.setMergeable(false)` not supported by `ArrayNode`
  (2.14.0)

Gary Morgan (morganga@github)
  * Contributed #3419: Improve performance of `UnresolvedForwardReference` for
    forward reference resolution
  (2.14.0)

Jan Judas (kostislav@github)
  * Contributed #3445: Do not strip generic type from `Class<C>` when resolving `JavaType`
  (2.14.0)

Deniz Husaj (denizhusaj@github)
  * Reported #3447: Deeply nested JsonNode throws StackOverflowError for toString()
  (2.14.0)

PJ Fanning (pjfanning@github)
  * Contributed #3475: Support use of fast double parse
  (2.14.0)
  * Contributed #3530: Change LRUMap to just evict one entry when maxEntries reached
  (2.14.0)
  * Contributed #3837: Set transformer factory attributes to improve protection against XXE
  (2.14.3
  - And NUMEROUS other contributions not listed here! (for 2.15 and above)

Igor Shymko (ancane@github)
  * Contributed #3500: Add optional explicit `JsonSubTypes` repeated names check
  (2.14.0)

Jordi Ortolá Ankum (Tomasito665@github)
  * Contributed #3013: Allow disabling Integer to String coercion via `CoercionConfig`
  (2.14.0)
  * Contributed #3503: `StdDeserializer` coerces ints to floats even if configured to fail
  (2.14.0)
  * Contributed #3613: Implement `float` and `boolean` to `String` coercion config
  (2.14.0)

Felix Vaughan (FelixVaughan01@github)
  * Contributed #3212: Add method `ObjectMapper.copyWith(JsonFactory)`
  (2.14.0)

Arnaud Solé (Bluexin@github)
  * Contributed #3505: Fix deduction deserializer with DefaultTypeResolverBuilder
  (2.14.0)

Richard Kwasnicki (Richie94@github)
  * Contributed #3609: Allow non-boolean return type for "is-getters" with
  `MapperFeature.ALLOW_IS_GETTERS_FOR_NON_BOOLEAN`
  (2.14.0)

Joachim Durchholz (toolforger@github)
  * Requested #3633: Expose `translate()` method of standard `PropertyNamingStrategy`
   implementations
  (2.14.0)

Andrej Mitrovic (AndrejMitrovic@github)
  * Reported #3655: `Enum` values can not be read from single-element array even with
    `DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS`
  (2.14.1)

Moritz Halbritter (mhalbritter@github)
  * Reported #3665: `ObjectMapper` default heap consumption increased significantly
    from 2.13.x to 2.14.0
  (2.14.1)

Philippe Marschall (marschall@github)
  * Contributed #3699: Allow custom `JsonNode` implementations
  (2.14.2)

Gili Tzabari (cowwoc@github)
  * Reported #3063: `@JsonValue` fails for Java Record
  (2.14.2)

Yury Molchan (yurkom@github)
  * Contributed #4121: Preserve the original component type in merging to an array
  (2.14.4)

Joo Hyuk Kim (JooHyukKim@github)
  * Contributed #2536: Add `EnumFeature.READ_ENUM_KEYS_USING_INDEX` to work with
    existing "WRITE_ENUM_KEYS_USING_INDEX"
   (2.15.0)
  * Contributed #2667: Add `@EnumNaming`, `EnumNamingStrategy` to allow use of naming
    strategies for Enums
   (2.15.0)
  * Contributed fix for #2968: Deserialization of `@JsonTypeInfo` annotated type fails with
    missing type id even for explicit concrete subtypes
   (2.15.0)
  * Contributed #3053: Allow serializing enums to lowercase (`EnumFeature.WRITE_ENUMS_TO_LOWERCASE`)
   (2.15.0)
  * Contributed #3566: Cannot use both `JsonCreator.Mode.DELEGATING` and `JsonCreator.Mode.PROPERTIES`
    static creator factory methods for Enums
   (2.15.0)
  * Contributed #3638: Case-insensitive and number-based enum deserialization are
    (unnecessarily) mutually exclusive
   (2.15.0)
  * Contributed #3814: Enhance `StdNodeBasedDeserializer` to support `readerForUpdating`
   (2.15.0)
  * Contributed #3819: Add convenience method `SimpleBeanPropertyFilter.filterOutAll()` as
    counterpart of `serializeAll()`
   (2.15.0)
  - And NUMEROUS other contributions not listed here! (for 2.16 and above)

Vojtěch Knyttl (knyttl@github)
  * Requested #3053: Allow serializing enums to lowercase (`EnumFeature.WRITE_ENUMS_TO_LOWERCASE`)
   (2.15.0)

Phil Gref (pgrefviau@github)
  * Reported #3638: Case-insensitive and number-based enum deserialization are
   (unnecessarily) mutually exclusive
  (2.15.0)

Hervé Boutemy (hboutemy@github)
  * Contributed fix for #3680: Timestamp in classes inside jar showing 02/01/1980
  (2.15.0)

Sim Yih Tsern (yihtsern@github)
 * Contributed fix for #2974: Null coercion with `@JsonSetter` does not work with `java.lang.Record`
  (2.15.0)
 * Contributed fix for #2992: Properties naming strategy do not work with Record
  (2.15.0)
 * Contributed fix for #3180: Support `@JsonCreator` annotation on record classes
  (2.15.0)
 * Contributed fix for #3297: `@JsonDeserialize(converter = ...)` does not work with Records
  (2.15.0)
 * Contributed fix for #3342: `JsonTypeInfo.As.EXTERNAL_PROPERTY` does not work with record wrappers
  (2.15.0)
 * Contributed fix for #3894: Only avoid Records fields detection for deserialization
  (2.15.1)
 * Contributed fix for #3897: 2.15.0 breaks deserialization when POJO/Record only has a
   single field and is marked `Access.WRITE_ONLY`
  (2.15.1)
 * Contributed fix for #3968: Records with additional constructors failed to deserialize
  (2.15.3)
 ... and many more (as of 2.18)

Ajay Siwach (Siwach16@github)
  * Contributed #3637: Add enum features into `@JsonFormat.Feature`
   (2.15.0)

Zhenyu Luo (luozhenyu@github)
  * Contributed #3745: Deprecate classes in package `com.fasterxml.jackson.databind.jsonschema`
   (2.15.0)

Christoph Schulz (ciis0@github)
  * Reported #3771: Classloader leak: DEFAULT_ANNOTATION_INTROSPECTOR holds annotation reference
   (2.15.0)

Patrick Strawderman (kilink@github)
  * Requested #2968: Deserialization of `@JsonTypeInfo` annotated type fails with
  missing type id even for explicit concrete subtypes
   (2.15.0)
  * Reported #3816: TokenBuffer does not implement writeString(Reader reader, int len)
   (2.15.0)

Matt Nelson (mattnelson@github)
  * Requested #3814: Enhance `StdNodeBasedDeserializer` to support `readerForUpdating`
   (2.15.0)

Steve Storey (stevestorey@github)
  * Contributed #3853: Add `MapperFeature.REQUIRE_TYPE_ID_FOR_SUBTYPES` to enable/disable
    strict subtype Type Id handling
   (2.15.0)

Matteo Bertozzi (matteobertozzi@github)
  * Reported #3895: 2.15.0 breaking behaviour change for records and Getter Visibility
   (2.15.1)

Antti Lampinen (arlampin@github)
 * Reported #3897: 2.15.0 breaks deserialization when POJO/Record only has a single field
   and is marked `Access.WRITE_ONLY`
  (2.15.1)
  * Reported #3897: 2.15.0 breaks deserialization when POJO/Record only has a single field
    and is marked `Access.WRITE_ONLY`
   (2.15.1)
  * Reported #4724: Deserialization behavior change with Records, `@JsonCreator` and
   `@JsonValue` between 2.17 and 2.18
   (2.18.1)

Dmitry Bolotin (dbolotin@github)
  * Reported #1172: `@JsonView` doesn't work with `@JsonCreator`
   (2.15.4)

Kevin Baes (BaesKevin@github)
 * Reported #3251: Generic class with generic field of runtime type `Double` is deserialized
   as `BigDecimal` when used with `@JsonTypeInfo` and `JsonTypeInfo.As.EXISTING_PROPERTY`
 (2.16.0)

John Hendrikx (hjohn@github)
 * Reported #3277: Combination of `@JsonUnwrapped` and `@JsonAnySetter` results in `BigDecimal`
  instead of `Double`
 (2.16.0)

David Schlosnagle (schlosna@github)
 * Contributed #4008: Optimize `ObjectNode` findValue(s) and findParent(s) fast paths
  (2.16.0)

Philipp Kräutli (pkraeutli@github)
 * Reported #4009: Locale "" is deserialised as `null` if `ACCEPT_EMPTY_STRING_AS_NULL_OBJECT`
   is enabled
  (2.16.0)

iProdigy (iProdigy@github)
 * Contributed #4036: Use `@JsonProperty` for Enum values also when `READ_ENUMS_USING_TO_STRING`
   enabled
  (2.16.0)
 * Contributed #4037: Fix `Enum` deserialization to use `@JsonProperty`, `@JsonAlias` even if
   `EnumNamingStrategy` used
  (2.16.0)
 * Contributed #4039: Use `@JsonProperty` and lowercase feature when serializing Enums despite
   using toString()
  (2.16.0)
 * Contributed #4040: Use `@JsonProperty` over `EnumNamingStrategy` for Enum serialization
  (2.16.0)
 * Contributed fix #4041: Actually cache EnumValues#internalMap
  (2.16.0)

Jason Laber (jlaber@github)
 * Reported #3948: `@JsonIgnore` no longer works for transient backing fields
  (2.16.0)

Andreas Zahnen (azahnen@github)
 * Reported #4078: `java.desktop` module is no longer optional
  (2.16.0)

Omar Aloraini (ooraini@github)
 * Requested #4061: Add JsonTypeInfo.Id.SIMPLE_NAME which defaults type id
   to `Class.getSimpleName()`
  (2.16.0)

Naoki Takezoe (takezoe@github)
 * Contributed #4144: Log WARN if deprecated subclasses of `PropertyNamingStrategy`
   is used
  (2.16.0)

Garret Wilson (garretwilson@github)
 * Reported #4153: Deprecated `ObjectReader.withType(Type)` has no direct
   replacement; need `forType(Type)`
  (2.16.0)

Jan Pachol (janpacho@github)
 * Reported #4175: Exception when deserialization of `private` record with
   default constructor
  (2.16.0)

Pieter Dirk Soels (Badbond@github)
 * Reported #4302: Problem deserializing some type of Enums when using
  `PropertyNamingStrategy`
  (2.16.2)

Stephane Bailliez (sbailliez@github)
 * Reported #4409: Deserialization of enums with name defined with different cases
   leads to `InvalidDefinitionException`: Multiple fields representing property
  (2.16.2)

Guillaume Jardillier (Mugiwara84@github)
 * Reported #4564: Possible 2.16.0 Enum-as-JSON-Object serialization regression
  (2.16.3)

Muhammad Khalikov (mukham12@github)
 * Contributed fix for #4209: Make `BeanDeserializerModifier`/`BeanSerializerModifier`
   implement `java.io.Serializable`
  (2.17.0)

Eduard Dudar (edudar@github)
 * Contributed #4299: Some `Collection` and `Map` fallbacks don't work in GraalVM native image
  (2.17.0)

Jesper Blomquist (jebl01@github)
 * Contributed #4393: Deserialize `java.util.UUID` encoded as Base64 and base64Url with or
   without padding
  (2.17.0)

András Péteri (apeteri@github)
 * Suggested #4416: Deprecate `JsonNode.asText(String)`
  (2.17.0)

Kyrylo Merzlikin (kirmerzlikin@github)
 * Contributed fix for #2543: Introspection includes delegating ctor's
   only parameter as a property in `BeanDescription`
  (2.17.0)

Miguel Mendes Ruiz (migmruiz@github)
 * Reported #4428: `ByteBuddy` scope went beyond `test` in version 2.17.0
  (2.17.1)

Oddbjørn Kvalsund (oddbjornkvalsund@github)
 * Reported, contributed fix for #4430: Use `ReentrantLock` instead of `synchronized`
   in `DeserializerCache` to avoid deadlock on pinning
  (2.17.1)

Peter Levart (plevart@github)
 * Reported, contributed fix for #4575: StdDelegatingSerializer does not consider
   a Converter that may return null for a non-null input
  (2.17.2)

Susan Witts (susanw1@github)
 * Reported #4607: `MismatchedInput`: No Object Id found for an instance of X to
   assign to property '@id'
  (2.17.2)

Ulf Dreyer (@u3r)
 * Reported #4085: `@JsonView` does not work on class-level for records
  (2.18.0)

Mark Herkrath (@herkrath)
 * Reported #4356: `BeanDeserializerModifier::updateBuilder()` doesn't work for
   beans with Creator methods
  (2.18.0)

David Moten (@davidmoten)
 * Contributed #4453: Allow JSON Integer to deserialize into a single-arg constructor of
   parameter type `double`
  (2.18.0)

Teodor Danciu (@teodord)
 * Reported #4464: When `Include.NON_DEFAULT` setting is used, `isEmpty()` method is
   not called on the serializer
  (2.18.0)

Matthew Luckam (@mluckam)
 * Contributed #4483: Remove `final` on method BeanSerializer.serialize()
  (2.18.0)

Alexandre Jacob (@ajacob)
 * Reported #4545: Unexpected deserialization behavior with `@JsonCreator`,
   `@JsonProperty` and javac `-parameters`
  (2.18.0)

Eduard Gomoliako (@Gems)
 * Reported #4602: Possible wrong use of _arrayDelegateDeserializer in
   BeanDeserializerBase::deserializeFromObjectUsingNonDefault()
  (2.18.0)
 * Reported #4772: Serialization and deserialization issue of sub-types used with
  `JsonTypeInfo.Id.DEDUCTION` where sub-types are Object and Array
  (2.19.0)

Mathijs Vogelzang (@mathijs81)
 * Reported #4678: Java records don't serialize with `MapperFeature.REQUIRE_SETTERS_FOR_GETTERS`
  (2.18.0)

Rikkarth (@rikkarth)
 * Contributed #4709: Add `JacksonCollectors` with `toArrayNode()` implementation
  (2.18.0)

Maxim Valeev (@MaximValeev)
 * Reported #4508: Deserialized JsonAnySetter field in Kotlin data class is null
  (2.18.1)

wrongwrong (@k163377)
 * Contributed #4749: Fixed problem in StdDelegatingSerializer#serializeWithType where final
   serializer lookup was done on the pre-converted value when _delegateSerializer was null
  (2.18.1)
 * Reported #4878: When serializing a Map via Converter(StdDelegatingSerializer),
   a NullPointerException is thrown due to missing key serializer
  (2.18.3)
 * Contributed fix for #4444: The `KeyDeserializer` specified in the class with
   `@JsonDeserialize(keyUsing = ...)` is overwritten by the `KeyDeserializer`
    specified in the `ObjectMapper`.
  (2.18.3)
 * Contributed fix for #5139: In `CollectionDeserializer`, `JsonSetter.contentNulls`
   is sometimes ignored
  (2.19.1)
 * Contributed fix for #5202: `JsonSetter.contentNulls` ignored for `Object[]`,
  `String[]` and `Collection<String>`
  (2.19.2)
 * Reported #4218: If `@JacksonInject` is specified for field and deserialized by
   the Creator, the inject process will be executed twice
  (2.20.0)
 - And many other contributions not listed here! (for 2.21 and above)

Bernd Ahlers (@bernd)
 * Reported #4742: Deserialization with Builder, External type id, `@JsonCreator` failing
  (2.18.2)

Mike Minicki (@martel)
 * Reported #4788: `EnumFeature.WRITE_ENUMS_TO_LOWERCASE` overrides `@JsonProperty` values
  (2.18.2)

Jonathan Mesny (@jmesny)
 * Reported #4810: Deserialization using `@JsonCreator` with renamed property failing (since 2.18)
  (2.18.2)

Stanislav Shcherbakov (@glorrian)
 * Contributed #4844: Fix wrapped array hanlding wrt `null` by `StdDeserializer`
  (2.18.3)

Tomáš Poledný (@Saljack)
 * Reported #4860: `ConstructorDetector.USE_PROPERTIES_BASED` does not work with
   multiple constructors since 2.18
  (2.18.3)

Gustavo Bazan (@gssbzn)
 * Reported #4908: Deserialization behavior change with @JsonCreator and
   @ConstructorProperties between 2.17 and 2.18
  (2.18.3)

Zhen Lin Low (@zhenlin-pay2)
 * Reported, fixed #4920: Creator properties are ignored on abstract types
   when collecting bean properties, breaking AsExternalTypeDeserializer
  (2.18.3)

Fawzi Essam (@iifawzi)
 * Contributed fix or #4628: `@JsonIgnore` and `@JsonProperty.access=READ_ONLY`
   on Record property
  (2.18.4)
 * Contributed fix for #5049: Duplicate creator property "b" (index 0 vs 1)
   on simple java record
  (2.18.4)

Omkhar Arasaratnam (@omkhar)
 * Reported #5950: Improve `UUIDDeserializer` error handling
  (2.18.8)
 * Reported #5951: Improve `InetSocketAddress` deserialization
  (2.18.8)
 * Contributed fix for #5967: Renamed `@JsonIgnore`d setters can deserialize via private fields
  (2.18.12)
 * Contributed fix for #5969: `@JsonView` by-passed for some "setterless" creator properties
  (2.18.8)
 * Contributed fix for #5971: `@JsonView` by-passed for unwrapped creator parameters
  (2.18.8)
 * Contributed fix for #5974: `@JsonIgnore` on Record property ignored with
   `PropertyNamingStrategy`
  (2.18.8)
 * Reported #5981: `BasicPolymorphicTypeValidator` setting `allowIfSubTypeIsArray()`
   should validate element type
  (2.18.8)
 * Reported #5988: `PolymorphicTypeValidator` needs to validate generic type parameters too
  (2.18.8)
 * Contributed fix for #5962: Case-insensitive deserialization may use
   wrong `@JsonIgnoreProperties`
  (2.18.9)

Aysha Afrah Ziya (@aysha-afrah26)
 * Fixed #6099: Resolve classes without initialization in `TypeFactory.findClass()`
  (2.18.10)
 * Fixed #6116: Reject non-ASCII digits in `InetAddress` literal validation
  (2.18.10)
 * Fixed #6165: Apply number length limits to `BigDecimal`/`BigInteger`/`Double`/`Float`
   Map keys
  (2.18.10)

@waydeshi
 * Reported #6127: Add `StreamReadConstraints` number len constraint to
   `javax.xml.datatype.XMLGregorianCalendar` and `javax.xml.datatype.Duration`
  (2.18.10)
 * Reported #6129: Limit the supported URL schemes for `java.nio.file.Path`
   deserialization
  (2.18.10)

@prvazsahnazarov
 * Reported #6156: Add `java.lang.Comparable` in set of "unsafe" polymorphic
   base types
  (2.18.10)

@renechoi
 * Reported #6185: Bracket unresolved IPv6 host name in `InetSocketAddress` serialization
  (2.18.11)

@dabirt
 * Reported #6203: Prevent unbounded growth of type id cache in `TypeDeserializer`
  (2.18.11)
 * Reported #6204: Avoid quadratic forward-reference resolution in Collection/Map
   deserializers
  (2.18.11)

Liam Feid (@fxshlein)
 * Contributed #1467: Support `@JsonUnwrapped` with `@JsonCreator`
  (2.19.0)

@SandeepGaur2016
 * Contributed fix for #2461: Nested `@JsonUnwrapped` property names not correctly handled
  (2.19.0)

Geoffrey Grebert (@ggrebert)
 * Contributed #2951: Allow inverting `@JsonProperty(access=)` so it can work differently
   on server side and client side
  (2.19.0)

Konstantin Maliuga (@badoken)
 * Contributed #4674: Allow setting global enum naming strategy similar to property naming strategy
  (2.19.0)

Lars Benedetto (@lbenedetto)
 * Contributed #4676: Support other enum naming strategies than camelCase
  (2.19.0)

Floris Westerman (@FWest98)
 * Reported #4934: `DeserializationContext.readTreeAsValue()` handles null nodes
   differently from `ObjectMapper.treeToValue()`
  (2.19.0)

Joren Inghelbrecht (@jin-harmoney)
 * Contributed #4953: Allow clearing all caches to avoid classloader leaks
  (2.19.0)

Will Paul (@dropofwill)
 * Contributed #4979: Allow default enums with `@JsonCreator`
  (2.19.0)

Ryan Schmitt (@rschmitt)
 * Contributed #5099: Fix regression in `ObjectNode.with()`
  (2.19.0)

Eddú Meléndez Gonzales (@eddumelendez)
 * Reported #5215: `@JsonAnyGetter` serialization order change from 2.18.4 to 2.19.0
  (2.19.2)

Giulio Longfils (@giulong)
 * Contributed fix for #2678: `@JacksonInject` added to property overrides value
   from the JSON even if `useInput` is `OptBoolean.TRUE`
  (2.20.0)
 * Contributed #3072: Allow specifying `@JacksonInject` does not fail when there's no
   corresponding value
  (2.20.0)
 * Contributed #4218: If `@JacksonInject` is specified for field and deserialized by
   the Creator, the inject process will be executed twice
  (2.20.0)
 * Contributed #1381: Add a way to specify "inject-only" with `@JacksonInject`
  (2.21.0)

Plamen Tanov (@ptanov)
 * Reported #2678: `@JacksonInject` added to property overrides value from the JSON
   even if `useInput` is `OptBoolean.TRUE`
  (2.20.0)

Michael Reiche (@mikereiche)
 * Reported #5271: `EnumDeserializer` fails to deserialize Enums with @JsonValue - uses table
   with name() key instead of @JsonValue key
  (2.20.0)

Moritz Reyer (@MoritzR200)
 * Contributed #5537: Add missing `@JsonIdentityInfo` handling for implicit `Collection`s with
   `DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY`
  (2.20.2)
 * Contributed #5541: Add missing `@JsonIdentityInfo` handling for implicit Arrays with
   `DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY`
  (2.21.0)

Johnny Lim (@izeye)
 * Reported #5293: Fix minor typo in `PropertyBindingException.getMessageSuffix()`
  (2.21.0)

Hélios Gilles (@RoiSoleil)
 * Contributed #5413: Add/support forward reference resolution for array values
  [2.21.0]

Brandon Schmitt (@BrandonSchmitt)
 * Reported #5616: `ObjectWriter` serializes `Optional`s with subtypes incompletely
  [2.21.1]

Kyrylo Merzlikin (@kirmerzlikin)
 * Reported #5706: `TokenBuffer` serialization fails when buffer contains integer
   encoded as String
  [2.21.1]

Thomas Wöckinger (@thomaswoeckinger)
 * Reported #5729: (regression due to #5429) ISO-8601 change prevents parsing
   negative timestamps (dates before 1970)
  [2.21.2]

David Nelson (@eatdrinksleepcode)
 * Reported #5814: Enum deserialization does not respect
   `JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_VALUES` override
  [2.21.2]

Alexey Tsvetkov (@AlexeyTsvetkov)
 * Reported #5840: Jackson 2.21 throws Conflicting property-based creators if both
   default (0-arg) and multi-arg constructor annotated
  [2.21.3]

Kenta Yoshii (@KentaYoshii)
 * Reported #5898: `DoubleDeserializer` rejects "+INF"/"+Infinity" despite accepting
   "INF"/"Infinity" and "-INF"/"-Infinity"
  [2.21.3]

Joshua Arnold (@josharnold52)
 * Reported, fixed #5923: Deserialization behavior change with Records,
   `@JsonCreator` and `@JsonValue`
  [2.21.3]

CharmingKyu (@loadkrnis)
 * Fixed #5993: `UPPER_SNAKE_CASE` / `LOWER_CASE` `NamingStrategyImpls` fold case
   using JVM default locale (Turkish-I bug)
  [2.21.4]

Lee Jiwon (@dlwldnjs1009)
 * Reported #6101: `@JsonInclude(NON_EMPTY, content=CUSTOM)` does not omit a Map property
   after all entries are filtered
  [2.21.6]
 * Contributed #3064: `@JsonPropertyOrder(alphabetic=true)` is ignored in case indices
   are defined for `@JsonProperty` -- add `MapperFeature.SORT_PROPERTIES_BY_INDEX`
  [2.22.0]
 * Contributed #3884: Add `ObjectNode.put(JsonPointer, JsonNode)` method
  [2.22.0]

seonwoo_jung (@seonwooj0810)
 * Fixed #6101: `@JsonInclude(NON_EMPTY, content=CUSTOM)` does not omit a Map property
   after all entries are filtered
  [2.21.6]

Christian Danner cdadac
 * Reported #3064: `@JsonPropertyOrder(alphabetic=true)` is ignored in case indices
   are defined for `@JsonProperty` -- add `MapperFeature.SORT_PROPERTIES_BY_INDEX`
  [2.22.0]

Sergey Lappo (@sergeylappo)
 * Reported #6227: `BeanDescription` is not thread-safe when called concurrently on the
   same instance (`findProperties()`, `findDefaultViews()`)
  [2.21.8]

Sanha (@kimsanhaa)
 * Fixed #6240: `@JsonValue` ignored on getter also annotated with `@JsonKey`
  [2.23.0]

Martin Mirchev (@Marti2203)
 * Reported, fixed #6295: `@JsonInclude(NON_DEFAULT)` omits a changed array property
   when the default array contains `null`
  [2.23.0]
 * Reported, fixed #6296: Duplicate properties merged under the wrong key in non-vanilla
   `UntypedObjectDeserializer`
  [2.23.0]
 * Reported, fixed #6300: NPE when a `DeserializationProblemHandler` returns `null`
   for primitive values (including primitive array elements)
  [2.23.0]
 * Reported, fixed #6305: `InetSocketAddress` deserialization ignores text after the closing
   bracket of an IPv6 address
  [2.23.0]
 * Reported, fixed #6306: NPE serializing `@JsonIdentityReference(alwaysAsId = true)`
   to an object whose id is `null`
  [2.23.0]
 * Reported, fixed #6338: `readerForUpdating()` ignores `@JsonSetter(nulls = Nulls.SKIP)`
   for creator properties: existing value is overwritten with `null`
  [2.23.0]
 * Reported, fixed #6339: Enum aliases from an appended `AnnotationIntrospector` are
   discarded: `JacksonAnnotationIntrospector.findEnumAliases()` overwrites every slot
  [2.23.0]
 * Reported, fixed #6309: Serializing an Enum whose `toString()` returns `null` as a Map key
   fails with `WRITE_ENUMS_USING_TO_STRING`
  [2.24.0]
 * Reported #6326: NPE when a custom `SerializerFactory` returns `null` for a key serializer
  [2.24.0]
 * Reported, fixed #6443: JDK deserialization of a `JsonNode` with a negative length prefix
   throws `NegativeArraySizeException` instead of an `IOException`
  [2.24.0]
 * Reported, fixed #6461: `ReferenceTypeDeserializer` NPE when updating with a value
   deserializer whose `supportsUpdate()` returns `null` (the default)
  [2.24.0]
 * Reported, fixed #6463: `TypeFactory.constructSpecializedType()` throws
   `IndexOutOfBoundsException` for a raw nested type argument
  [2.24.0]
 * Reported, fixed #6648: `RawValue` with a `String` value writes nothing under polymorphic
   typing
  [2.24.0]
 * Reported, fixed #6651: Merging duplicate properties into a `List` loses an earlier
   `null` value
  [2.24.0]
 * Reported, fixed #6652: Integral input uses the delegating creator even when
   a `long` creator exists
  [2.24.0]
 * Reported, fixed #6653: `ORDER_MAP_ENTRIES_BY_KEYS` fails with `NullPointerException` for
   a `null` key in a non-`HashMap` Map
  [2.24.0]
 * Reported, fixed #6654: `ClassUtil.getRootCause()` loops forever on an exception cause cycle
  [2.24.0]
 * Reported, fixed #6656: `NamedType.setName()` leaves the cached `hashCode` stale
  [2.24.0]

DongNyoung Lee (@Dongnyoung)
 * Contributed fix for #6077: `FAIL_ON_UNEXPECTED_VIEW_PROPERTIES` not being respected
   with constructor-backed properties (backport to 2.x)
  [2.23.0]

Anna Breeva (@ab310013)
 * Reported #6315: Map key deserializers should apply same type checks as bean
   deserializers
  (2.18.13)

@bugada
 * Reported #6210: `@JsonAlias` ignored on Enum values if `@JsonValue` is present
  [2.23.0]

Mohammed Abdessetar Elyagoubi (@abdessattar23)
 * Reported #6422: `MapperFeature.BLOCK_UNSAFE_POLYMORPHIC_BASE_TYPES` not applied to
   legacy `ObjectMapper.enableDefaultTyping()`
  (2.18.13)
 * Contributed fix for #6563: Polymorphic deduction must not accept type ids from input
  (2.18.13)

@nu11Po1nter1
 * Fixed #6326: NPE when a custom `SerializerFactory` returns `null` for a key serializer
  [2.24.0]

@Mengxi-Xu
 * Reported #6496: Polymorphic type validation should use resolved content types
   if possible (not raw)
  (2.18.13)

@sagarrsharmaa
 * Reported #6493: `FloatNode.canConvertToExactIntegral()` returns `false` for integral
   values outside of `int` range
  [2.24.0]

@dpkass
 * Requested #6177: Add `DeserializationFeature.FAIL_ON_DUPLICATE_SET_ELEMENTS`
  [2.24.0]

Kayokoi (@wozhenbang2004)
 * Implemented #6177: Add `DeserializationFeature.FAIL_ON_DUPLICATE_SET_ELEMENTS`
  [2.24.0]

付典 (@fudianchn)
 * Reported, fixed #6725: Configured Base64 variant not honored for `ByteBuffer` values
  [2.24.0]

David (@david-d25)
 * Reported, fixed #6708: `ClassCastException` for `AtomicInteger`/`AtomicLong`/`AtomicBoolean`
   with unwrapping or "AsEmpty" coercion
  [2.24.0]

Mercury-Redstone Research (@mercury-redstone-research)
 * Reported #6707: Key tracked Object Ids by id within generator type and scope
  [2.21.11]
