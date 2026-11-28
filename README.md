# Who dropped it?

A RuneLite plugin that shows who manually dropped ground items. It tracks your
own drops while solo and shares drop attribution with your RuneLite party.

**Development release:** not yet submitted to or approved by the Plugin Hub.

## Features

- One heading above each item pile, regardless of how many items are there.
- Names only by default. Shared tiles show names such as `Alice | Bob`.
- Only your own tiles highlighted by default, with fill opacity 20 out of 255.
- Optional party/mixed tile colors, item names, and ground-item menu labels.
- Optional **Only show in party** setting, off by default.

Text labels and tile highlights can be enabled independently. Own-only tile
highlighting skips mixed or uncertain tiles. Headings sit above Ground Items
labels; hidden-item filters may leave extra space.

## Party integration

Join the same party using RuneLite's **Party** plugin. Each participant needs
**Who dropped it?** with **Share with party** enabled. No separate service or
API key is required. Solo tracking works without the Party plugin enabled.

A drop requires a matching Drop click, inventory decrease, and self-owned
ground-item increase. PvM loot and failed clicks are not shared. Received reports
are displayed only when a matching item is visible to the receiving client.

Reports use RuneLite's `PartyService` and contain item ID, quantity, world, tile,
remaining lifetime, and identifiers for deduplication. Names come from party
membership. Reports go to all current party members. Turning off sharing stops
both sending and receiving; there is no external server, telemetry, or saved history.

- No messages while idle, solo, in a party of one, or with sharing disabled.
- At most one batch every 1.2 seconds per client, with at most 16 changes.
- At most 64 queued changes; entries older than 16 ticks are discarded.
- No snapshots, retries, or late-join synchronization. Remote reports are never
  rebroadcast. RuneLite manages the connection.

## Limitations

Identical items on a tile have no shared cross-client identity. Names describe
the pile. If it decreases, attribution is discarded instead of guessing whose
copy remains. Tracking starts when enabled and resets on scene loading, world
changes, connection loss, or logout. Earlier drops are not synchronized on joining.

Moving while dropping, unusual inventory interfaces, and network delays can
cause missed labels. Only the main world view is supported, including ordinary
raid instances. Tracking is bounded to 512 records and 6000 ticks per record.
Party reports are supplied by participants, not authoritative Jagex ownership data.

## Development

Use JDK 11, 17, or 21. Run `./gradlew build` to build and test, and `./gradlew run`
to launch the development client. On Windows, use `gradlew.bat` instead.
For Jagex accounts, follow RuneLite's [login instructions](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

The project targets Java 11 and uses RuneLite's latest release. JUnit and Mockito
are test dependencies only. Plugin Hub uses `build=standard`; production code
requires no additional dependencies. GitHub Actions runs the build and tests.

Before submission, manually verify solo and party drops, stackable and mixed
piles, pickup, private-item visibility, party/world changes, and headings beside
Ground Items. Include a two-client ToA test. Automated tests simulate API events
and do not replace these checks.

Submit through the [Plugin Hub process](https://github.com/runelite/plugin-hub#submitting-a-plugin)
using this repository URL and the full hash from `git rev-parse HEAD`.

## License

[BSD 2-Clause](LICENSE). The Gradle wrapper comes from RuneLite's
[example plugin](https://github.com/runelite/example-plugin) and is licensed
separately under [Apache 2.0](gradle/LICENSE); its original notices are retained.
