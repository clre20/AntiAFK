# AntiAFK

AntiAFK 是一款 Paper 26.1 以上的區域掛機管理插件。管理員可以用空手右鍵選取範圍，為每個範圍設定「可掛機」或「禁止掛機」，再搭配世界預設值，自由組合出「只有這裡能掛機」或「只有這裡不能掛機」的規則。玩家在禁止掛機的地方閒置過久，會先收到預警，仍不活動則自動以控制台身分執行你設定的指令（踢出、傳送、廣播等）。


> **版本檢查提示**：若伺服器有安裝 [HttpHub](https://github.com/clre20/HttpHub)，本插件自動由 HttpHub 集中處理版本檢查與管理員登入通知，避免各插件自開連線與背景執行緒。

## 功能特性

* **範圍 + 世界預設的雙層規則**：
  * 每個世界有一個預設值（可掛機 / 禁止掛機），沒有被任何範圍覆蓋的地方套用世界預設。
  * 每個範圍只設定「範圍內」可掛或不可掛，可建立多個範圍。
  * 範圍重疊時依「優先度」決定，數字大的優先。
  * 例：世界預設禁止掛機，A 區設可掛、B 區設禁止 → A 可掛、B 不可掛、其他地方不可掛。
* **防掛機機的判定方式**（與 [OnlineReward](https://github.com/clre20/OnlineReward) 相同的算法）：
  * 算在玩：按鍵改變（走、跳、蹲、衝刺）、點背包或容器裡的物品；聊天、打指令、轉視角可在 `config.yml` 選擇是否算。
  * 不算：被水流沖、墜落、被推、騎乘、空中揮手、點方塊或實體；掛機池與墜落機關無效。
  * 轉視角開啟時，要累積轉動 30 度以上才算一次，在水裡、墜落、騎乘、剛傳送後的轉動仍然不算。
  * **傳送防護**：抓「巨集定時打 `/home`、`/warp`、`/tp` 或點選單傳送」來假裝在玩。傳送前幾秒內那一串打指令、點背包、聊天都不算，剛傳送到的位置也不算新地方。
  * **可疑分數**：把多個訊號合成 0~100 分（位置可疑度 × 動作機械度），達到門檻就算掛機。抓得到機關＋連點器、重複播放錄好的操作、同一個巨集同步控制多個分身；在很多不同方塊上挖、放、攻擊會降低分數，種田、蓋房子的人不會被誤判。
  * **門檻浮動**：每位玩家每一輪的掛機時間、分數門檻、指令冷卻都會隨機浮動，巨集抓不到確切的門檻。
  * **抽查**：分數可疑時，先要求玩家在時限內做一個隨機動作（蹲兩下、跳兩下、抬頭、低頭），做到就算真人，做不到才預警。
  * 玩家看不到判定依據；管理員用 `/antiafk check <玩家>` 可以看到每一項數值與同步的對象。
* **指令冷卻**：
  * 在 `config.yml` 列出指令與基本秒數（預設 5 秒），用過後要等冷卻結束才能再用，冷卻中會提示剩幾秒。
  * 連續使用會越等越久（預設 5、10、20、40… 秒，最多 300 秒）；停用一段時間就恢復，偶爾使用的玩家不受影響，被擋下的嘗試也不會加長冷卻。
  * 自動對應前綴與別名（設定 `home`，打 `/essentials:home`、`/ehome` 也算）。
  * 擁有 `antiafk.cooldown.bypass` 權限者不受限制。
* **兩階段處置**：
  * 閒置達設定時間（預設 5 分鐘）→ 標題 + 聊天預警。
  * 預警後再過設定時間（預設 1 分鐘）仍在掛機 → 執行動作組的指令。
  * 預警期間恢復活動會自動取消；可選擇持續掛機時每隔一段時間重複執行。
  * 預警後走進可掛機區只會暫停倒數，回來後接著算，無法用「快被處置就回家、再回來」重新計時。
* **動作組（Action Profiles）**：
  * 在 `config.yml` 自訂多組指令，每個範圍可指定使用哪一組。
  * 支援變數 `%player%`、`%uuid%`、`%region%`、`%world%`。
  * 玩家名稱含有特殊字元時，`%player%` 會自動改用 UUID，防止指令注入。
* **空手右鍵選取**：
  * `/antiafk select` 進入選取模式後，空手右鍵點方塊輪流設定點 1、點 2，不需要額外工具。
  * 選取時會取消原本的互動，不會順便開箱子或按按鈕；不在選取模式時完全不影響遊戲。
* **箱子 UI 管理介面**：
  * 列出所有範圍，左鍵即可切換模式、調整優先度、切換動作組、調整掛機時間、傳送、刪除（需二次確認）。
  * 可直接切換目前世界的預設值與選取模式。
  * 只接受左鍵，Shift、右鍵、拖曳一律無效；介面帶有 `AntiAFKHolder` 簽署，方便其他插件辨識。
* **效能與資料安全**：
  * 事件處理皆為 O(1)，判定集中在每秒一次的排程中。
  * 範圍資料全部存在記憶體，變更後定時非同步批次寫入 `regions.yml`，關服時同步存檔。
  * 不持有 Player / World 實例，玩家離線時立即清除快取。
* **設定檔自動補齊**：
  * `config.yml` 與 `messages.yml` 缺少的項目會在啟動與重載時自動補上，保留原本的值。
  * 所有顯示文字都在 `messages.yml`，支援 `&` 色碼。
* **檢查更新**：
  * 啟動時以非同步方式向 GitHub Releases 檢查更新，結果快取 10 分鐘，不會定時輪詢。
  * 具備 `antiafk.version` 權限的管理員登入 3 秒後會收到新版本提醒，兩項功能都可在 `config.yml` 的 `update-checker` 關閉。

## 指令與權限

本插件主指令為 `/antiafk`。

| 指令 | 說明 | 執行端 | 權限節點 | 預設 |
| :--- | :--- | :--- | :--- | :--- |
| `/antiafk help` | 顯示指令說明 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk select` | 切換選取模式（空手右鍵點方塊） | 僅限玩家 | `antiafk.admin` | OP |
| `/antiafk create <名稱> <allow\|deny> [優先度]` | 用選取的兩點建立範圍 | 僅限玩家 | `antiafk.admin` | OP |
| `/antiafk delete <名稱>` | 刪除範圍 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk set <名稱> mode <allow\|deny>` | 修改範圍模式 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk set <名稱> priority <數字>` | 修改優先度（-1000 ~ 1000） | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk set <名稱> time <秒數\|default>` | 修改此範圍的掛機時間（10 ~ 86400） | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk set <名稱> profile <動作組\|default>` | 指定此範圍的動作組 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk list` | 列出所有範圍 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk info <名稱>` | 查看範圍資訊 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk tp <名稱>` | 傳送到範圍中心地表 | 僅限玩家 | `antiafk.admin` | OP |
| `/antiafk world <allow\|deny\|reset> [世界]` | 設定世界預設值（reset 改回 `config.yml` 的 `worlds.default-mode`） | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk check [玩家]` | 查看玩家所在位置的判定、閒置秒數、是否豁免與行為偵測數值 | 遊戲內 / 控制台 | `antiafk.admin` | OP |
| `/antiafk gui` | 開啟箱子 UI 管理介面 | 僅限玩家 | `antiafk.admin` | OP |
| `/antiafk reload` | 重新載入 `config.yml` 與 `messages.yml` | 遊戲內 / 控制台 | `antiafk.reload` | OP |
| `/antiafk version` | 檢查更新 | 遊戲內 / 控制台 | `antiafk.version` | OP |
| — | 不受掛機限制 | — | `antiafk.bypass` | OP |
| — | 不受指令冷卻限制 | — | `antiafk.cooldown.bypass` | OP |

> 指令別名：`/aafk` 等同 `/antiafk`。
>
> `antiafk.*` 包含以上所有權限。OP 預設擁有 `antiafk.bypass` 與 `antiafk.cooldown.bypass`，測試掛機或冷卻效果時請用非 OP 帳號，或用權限插件拿掉該權限。

## 使用範例

### 1. 整個世界禁止掛機，只開放掛機區
1. 把世界預設設為禁止掛機：
   ```bash
   /antiafk world deny
   ```
2. 進入選取模式，空手右鍵點掛機區的兩個對角方塊：
   ```bash
   /antiafk select
   ```
3. 建立可掛機的範圍：
   ```bash
   /antiafk create afk_room allow
   ```

### 2. 整個世界可掛機，只有某區禁止
```bash
/antiafk world allow
/antiafk select
/antiafk create boss_arena deny
```

### 3. 大範圍可掛，裡面一小塊不行（重疊）
```bash
/antiafk create town allow 0
/antiafk create town_shop deny 10
```
`town_shop` 優先度較高，所以商店內禁止掛機，城鎮其他地方可以掛機。

### 4. 自訂動作組
在 `config.yml` 新增：
```yaml
actions:
  profiles:
    to_spawn:
      commands:
        - "minecraft:tp %player% 0 80 0"
        - "tellraw %player% {\"text\":\"你因掛機被傳送回重生點\"}"
      repeat-interval: 0
```
重載後指定給範圍：
```bash
/antiafk reload
/antiafk set boss_arena profile to_spawn
```

## 設定檔

| 欄位 | 說明 | 預設 |
| :--- | :--- | :--- |
| `afk.afk-time` | 閒置多少秒後預警 | `300` |
| `afk.action-delay` | 預警後再過多少秒執行指令 | `60` |
| `afk.check-interval-ticks` | 檢查頻率（tick） | `20` |
| `afk.count-looking` / `afk.look-threshold` | 轉視角是否算活動 / 累積轉幾度算一次 | `false` / `30` |
| `afk.count-chat` / `afk.count-commands` | 聊天 / 指令是否算活動 | `true` / `false` |
| `afk.teleport-guard.enabled` / `window-seconds` | 傳送防護開關 / 傳送前幾秒內的動作不算 | `true` / `5` |
| `afk.time-jitter` | 掛機時間每輪隨機浮動 ±% | `20` |
| `afk.pattern-detection.score-threshold` / `score-jitter` | 可疑分數門檻 / 每輪浮動 | `60` / `10` |
| `afk.challenge.enabled` / `timeout-seconds` | 抽查開關 / 時限 | `true` / `30` |
| `afk.warning.title` / `chat` / `cancel-message` | 預警標題、預警訊息、取消訊息 | `true` |
| `worlds.default-mode` | 沒設定過的世界的預設值 | `allow` |
| `regions.max-per-world` | 每個世界的範圍上限 | `100` |
| `regions.auto-save-seconds` | 範圍資料寫入間隔 | `60` |
| `gui.time-step` | GUI 每次加減的秒數 | `30` |
| `actions.default-profile` | 預設動作組 | `default` |
| `command-cooldown.enabled` | 指令冷卻開關 | `true` |
| `command-cooldown.multiplier` / `max-seconds` / `grace-seconds` | 連續使用時的倍數 / 最長冷卻 / 幾秒內再用算連續 | `2.0` / `300` / `30` |
| `command-cooldown.jitter` | 每次冷卻隨機浮動 ±% | `20` |
| `command-cooldown.commands` | 指令名稱: 基本冷卻秒數 | `home: 5` 等 |
| `update-checker.check-on-startup` | 啟動時檢查更新 | `true` |
| `update-checker.notify-on-join` | 管理員登入提醒 | `true` |

範圍與世界預設值儲存在 `plugins/AntiAFK/regions.yml`，請用指令或 GUI 修改。

---

# AntiAFK

AntiAFK is a region-based AFK control plugin for Paper 26.1+. Admins select areas by right-clicking blocks with an empty hand, mark each area as "AFK allowed" or "AFK denied", and combine them with a per-world default to build rules such as "AFK only here" or "no AFK only here". Players who idle too long where AFK is denied first get a warning; if they stay inactive, the plugin runs your commands as the console (kick, teleport, broadcast and so on).

> **Update Checker**: When [HttpHub](https://github.com/clre20/HttpHub) is installed, update checks and admin join notices are handled centrally by HttpHub, so each plugin doesn't open its own connections and background threads.

## Features

* **Two-layer rules: regions + world default**:
  * Each world has a default mode (allow / deny) that applies anywhere not covered by a region.
  * Each region only defines whether AFK is allowed inside it; you can create as many as you need.
  * Overlapping regions are resolved by priority — the higher number wins.
  * Example: world default deny, region A allow, region B deny → A allowed, B denied, everywhere else denied.
* **AFK-machine-proof detection** (same algorithm as [OnlineReward](https://github.com/clre20/OnlineReward)):
  * Counts as playing: key input changes (move, jump, sneak, sprint) and clicking items in inventories; chat, commands and camera movement are optional.
  * Doesn't count: being carried by water, falling, being pushed, riding, swinging at air, clicking blocks or entities.
  * With camera movement enabled, it must add up to 30° to count, and turning while in water, falling, riding or right after a teleport still doesn't count.
  * **Teleport guard**: catches macros that run `/home`, `/warp`, `/tp` or click teleport menus on a timer. The commands, clicks and chat right before a teleport don't count, and the place you land doesn't count as a new location.
  * **Suspicion score**: several signals combine into a 0–100 score (location × mechanical). It catches machine + auto-clicker setups, replayed recorded inputs, and one macro driving several alts in sync; interacting with many different blocks lowers it, so farmers and builders aren't flagged.
  * **Randomized thresholds**: each player's AFK time, score threshold and command cooldowns vary randomly every round, so macros can't time around them.
  * **Spot checks**: when the score is suspicious, the player is first asked to do a random action (sneak twice, jump twice, look up, look down) within a time limit; only failing leads to a warning.
  * Players never see why; admins see every value and the synced partner with `/antiafk check <player>`.
* **Command cooldowns**:
  * List commands and base seconds in `config.yml` (5 by default); after use, the command is blocked until the cooldown ends.
  * Repeated use escalates the cooldown (5, 10, 20, 40… seconds by default, up to 300); it resets after a break, so occasional users are unaffected, and blocked attempts don't extend it.
  * Namespaces and aliases are matched (`home` also covers `/essentials:home` and `/ehome`).
  * Players with `antiafk.cooldown.bypass` are exempt.
* **Two-stage handling**:
  * Idle for the configured time (5 minutes by default) → title + chat warning.
  * Still idle after the action delay (1 minute by default) → the action profile's commands run.
  * Activity during the warning cancels it; commands can optionally repeat while the player stays idle.
  * Entering an allowed area after a warning only pauses the countdown; it resumes on return, so hopping home and back doesn't reset it.
* **Action profiles**:
  * Define multiple command sets in `config.yml` and assign one per region.
  * Placeholders: `%player%`, `%uuid%`, `%region%`, `%world%`.
  * If a player name contains unusual characters, `%player%` falls back to the UUID to prevent command injection.
* **Empty-hand selection**:
  * After `/antiafk select`, right-click blocks with an empty hand to set point 1 and point 2 — no extra tools needed.
  * The original interaction is cancelled while selecting; outside selection mode gameplay is unaffected.
* **Chest GUI**:
  * Lists every region; left-click to toggle mode, change priority, cycle action profile, adjust AFK time, teleport, or delete (with confirmation).
  * Toggle the current world's default and selection mode directly from the GUI.
  * Left-click only; Shift, right-click, and drag do nothing. Inventories carry an `AntiAFKHolder` signature for other plugins to identify.
* **Performance & data safety**:
  * All event handlers are O(1); detection runs in a single once-per-second task.
  * Region data lives in memory and is written to `regions.yml` asynchronously in batches, plus a synchronous save on shutdown.
  * No Player / World instances are held; caches are cleared when players quit.
* **Auto-completing config files**:
  * Missing keys in `config.yml` and `messages.yml` are added on startup and reload while keeping existing values.
  * All displayed text lives in `messages.yml` with `&` color code support.
* **Update checker**:
  * Checks GitHub Releases asynchronously on startup; results are cached for 10 minutes with no polling.
  * Admins with `antiafk.version` are notified 3 seconds after joining; both features can be disabled under `update-checker`.

## Commands & Permissions

The primary command for this plugin is `/antiafk`.

| Command | Description | Executor | Permission Node | Default |
| :--- | :--- | :--- | :--- | :--- |
| `/antiafk help` | Show command help | In-game / Console | `antiafk.admin` | OP |
| `/antiafk select` | Toggle selection mode (empty-hand right-click) | Player only | `antiafk.admin` | OP |
| `/antiafk create <name> <allow\|deny> [priority]` | Create a region from the two selected points | Player only | `antiafk.admin` | OP |
| `/antiafk delete <name>` | Delete a region | In-game / Console | `antiafk.admin` | OP |
| `/antiafk set <name> mode <allow\|deny>` | Change region mode | In-game / Console | `antiafk.admin` | OP |
| `/antiafk set <name> priority <number>` | Change priority (-1000 to 1000) | In-game / Console | `antiafk.admin` | OP |
| `/antiafk set <name> time <seconds\|default>` | Change the region's AFK time (10 to 86400) | In-game / Console | `antiafk.admin` | OP |
| `/antiafk set <name> profile <profile\|default>` | Assign an action profile | In-game / Console | `antiafk.admin` | OP |
| `/antiafk list` | List all regions | In-game / Console | `antiafk.admin` | OP |
| `/antiafk info <name>` | Show region details | In-game / Console | `antiafk.admin` | OP |
| `/antiafk tp <name>` | Teleport to the surface at the region center | Player only | `antiafk.admin` | OP |
| `/antiafk world <allow\|deny\|reset> [world]` | Set a world's default (reset returns to `worlds.default-mode`) | In-game / Console | `antiafk.admin` | OP |
| `/antiafk check [player]` | Show a player's zone result, idle seconds, bypass status, and pattern detection values | In-game / Console | `antiafk.admin` | OP |
| `/antiafk gui` | Open the chest GUI | Player only | `antiafk.admin` | OP |
| `/antiafk reload` | Reload `config.yml` and `messages.yml` | In-game / Console | `antiafk.reload` | OP |
| `/antiafk version` | Check for updates | In-game / Console | `antiafk.version` | OP |
| — | Exempt from AFK rules | — | `antiafk.bypass` | OP |
| — | Exempt from command cooldowns | — | `antiafk.cooldown.bypass` | OP |

> Command Alias: `/aafk` is an alias for `/antiafk`.
>
> `antiafk.*` grants every permission above. OPs have `antiafk.bypass` and `antiafk.cooldown.bypass` by default — test with a non-OP account or remove that permission with a permissions plugin.

## Usage Examples

### 1. No AFK anywhere in the world except the AFK room
1. Set the world default to deny:
   ```bash
   /antiafk world deny
   ```
2. Enter selection mode and right-click two opposite corner blocks of the AFK room with an empty hand:
   ```bash
   /antiafk select
   ```
3. Create an AFK-allowed region:
   ```bash
   /antiafk create afk_room allow
   ```

### 2. AFK allowed everywhere except one area
```bash
/antiafk world allow
/antiafk select
/antiafk create boss_arena deny
```

### 3. A large allowed area with a small denied area inside (overlap)
```bash
/antiafk create town allow 0
/antiafk create town_shop deny 10
```
`town_shop` has the higher priority, so AFK is denied in the shop and allowed in the rest of the town.

### 4. Custom action profile
Add to `config.yml`:
```yaml
actions:
  profiles:
    to_spawn:
      commands:
        - "minecraft:tp %player% 0 80 0"
        - "tellraw %player% {\"text\":\"You were sent back to spawn for being AFK\"}"
      repeat-interval: 0
```
Reload and assign it to a region:
```bash
/antiafk reload
/antiafk set boss_arena profile to_spawn
```

## Configuration

| Key | Description | Default |
| :--- | :--- | :--- |
| `afk.afk-time` | Seconds idle before the warning | `300` |
| `afk.action-delay` | Seconds after the warning before commands run | `60` |
| `afk.check-interval-ticks` | Check frequency (ticks) | `20` |
| `afk.count-looking` / `afk.look-threshold` | Whether camera movement counts / degrees per count | `false` / `30` |
| `afk.count-chat` / `afk.count-commands` | Whether chat / commands count as activity | `true` / `false` |
| `afk.teleport-guard.enabled` / `window-seconds` | Teleport guard / seconds before a teleport that don't count | `true` / `5` |
| `afk.time-jitter` | Random ±% applied to the AFK time each round | `20` |
| `afk.pattern-detection.score-threshold` / `score-jitter` | Suspicion score threshold / random offset per round | `60` / `10` |
| `afk.challenge.enabled` / `timeout-seconds` | Spot checks / time limit | `true` / `30` |
| `afk.warning.title` / `chat` / `cancel-message` | Warning title, warning message, cancel message | `true` |
| `worlds.default-mode` | Default for worlds that were never set | `allow` |
| `regions.max-per-world` | Max regions per world | `100` |
| `regions.auto-save-seconds` | Region data write interval | `60` |
| `gui.time-step` | Seconds added or removed per GUI click | `30` |
| `actions.default-profile` | Default action profile | `default` |
| `command-cooldown.enabled` | Command cooldown switch | `true` |
| `command-cooldown.multiplier` / `max-seconds` / `grace-seconds` | Escalation factor / longest cooldown / seconds after a cooldown that still count as repeated use | `2.0` / `300` / `30` |
| `command-cooldown.jitter` | Random ±% applied to each cooldown | `20` |
| `command-cooldown.commands` | Command name: base cooldown seconds | `home: 5`, … |
| `update-checker.check-on-startup` | Check for updates on startup | `true` |
| `update-checker.notify-on-join` | Notify admins on join | `true` |

Regions and world defaults are stored in `plugins/AntiAFK/regions.yml`; change them with commands or the GUI.
