# Contributing

Build and run tests with `./gradlew build` (`gradlew.bat build` on Windows).
Production source must remain Java 11 compatible and use only dependencies
available to the Plugin Hub's standard build. Test utilities are not packaged.

## Live verification before submission

Use two development clients running the same plugin version and check:

1. Solo drop/pickup, shift-drop, rapid drops, and stackable drops.
2. Both party members dropping different supplies at the ToA entrance.
3. Both dropping the same item on the same tile, then picking up one copy.
4. Private drops appearing only when they become visible to the other client.
5. Scene loading, world changes, party changes, disconnections, and toggling sharing.
6. One heading above a pile alongside Ground Items, with names joined by ` | `.
7. Own-only tile highlights, mixed tiles, name-only labels, and party-only display.
8. Disabling and re-enabling the plugin while a party message is in flight.

Automated tests simulate API events. Passing tests does not establish that all
live event sequences or instance-coordinate behavior have been verified.

## Keep party traffic small

Do not introduce periodic broadcasts, inventory snapshots, late-join history
dumps, automatic party reconnection, or retries. Preserve bounded batch sizes,
queues, and receive work. Add regression coverage when changing these guarantees.
Use only the sender identity supplied by RuneLite's party transport. Treat peer
data as untrusted and never use a report to reveal an invisible ground item.

## Keep account data out of Git

Store development credentials and client profiles outside the checkout. Do not
attach raw client logs, screenshots showing login data, or session exports to
issues. `.gitignore` is a safeguard, not a substitute for inspecting staged files.

With Gitleaks installed, scan the intended files and Git history before pushing:

```sh
gitleaks git --redact --config .gitleaks.toml --log-opts=--all
```

CI runs this check and fails on a finding. Do not add broad allowlists to silence
credentials. If a real credential reaches Git history, revoke it and remove it
from history before publishing.

## Plugin Hub submission

Follow RuneLite's [submission instructions](https://github.com/runelite/plugin-hub#submitting-a-plugin).
The manifest belongs in the Plugin Hub repository at `plugins/who-dropped-it`:

```properties
repository=https://github.com/h181422/WhoDroppedIt.git
commit=<full 40-character commit hash>
```

Use the reviewed commit from `git rev-parse HEAD`. Plugin Hub replaces this
repository's Gradle build and settings in standard mode; runtime code must
build without test dependencies. Final acceptance belongs to RuneLite reviewers.
