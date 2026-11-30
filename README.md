OrbitDLC is a Minecraft client developed with a strong focus on quality, performance, and attention to detail. The project aims to deliver a complete and well-rounded experience, where every feature has a purpose and every component works together as part of a consistent system.

Development focuses on stability, responsiveness, and smooth operation without unnecessary complexity. Every feature is designed to feel natural within the game, with an emphasis on consistency and overall quality rather than adding features just for the sake of having more.

OrbitDLC is an evolving project, with new ideas, improvements, and refinements planned throughout development. Its direction is shaped by continuous testing, feedback, and the ambition to create a client that stands on its own.

Built for Minecraft 26.3 · Fabric

## Source layout

Client code lives in `src/client/java/com/orbitdlc/client`.

- `module/` contains the module framework and feature packages for combat, movement, player, world, visuals, utilities, and other client options.
- `module/world/lyrics/` contains World Lyrics. `module/utility/funtime/` and `module/utility/reallyworld/` contain the server helpers.
- `ui/` contains ClickGUI, themes, the main menu, accounts, and HUD code. `cosmetics/` contains cosmetics and CSKnives.
- `config/`, `social/`, `media/`, `render/`, and `discord/` contain shared client services.
- `mixin/` contains Minecraft hooks grouped by feature. Fabric loads them through `src/main/resources/orbitdlc.client.mixins.json`.

Made with ❤️ by astrrrax, Biwer
