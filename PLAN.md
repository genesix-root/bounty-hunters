# BountyHunter — Plan

## Overview
BountyHunter lets players place coin bounties on other players. Bounties on the same target merge into one total. When the target is killed by another player, the killer collects the full merged bounty and a server-wide broadcast fires with an ender dragon death sound to the killer. Vault economy is used when available; otherwise a built-in SQLite coin system is used. Bounties persist until the target is killed.

## Design Decisions

- Persistence: [x] SQLite via BaseDatabaseManager
- Player cache: [ ] Not needed (no join/quit caching required)
- GUI: [x] BasePaginatedGui (player heads for bounty list)
- Custom items: [x] Custom items/skulls (player head per bounty entry)
- LuckPerms: [ ] Standard Bukkit permissions only
- Commands: [x] SubcommandGroup
- Shadow JAR: [x] Yes (sqlite-jdbc runtime dep)
- NPC integration: [ ] None
- Floating text: [ ] None
- Custom mob AI: [ ] None
- Economy: Vault soft-dep (compileOnly); VaultEconomyProvider isolated in its own class to avoid class-loading issues when Vault is absent

## Features

### Place Bounty — /bounty set <player> <amount>
- Deducts amount + tax from placer's balance; merges into target's existing bounty
- Notifies target they have a bounty placed on them
- Requires bounty.set permission

### List Bounties — /bounty list
- Opens paginated GUI (54-slot chest, 45 content slots)
- Each slot: player head of target, display name = target name, lore = amount + placer count
- Clicking a head in the GUI shows details (target, total amount, how many placers) in chat
- Requires bounty.list

### Top Hunters — /bounty top
- Sends chat message listing top 5 hunters by total_collected
- No GUI, plain chat message
- Requires bounty.top

### Check Bounty — /bounty check <player>
- Shows current bounty total on the named player (0 if none)
- No permission gate (all players)

### Balance — /bounty balance
- Shows current coin balance (fallback economy only; if Vault present, shows Vault balance)
- No permission gate (all players)

### Kill Event
- EntityDeathEvent: if killed by player, check if target has bounty
- Award full bounty to killer, remove bounty row, update hunter_stats
- Broadcast server-wide message with killer and victim names and amount
- Play ENTITY_ENDER_DRAGON_DEATH sound to killer at max volume
- Guard: skip if either entity has NPC metadata

## Data & Persistence

### bounties table
```sql
CREATE TABLE IF NOT EXISTS bounties (
  target_uuid TEXT NOT NULL PRIMARY KEY,
  target_name TEXT NOT NULL,
  total_amount LONG NOT NULL DEFAULT 0,
  bounty_count INTEGER NOT NULL DEFAULT 0
)
```

### hunter_stats table
```sql
CREATE TABLE IF NOT EXISTS hunter_stats (
  hunter_uuid TEXT NOT NULL PRIMARY KEY,
  hunter_name TEXT NOT NULL,
  total_collected LONG NOT NULL DEFAULT 0,
  bounties_claimed INTEGER NOT NULL DEFAULT 0
)
```

### coin_balances table (fallback economy only)
```sql
CREATE TABLE IF NOT EXISTS coin_balances (
  player_uuid TEXT NOT NULL PRIMARY KEY,
  balance LONG NOT NULL DEFAULT 0
)
```

## Player Lifecycle
- No join/quit caching required.
- New players in fallback economy start with 0 coins (row inserted on first balance check/deposit).

## Threading & Scheduling
- All DB reads: readOnlyAsync
- All DB writes: transactionAsync
- No repeating tasks needed
- Kill event: capture UUIDs and names on main thread, then transactionAsync

## Configuration

| Key | Type | Default | Description |
|-----|------|---------|-------------|
| minimum-bounty-amount | int | 100 | Minimum coins per bounty placement |
| maximum-bounty-amount | int | 100000 | Maximum coins per bounty placement |
| bounty-tax-percentage | double | 0.0 | % deducted from amount at placement |
| allow-self-bounties | boolean | false | Allow players to place bounty on themselves |

## Messages

| Key | Default | Placeholders |
|-----|---------|-------------|
| messages.prefix | `<gray>[<gold>BountyHunter</gold>]</gray> ` | |
| messages.bounty-set | `<green>Placed a bounty of <gold>{amount}</gold> coins on <white>{target}</white>!` | {amount}, {target} |
| messages.bounty-set-tax | `<green>Placed bounty of <gold>{amount}</gold> coins on <white>{target}</white>. Tax: <red>{tax}</red> coins.` | {amount}, {target}, {tax} |
| messages.bounty-notified | `<yellow>A bounty of <gold>{amount}</gold> coins has been placed on you by <white>{placer}</white>!` | {amount}, {placer} |
| messages.bounty-collected | `<green>You collected a bounty of <gold>{amount}</gold> coins by killing <white>{target}</white>!` | {amount}, {target} |
| messages.bounty-broadcast | `<gold><bold>BOUNTY CLAIMED!</bold></gold> <white>{killer}</white> <gray>eliminated</gray> <white>{target}</white> <gray>and claimed</gray> <gold>{amount}</gold> <gray>coins!` | {killer}, {target}, {amount} |
| messages.no-bounty | `<yellow>{target} has no active bounty.` | {target} |
| messages.bounty-check | `<yellow>{target} has a bounty of <gold>{amount}</gold> coins.` | {target}, {amount} |
| messages.balance | `<yellow>Your balance: <gold>{balance}</gold> coins.` | {balance} |
| messages.insufficient-funds | `<red>Insufficient funds. You need <gold>{amount}</gold> coins but have <gold>{balance}</gold>.` | {amount}, {balance} |
| messages.min-bounty | `<red>Minimum bounty is <gold>{min}</gold> coins.` | {min} |
| messages.max-bounty | `<red>Maximum bounty is <gold>{max}</gold> coins.` | {max} |
| messages.self-bounty-denied | `<red>You cannot place a bounty on yourself.` | |
| messages.player-not-found | `<red>Player <white>{player}</white> not found.` | {player} |
| messages.top-header | `<gold><bold>Top Bounty Hunters:</bold></gold>` | |
| messages.top-entry | `<gray>{rank}. <white>{hunter}</white> - <gold>{amount}</gold> coins collected` | {rank}, {hunter}, {amount} |
| messages.top-empty | `<yellow>No bounty hunters yet.` | |
| messages.bounty-list-empty | `<yellow>There are no active bounties.` | |
| messages.no-permission | `<red>You don't have permission to use this command.` | |
| messages.must-be-player | `<red>This command can only be used by players.` | |
| messages.invalid-amount | `<red>Invalid amount. Please enter a positive number.` | |
| messages.gui-title | `Active Bounties` | |
| messages.gui-click-info | `<yellow>{target}: <gold>{amount}</gold> coins | <gray>{count} placer(s)` | {target}, {amount}, {count} |

## Permissions

| Node | Default | Description |
|------|---------|-------------|
| bounty.set | true | Place a bounty on a player |
| bounty.list | true | View the bounty list GUI |
| bounty.top | true | View top bounty hunters |
| bounty.check | true | Check bounty on a player |
| bounty.balance | true | Check your coin balance |
| bounty.admin | op | Admin override commands |

## Edge Cases
- Self-bounty: denied unless allow-self-bounties=true
- Target is offline: allowed (UUID lookup via Bukkit.getOfflinePlayer)
- Placer has insufficient funds: deny with message
- Amount below min or above max: deny with message
- Tax rounds down (long arithmetic)
- Vault present but no economy provider: fall back to SQLite coins, log warning
- Kill event: if bounty == 0 (no bounty exists), skip award
- Kill event: skip Citizens NPC entities (hasMetadata("NPC"))
- Fallback balance GUI shows balance command; if Vault, balance command delegates to Vault
- /bounty check on unknown player: show "no bounty" (0)
- Vault economy class isolated in VaultEconomyProvider.java — never imported in main class or listeners

## Class Structure

| Class | Package | Extends | Purpose |
|-------|---------|---------|---------|
| BountyHunter | bountyhunter | AbstractGenesixPlugin | Plugin entry point; setup/teardown |
| BountyConfig | bountyhunter | BaseConfigManager | Config keys, typed getters, message helpers |
| BountyDatabase | bountyhunter | BaseDatabaseManager | All SQL; bounties, hunter_stats, coin_balances tables |
| BountyManager | bountyhunter | — | Business logic: place bounty, collect bounty, balance ops |
| BountyCommand | bountyhunter | SubcommandGroup | /bounty dispatch root |
| SetSubcommand | bountyhunter | BaseCommand | /bounty set <player> <amount> |
| ListSubcommand | bountyhunter | BaseCommand | /bounty list — opens GUI |
| TopSubcommand | bountyhunter | BaseCommand | /bounty top |
| CheckSubcommand | bountyhunter | BaseCommand | /bounty check <player> |
| BalanceSubcommand | bountyhunter | BaseCommand | /bounty balance |
| BountyListGui | bountyhunter | BasePaginatedGui<BountyEntry> | Paginated bounty list with player heads |
| BountyEntry | bountyhunter | record | Data record: targetUuid, targetName, totalAmount, bountyCount |
| BountyKillListener | bountyhunter | Listener | EntityDeathEvent handler |
| VaultEconomyProvider | bountyhunter | — | Isolated Vault hook; only loaded when Vault present |
| EconomyProvider | bountyhunter | interface | Abstraction over Vault vs built-in economy |

## Implementation Rules
- VaultEconomyProvider must never be imported or referenced in any unconditionally-loaded class
- EconomyProvider interface is the only economy type used in BountyManager/commands
- BountyManager holds the EconomyProvider reference (set to VaultEconomyProvider or built-in)
- Tax is computed as: taxAmount = (long)(amount * taxPct / 100.0); net = amount - taxAmount; placer pays amount (full), gets net credited to target's bounty
- Wait — re-read: "deducted at placement and removed from economy". So placer pays `amount`, target bounty increases by `amount - tax`. Tax is burned.
- All DB ops use named methods on BountyDatabase, no SQL in commands/listeners
- Skull owner is set via SkullMeta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid))
- GUI opens with openAsync(player)
- /bounty balance with Vault: calls economy.getBalance(player)
- Fallback balance stored in coin_balances table; new players start at 0
