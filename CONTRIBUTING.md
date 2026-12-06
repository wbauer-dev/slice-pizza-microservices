# Contributing to Slice

Thanks for your interest! Slice is a demo and learning project, so contributions that make it **clearer,
more correct or easier to run** are just as welcome as new features.

## Ways to contribute

- **Report a bug** or a confusing part of the docs: open an issue with steps to reproduce.
- **Suggest a feature or a pattern** worth demonstrating: open an issue first, so we can agree on the scope
  before you invest time.
- **Improve documentation**: typos, missing steps, better explanations. Small PRs are perfect.
- **Write code**: pick an issue labelled `good first issue` or `help wanted`, or one you opened yourself.

Please follow our [code of conduct](CODE_OF_CONDUCT.md). Security issues: see [SECURITY.md](SECURITY.md),
not the public issue tracker.

## Development setup

[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) covers the toolchain (JDK 25, Node 24, Docker), running services
from your IDE, configuration and tests. The short version:

```bash
docker compose up -d --build          # the whole system
./mvnw verify                         # backend tests (Testcontainers needs Docker)
cd frontend && npm ci && npm run build
```

[docs/EXTENDING.md](docs/EXTENDING.md) has recipes for typical changes: a new message type, consumer,
endpoint, service, page or language.

## Pull requests

1. Fork the repository and create a branch from `main` (`fix/…`, `feature/…`, `docs/…`).
2. Make your change. Keep it focused: one topic per pull request.
3. Make sure everything passes:
   - `./mvnw verify` for backend changes
   - `cd frontend && npm run build` for frontend changes (type check + build)
   - `cd e2e && npx playwright test` against a running stack for changes to user-visible flows
4. Update the documentation in `docs/` if behaviour, configuration or APIs change.
5. Open the pull request and fill in the template. CI runs the backend tests, the frontend build and the
   end-to-end suite.

### Guidelines

- **Tests**: new behaviour comes with tests. Integration tests use Testcontainers; simulation logic stays free
  of Spring so it can be unit-tested (see `Ovens`, `Dispatcher`).
- **Messages**: new message types go into `libs/contracts` and `MessageTypes`; publish them only through
  `PizzaPublisher` inside the transaction that changes the state.
- **Translations**: every user-visible text exists in both `frontend/src/i18n/de.json` and `en.json`.
- **Style**: follow the existing code: Java records, constructor injection, package-private classes,
  `ProblemDetail` errors; strict TypeScript and Tailwind in the frontend. `.editorconfig` covers formatting
  basics.
- **Commits**: imperative subject line (≤ 72 characters), a body that explains *why*. Reference issues with
  `Fixes #123`.
- **Dependencies**: discuss larger new dependencies in an issue first; the project tries to stay small.

## License

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE), the
license of this project.
