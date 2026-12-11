# Contributing to Structura

Thanks for helping. Bug reports, ideas and pull requests are all welcome.

## Before you start

- **A bug**: open an issue with the record, the YAML and the message you get. A failing test is even better.
- **A feature**: open an issue first, so we agree on the shape of the API before you write it. Structura keeps a
  small API on purpose.
- **A question**: open an issue; there is no wrong question.

## Building

Structura needs Java 21 (the CI also builds on Java 25). The Gradle wrapper does the rest:

```bash
./gradlew build            # compiles, runs every test, checks the Javadoc
./gradlew test             # tests only
./gradlew :writer:test     # the writer's tests only
```

The build fails on a Javadoc warning: every public type and member of the API is documented. Coverage reports are
in `build/reports/jacoco` and `writer/build/reports/jacoco`.

## Layout

| Module | Artifact | Packages |
|--------|----------|----------|
| root | `structura-core` | `fr.traqueur.structura.*`, the API; `fr.traqueur.structura.internal`, the reader |
| `writer` | `structura-writer` | `fr.traqueur.structura.writer`, the API; `fr.traqueur.structura.writer.internal` |
| `bom` | `structura-bom` | versions only |
| `example` | not published | a small application using both |

Code in an `internal` package is not part of the API and may change freely. Anything else is public: changing it
in a way that breaks existing code waits for a major version.

## Branches and pull requests

- Branch from `develop` as `feature/<short-name>` (or `fix/<short-name>`), and open the pull request against
  `develop`.
- One subject per pull request, with its tests.
- Add a line under `## Unreleased` in `CHANGELOG.md` for anything a user would notice, written for them.
- Releases are a pull request from `develop` to `main`, then a `vX.Y.Z` tag on `main`, which publishes to Maven
  Central.

## Commits

Conventional commits, in the imperative:

```
feat: read Duration in the short form
fix: point at the key of a missing polymorphic discriminator
docs: document the validation annotations
refactor!: move the internals out of the API
```

`feat`, `fix`, `docs`, `refactor`, `test`, `build`, `ci`, `chore`; a `!` after the type marks a breaking change,
explained in a `BREAKING CHANGE:` paragraph of the message.

## Style

- Follow the code around you: records, `final` classes, no Lombok.
- Error messages are for the person editing the YAML: say what was found, what was expected, and where.
- Tests use JUnit and `@DisplayName` sentences that read as the behaviour they check.
