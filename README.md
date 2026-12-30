# Comment Anchors for IntelliJ Platform

Comment Anchors helps you find, organize, and revisit important comments in your
projects. Highlight configurable tags such as TODO, FIXME, NOTE, and SECTION,
then jump directly to them from a dedicated tool window. The plugin supports
source and plain-text files, including TextMate-based languages.

## Usage

Open the **Comment Anchors** tool window. The **File** tab follows the active
editor. Open **Project** to scan the project; use **Refresh** to rescan after
external changes. Click an anchor or press Enter to jump to its line.
Double-click a section or use its disclosure arrow to expand or collapse it.
Filter the list by tag, description, or file name.

Default tags are `ANCHOR`, `TODO`, `FIXME`, `STUB`, `NOTE`, `REVIEW`, `SECTION`,
`LINK`, `START`, and `END`. A section groups subsequent anchors, and `START` /
`END` groups can nest. Anchors are identified at the beginning of comment lines,
including `!`, `//`, `#`, `--`, `;`, `%`, `/*`, `*`, and `<!--`.

Customize tags, comment prefixes, case matching, and editor highlighting in
**Settings → Tools → Comment Anchors** or the tool window’s options menu.
Settings are stored per project in
the IDE's personal workspace.

## Build

The plugin supports IntelliJ Platform 2026.1 and newer. Its minimum compatible
build is `261`, with no upper compatibility bound. Future IDE versions remain
eligible for installation, but binary compatibility should be checked with the
JetBrains Plugin Verifier.

Use JDK 21 to build the plugin:

```sh
./gradlew check buildPlugin
```

To compile against a local installation of the target platform, pass
`-PlocalIdePath=/path/to/IDE-2026.1.app`. Verify the configuration, plugin
structure, and binary compatibility against the development platform and
recommended IDEs:

```sh
./gradlew verifyPluginProjectConfiguration verifyPluginStructure verifyPlugin
```

By default, the verifier includes the development platform and the IDEs
recommended by JetBrains. To verify against a specific IDE independently of
the compilation target, pass
`-PverificationIdePath=/path/to/IDE.app`.

Alternatively, build against a local installation without downloading Gradle:

```sh
./build-local.sh /Applications/WebStorm.app
```

Both builds produce a ZIP under `build/distributions/`. Install via
**Settings → Plugins → Install Plugin from Disk**.

The focused parser checks cover comment markers, case matching, newline formats,
and source offsets.
The Gradle test suite additionally runs IntelliJ Platform fixtures to verify
editor highlighting, refresh after editing, section expansion, project scanning
and rescanning, filtering, navigation between files, and settings validation and
application.

## Continuous integration

GitHub Actions runs the dependency-free Java parser tests and validates the
plugin's compatibility metadata on every push. These checks do not download
IntelliJ Platform distributions. Run the Gradle platform tests and Plugin
Verifier locally for integration tests and binary compatibility checks.

## License

Comment Anchors is licensed under the [MIT License](LICENSE). The plugin was
inspired by [Comment Anchors for VS Code](https://github.com/StarlaneStudios/vscode-comment-anchors).
