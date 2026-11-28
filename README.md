# Who dropped it?

A RuneLite plugin that shows who manually dropped the items on a ground tile.
Track your own drops while playing solo, or share drop attribution with your
RuneLite party. Useful when everyone drops supplies to make room for a gear
switch at the start of a raid.

**Development release:** not yet submitted to or approved by the Plugin Hub.

## Features

- One owner heading above each item pile, regardless of how many items are there.
- Shared tiles show names together, for example `Alice | Bob`.
- Own-drop tile highlights by default, with fill opacity **20** out of 255.
- Optional highlights for party drops and mixed/uncertain tiles, with custom colors.
- Names only by default; item names can be included in the heading.
- Optional owner information in ground-item menus.
- **Only show in party** hides all plugin labels and highlights while solo.
  This setting is off by default.

Ground labels and tile highlights can be enabled independently. Own-only tile
mode skips mixed or uncertain tiles so they do not look entirely yours. The
heading sits above the built-in Ground Items labels. Spacing accounts for every
visible item type, so hidden Ground Items filters may leave extra space.

## Party sharing

Enable RuneLite's **Party** plugin and join the same party. Each participant
must also run **Who dropped it?** with **Share with party** enabled (the default).
No API key, separate account, server, or extra permission is needed. Outside a
party, the plugin still tracks your own drops.

The plugin reports only drops confirmed by a Drop click, an inventory decrease,
and a matching self-owned ground-item increase. PvM loot and failed clicks do
not create reports. Remote reports are displayed only when a matching ground
item is actually visible to your client; private items are not revealed.

## Privacy and traffic

Sharing uses RuneLite's existing party connection. Each report contains an item
ID, quantity, world, tile coordinates, remaining lifetime, and random identifiers
for deduplication. Names come from RuneLite's party membership data. Reports go
to the current party, including members who do not run this plugin.

The plugin does not read account credentials, save drop history, send telemetry,
or contact a separate external service. Turning off **Share with party** stops
both sending and receiving these reports.

- No plugin messages while idle, solo, in a party of one, or with sharing disabled.
- At most one batch per client every **1.2 seconds**, with at most **16 changes**.
- At most **64 queued changes**; changes older than 16 ticks are discarded.
- Picking up an item before its first transmission cancels its queued addition.
- No heartbeats, snapshots, join-time synchronization, retries, or plugin-managed
  reconnection. RuneLite's PartyService owns the connection and may reconnect
  when sending a real drop update. Remote reports are never rebroadcast.
- Incoming callbacks, records, and duplicate/removal histories are bounded.

The automated test's 16-drop JSON batch is under 3 KB before transport framing.
RuneLite forwards messages to other party members, so total delivery work still
grows with party size.

## Attribution limits

Identical items on the same tile do not have a shared cross-client identity.
Names describe the pile, not a uniquely selectable copy. If a pile decreases or
an item despawns, its attribution is discarded rather than guessing whose copy
remains. This can remove labels from remaining items.

- Tracking starts when the plugin is enabled. Earlier drops and drops from
  before joining a party are not synchronized.
- Scene loading, world hopping, connection loss, and logout clear tracking.
- Moving while dropping, exceptional inventory interfaces, altered item IDs,
  and long network delays can cause missed labels.
- The main world view is supported, including ordinary raid instances. Nested
  world views, such as moving vessels, are excluded.
- Tracking is limited to 512 records and 6000 ticks per record. When limits are
  reached, the plugin favors missing labels over extra traffic or unbounded work.
- Party reports are claims from participants, not authoritative ownership data
  from Jagex. They should not be used to prove ownership or resolve disputes.

## Build and run

Install a JDK compatible with Gradle 8.10, such as JDK 11, 17, or 21. Source and
bytecode target Java 11. Dependencies come from RuneLite and Maven Central.

```sh
git clone https://github.com/h181422/WhoDroppedIt.git
cd WhoDroppedIt
./gradlew build
./gradlew run
```

On Windows, use `gradlew.bat` in place of `./gradlew`. The `run` task opens a
development client with the plugin loaded. Enable **Who dropped it?** in the
client's plugin settings. For Jagex accounts, follow RuneLite's
[development login instructions](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).
Keep credentials and client profiles outside this repository.

The default dependency is RuneLite's latest release. To reproduce the current
compatibility check, run `./gradlew build -PruneliteVersion=1.13.8`. After a client
update, use `./gradlew --refresh-dependencies build` if needed.

The JAR under `build/libs/` is a plugin artifact, not a standalone application
or an installer for the regular RuneLite launcher. JUnit and Mockito are test
dependencies only; production code uses dependencies already supplied by RuneLite.

## Validation and Plugin Hub

GitHub Actions builds and tests on Java 11 and scans Git history with Gitleaks,
including a rule for Jagex account values. The wrapper and scanner downloads
are checked against pinned SHA-256 hashes. Local account files, logs, build
output, and profiles are excluded from Git.

Automated tests cover drop detection, party validation, private-item handling,
mixed piles, presentation defaults, lifecycle changes, and traffic limits. Before
submission, complete the live checks in [CONTRIBUTING.md](CONTRIBUTING.md).

This repository uses Plugin Hub's `build=standard` mode and its recommended
BSD 2-Clause license. Submission requires a manifest pointing to this repository
and a full commit hash, followed by RuneLite review. See the
[submission guide](https://github.com/runelite/plugin-hub#submitting-a-plugin)
and [restricted features/API rules](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features).

Related projects consulted for scope and integration:
[Party Potion Tracker](https://github.com/DTKBRS/PartyPotionTracker), which tracks
selected raid supplies with party colors, and
[My Drops](https://github.com/caasssh/runelite-my-drops-plugin), which highlights
local/GIM drops. The implementation here is original. The Gradle wrapper comes
from RuneLite's [example plugin](https://github.com/runelite/example-plugin).

## License

[BSD 2-Clause](LICENSE). The Gradle wrapper is separately licensed under
Apache 2.0; see [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
