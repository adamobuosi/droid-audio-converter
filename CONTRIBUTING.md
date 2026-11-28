# Contributing to Audio Converter

Thanks for your interest in improving this open-source project! Everyone is welcome — you do not
need to be an Android expert to help.

## Ways to contribute

- **Report a bug**: open an [issue](https://github.com/adamobuosi/droid-audio-converter/issues/new)
  with the app version, device model, Android version, reproduction steps and the relevant
  `FFmpegLog` output (see [Troubleshooting](README.md#troubleshooting) for how to capture it).
- **Suggest a feature**: open an issue describing the use case, not just the solution.
- **Improve docs**: typos, translations and clearer instructions are valuable contributions.
- **Write code or tests**: pick an issue, comment on it so nobody duplicates the work, and send a
  pull request.

## Development setup

The project uses [mise](https://mise.jdx.dev/) to pin Java 21, Gradle 9.1.0 and the Android SDK:

```sh
git clone https://github.com/adamobuosi/droid-audio-converter.git
cd droid-audio-converter
mise install
mise current
```

See [Environment prerequisites](README.md#environment-prerequisites-mise) for SDK license setup and
[Building](README.md#building) for build commands.

## Pull request checklist

1. Fork the repository and create a focused branch (`fix/...`, `feat/...`, `docs/...`).
2. Keep changes small and focused; follow the official Kotlin code style (`kotlin.code.style=official`).
3. Add or update unit tests for pure logic when relevant (`app/src/test/java/...`).
4. Run locally before submitting:

   ```sh
   mise x -- gradle :app:testDebugUnitTest
   mise x -- gradle :app:compileDebugKotlin
   ```

5. Write a PR description explaining **what** changed, **why**, how you tested it, and link the
   related issue (`Closes #123`).

Avoid committing secrets: keystores (`*.jks`, `*.keystore`), `keystore.properties` and
`local.properties` are ignored on purpose. Never include passwords in pull requests.

## Community guidelines

Be respectful, constructive and patient. Assume good intent, give specific feedback, and keep
discussions on topic. Harassment and personal attacks are not tolerated.

## License

By contributing, you agree that your contributions are licensed under the project's
[GPL-3.0 license](LICENSE). Note that app code is GPL-3.0 while the bundled ffmpeg-kit library is
LGPL-3.0; please do not introduce dependencies with incompatible licenses without discussing it in
an issue first.
