# Code conventions

- Java 25, Google Java style (2-space indent) enforced by Checkstyle (`config/checkstyle`);
  SpotBugs exclusions in `config/spotbugs/exclude.xml` — add an exclusion only with a comment why.
- Lombok is applied to every module (`jvm.common-conventions`). Prefer records +
  `@Builder` for data, `@RequiredArgsConstructor` for injection, `@Slf4j` for logging,
  `@UtilityClass` for constant holders. Use `@Builder(toBuilder = true)` and named fields for
  complex records; use `toBuilder()` for small updates. Keep explicit validation, defensive copies,
  meaningful superclass initialization and diagnostic redaction. See
  [ADR-0022](../adr/0022-use-lombok-for-boilerplate-and-named-builders-for-complex-records.md).
- Prefer imports to fully qualified Java type references, including annotations and static utility
  owners. Keep a qualified reference only when needed to resolve a name conflict. Class names in
  reflective configuration strings remain fully qualified.
- Nullness annotations come from jspecify (`org.jspecify.annotations`), declared as
  `implementation(libs.jspecify)` in every module that uses them; not JSR-305 `javax.annotation`.
- Constants use `UPPER_SNAKE_CASE`, following
  [Google Java style](https://google.github.io/styleguide/javaguide.html#s5.2.4-constant-names):
  `static final` fields must be deeply immutable with no detectable method side effects.
  Non-constant fields use `lowerCamelCase`, even when `static final` (for example, random
  generators, streams and non-empty arrays).
- Checkstyle `ConstantName` checks static final names; `StaticVariableName` checks non-final
  static names. Checkstyle cannot determine deep immutability: suppress `ConstantName` only on
  an individual non-constant static final field, with a comment explaining why, and review its
  `lowerCamelCase` name. Enum constants use `UPPER_SNAKE_CASE` too.
- Logging: `log.info("> Start ...")` / `log.info("< Finished ...")` brackets around units of work;
  never log credentials or decrypted secrets.
- Secrets (passwords, tokens) are held as `Secret` from `libs/secret/api`, never as plain `String`
  outside the moment of use. Their values never go into the repository (ADR-0006).

## Readability

- Keep reusable API records/enums as top-level types; reserve nesting for types owned by a single
  declaration, such as a properties group's constants and defaults. Give public top-level types
  names that identify their domain and role without relying on an import or package for context;
  prefer `ProcessingOutcome` to `Outcome` and `ProcessingInput` to `Input`.
- Compile reused regular expressions once as immutable `Pattern` constants, then create matchers
  per use; `String.matches` recompiles its expression on every invocation.

- Keep one level of transformation in an expression. Do not nest stream pipelines inside builder
  arguments inside other stream lambdas. Compute intermediate collections in named local variables
  and extract focused methods named for their purpose (for example, assignNewFolderId versus
  assignMissingFolderId).
- Keep orchestration methods readable as a sequence of domain operations. Use method references
  for extracted transformations and descriptive lambda parameters such as config and folder.
  A reader should not have to trace several nested builders to understand one operation.
- Prefer ordinary loops for nested side effects such as saving collections of child records.
  Streams are useful for transformations; compact syntax alone is not a reason to use them.
- Extract meaningful operations, not a method for every field or trivial expression. Preserve
  transaction boundaries and behavior while improving readability; comments and formatter output
  are not substitutes for simplifying convoluted code.

## Tests

- JUnit 5 (+ `@ParameterizedTest` with `@MethodSource` for tables) and AssertJ.
- Declare Mockito mocks with `@Mock` on fields or test parameters and register
  `@ExtendWith(MockitoExtension.class)` on the test class. Use `@BeforeEach` to construct the
  object under test when it needs mocks declared on fields.
- Method names describe the behavior in third person, without a `should` or `test` prefix:
  `savesPositionOnceWhenAllEventsConfirmed`.
- Body structured with `// given`, `// when`, `// then`; the object under test is named `uut`.
  `when` and `then` stay separate — capture an expected exception with `catchThrowable` and assert
  on it under `// then`.
- Tests that verify a spec clause name it: `@DisplayName("MAIL-004: ...")`.
- Pure unit tests by default; Spring context tests only for auto-configuration wiring.
