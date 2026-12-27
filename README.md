# SpSearch

A client-side Meteor addon for Minecraft Fabric 1.21.11.

## Features

- Finds server-visible mob spawner blocks and highlights them.
- Scores chest-centered room candidates using nearby cobblestone and mossy cobblestone patterns.
- Renders room candidate boxes and optional tracers.
- Configurable scan distance, vertical scan range, confidence threshold, colors, and shape mode.
- Scans only chunks already loaded by the client.

## Important detection limits

SpSearch only analyzes block states and block entities that the server sends to the client. If a server replaces or hides a spawner in the client world, the addon cannot read the hidden block. In that case it can only mark a room as a geometric candidate based on visible blocks; it cannot prove that a hidden spawner exists.

## Install

1. Install Fabric Loader for Minecraft 1.21.11.
2. Install Meteor Client for Minecraft 1.21.11.
3. Put the SpSearch JAR into the same `mods` folder.

## Build

Requires JDK 21 and Gradle 9.5 or newer.

```bash
gradle clean build
```

The JAR is created in `build/libs/`.
