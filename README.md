# HeadHearts

Lifesteal and HeadSteal combined for Paper 1.21.11. PvP kills cost the victim a heart, drop a Heart item and their revive head, and ban them until their head is placed. Only PvP kills count.

## Install

1. Build with Java 21:
   ```bash
   ./gradlew clean build
   ```
2. Drop `build/libs/HeadHearts-1.0.0.jar` into the server's `plugins/` folder.
3. Start Paper 1.21.11 once to generate `plugins/HeadHearts/config.yml`, `messages.yml` and `data.yml`.
4. Edit config or messages if needed, then `/hha reload`.

## How it works

- Every player starts with **10 hearts** (20 HP), max **20 hearts**.
- A **PvP death** removes one heart from the victim (2 HP) and drops:
  - Their **Heart** item (red dye by default). Anyone can right-click it to gain +1 heart, capped at max. At the cap the item is kept.
  - Their **revive head**, tagged with that death's unique ID.
- The victim is **eliminated** and kicked/banned until revived. Existing unrelated bans are never overwritten.
- **Placing a valid revive head** consumes it, leaves the skull block, pardons the plugin's ban, and revives the player beside the skull with their remaining hearts.
- At **0 hearts** the victim drops only a **Final Head** (no Heart item). Only that Final Head or an admin can revive them; either restores the configured final/admin revive hearts.
- Old heads from earlier deaths never revive again; placing one only puts down the skull and shows a short action-bar note. Dispensers cannot use revive heads.
- Non-PvP deaths are left alone.

## Commands

Player commands (no permission needed):

| Command | Description |
| --- | --- |
| `/hearts` | Open your Hearts menu |
| `/hearts <player>` | View another player's hearts |
| `/hearts help` | Show help |

Admin commands (`headhearts.admin`, default op, console friendly):

| Command | Description |
| --- | --- |
| `/hha` | Open the admin menu |
| `/hha revive <player>` | Revive an eliminated player |
| `/hha hearts <player> get` | Show stored hearts and state |
| `/hha hearts <player> set\|add\|remove <amount>` | Change stored hearts |
| `/hha givehead <player>` | Get that player's current revive head |
| `/hha giveheart <player> [amount]` | Give Heart items to an online player |
| `/hha reload` | Reload config and messages |
| `/hha help` | Show command list |

The command is hidden from players without `headhearts.admin`, so a non-op running `/hha` sees the vanilla "Unknown or incomplete command" message.

## Permissions

| Permission | Default | Description |
| --- | --- | --- |
| `headhearts.admin` | op | Admin commands and menus |

## Configuration

`config.yml`:

- `hearts.starting`: hearts new players start with (default `10`).
- `hearts.maximum`: highest heart count (default `20`).
- `hearts.final-revive`: hearts restored by placing a Final Head (default `1`).
- `hearts.admin-revive`: hearts restored by an admin revive when the player has 0 hearts (default `1`).
- `heart-item.material`, `custom-model-data`, `glint`: appearance of the Heart drop (default `RED_DYE`, `1001`, `true`; use `-1` to disable model data).

`messages.yml` holds every message in MiniMessage format. Keep `prefix` and placeholders such as `<player>`, `<hearts>`, `<amount>`, `<max>` as provided by each key.

`data.yml` stores player state; it is generated and managed by the plugin.

## Menus

The UI is intentionally plain and small: no bold or italic text, no title/bossbar spam, and quiet dark-glass frames.

- `/hearts` — 27-slot summary with heart count, stored hearts and a short help item.
- `/hha` — 27-slot home: Eliminated, All players, Reload, Close.
- Player list — 54 slots, 45 per page, with Back / page / Next footer.
- Player detail — 27 slots: summary, Revive (only when eliminated), Give head, Back, Add/Remove heart, Give Heart.

Feedback for actions uses chat or the action bar, never titles.

## Quick two-player test

1. Start a server with two players (`Killer`, `Victim`) and op `Killer`.
2. Check `Victim` starts at 10/20 and `/hearts` opens the small menu.
3. Have `Killer` kill `Victim` in PvP: `Victim` loses a heart, drops a head and Heart, is kicked, and cannot reconnect.
4. Pick up the head and Heart; right-click the Heart to gain +1 heart (capped and kept at max).
5. Place the current head: `Victim` is unbanned and rejoins beside the skull with their remaining hearts.
6. Place an old copy of the head again: it only becomes a skull; no revive.
7. Kill `Victim` until 0 hearts: only a Final Head drops, and only that head or `/hha revive` / the admin menu can bring them back.
8. Check `/hha` menus: lists, detail buttons, Add/Remove heart, Give head, Give Heart, Reload.
9. Die to a non-PvP cause (fall, mob, `/kill`): no heart loss, no elimination.

## License

MIT — see [LICENSE](LICENSE).
