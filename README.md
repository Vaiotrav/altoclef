> **This documentation is AI-generated.** Review the code and dependencies before use.

# Altoclef for Minecraft 26.4

An automated port of MiranCZ/Altoclef from Minecraft 1.21.1 Yarn to Minecraft 26.3 Mojmap/Fabric, retargeted to 26.4.

## Requirements

- Java 25 toolchain, Java 21 bytecode
- Gradle 9.8 via the included wrapper
- Fabric Loom 1.19.7 (`net.fabricmc.fabric-loom`, no mappings: 26.x is unobfuscated)
- Minecraft 26.4
- Fabric Loader 0.20.1
- Fabric API 0.169.3+26.4
- Meteor-fork Baritone 26.4 (mod id `baritone-meteor`), unoptimized jar, committed at
  `libs/baritone-unoptimized-fabric-26.4-SNAPSHOT.jar` (from Vaiotrav/claudirone branch `26.4`)

Do not use the API-only Baritone jar.

## Build

```bash
./gradlew clean build --no-daemon
```

To compile against a different Baritone jar, add `-PbaritoneJar=/path/to/baritone-unoptimized-fabric-26.4-SNAPSHOT.jar`.

Output:

```text
build/libs/altoclef-0.19-26.4.jar
```

Jackson and MixinExtras are bundled. Baritone remains an external dependency.

## Run

Install Fabric Loader, Fabric API, the Meteor-fork Baritone 26.4 (unoptimized jar; the same one Meteor Client uses), and the built Altoclef jar. A prebuilt jar is at `dist/altoclef-26.4.jar`.

Start normally through the title screen and then enter a world. Quick-play world launch is not supported because it bypasses Altoclef initialization.

## Commands

The command prefix is `@`, not `/`. Commands are case-sensitive.

```text
@help
@status
@coords
@inventory
@get stone
@goto 100 64 100
@food 16
@meat 8
@equip iron_sword
@deposit
@follow <player-name>
@hero
@gamer
@pause
@unpause
@stop
@gamma 1.0
@reload_settings
```

## Layout

```text
src/          Java sources and resources
gradle/       Gradle wrapper
```

## License

Altoclef is MIT-licensed. Baritone is LGPL-3.0 and is not included. See `LICENSE`.
