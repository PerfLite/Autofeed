# Auto Feed

A lightweight Minecraft **NeoForge 1.21.1** mod that adds a dedicated food slot to the player inventory and automatically feeds the player when hungry.

## Features

- **Slide-out Food Slot**: Compact tab at the top-right edge of the inventory that smoothly slides out on hover (does not overlap JEI/EMI/REI on the right).
- **Tab Indicator**: Color-coded bar showing slot status:
  - Green — stocked (`> 4` items)
  - Yellow — low (`1–4` items)
  - Red — empty
- **Vanilla Slot Controls**:
  - **Left-Click**: insert, merge, stack swap, or take full stack.
  - **Right-Click**: place 1 item or take half the stack.
  - **Shift+Click**: move food between your inventory and the food slot (only active inside the player inventory screen, safe against full inventory overflow).
- **Harmful Food Filter**: Blocks rotten flesh, spider eye, pufferfish, poisonous potato, raw chicken, suspicious stew, chorus fruit, and any food with `HARMFUL` effects.
- **Audio Feedback**: Plays the item's eating sound and burp sound when auto-feeding.
- **Death Drop Support**: Drops stored food on death when `keepInventory` is `false`; keeps it when `keepInventory` is `true` or when traveling through the End portal.
- **Multiplayer Sync**: Syncs properly on login, respawn, and dimension change.

## Building

Requires **Java 21**.

```bash
./gradlew build
```

On Windows:

```powershell
gradlew.bat build
```

The built jar is output to `build/libs/autofeed-1.0.0.jar`.

## License

[MIT](LICENSE)
