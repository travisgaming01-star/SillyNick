# SillyNick
Nicknames + skins for Paper 1.21.x that work with TAB.

## Commands
| Command | Does |
|---|---|
| `/nick <name>` / `/nick off` | Change / remove your nickname (supports `&a` and `&#rrggbb` with `sillynick.nick.color`) |
| `/nick <player> <name\|off>` | Nick someone else (`sillynick.nick.others`) |
| `/skin <playername>` / `/skin off` | Wear another player's skin / reset |
| `/skin <player> <skin\|off>` | Set someone else's skin (`sillynick.skin.others`) |
| `/identity <name>` / `/identity off` | Become someone in one step: nick + skin + join/leave messages (e.g. `/identity judenem`) |
| `/joinmsg <text\|none\|off>` / `/quitmsg ...` | Custom join/leave message. `{nick}` and `{name}` work; `none` hides it |
| `/realname <nick>` | Who is behind a nick |
| `/sillynick reload` | Reload config |

## TAB
* Tab list: your nick replaces only the NAME part, so your TAB prefix/suffix stays.
* Above your head: TAB must have **unlimited name tags** enabled (`unlimited-nametag-mode.enabled: true` in TAB's config.yml). Vanilla name tags are tied to your real profile name and cannot be renamed without breaking TAB's prefixes.
* Config-only alternative: PlaceholderAPI is supported. Use `%sillynick_name%` (nick or real name) in TAB, e.g. `customtabname: "%sillynick_name%"`.
* After `/tab reload`, nicks are re-applied automatically within 5 seconds.

## Join messages
If a player has a nick, their join/leave message uses the nick automatically. If TAB's own join/quit message feature is enabled it can override this - turn that off in TAB.

## Notes
* Skins are fetched from Mojang by name (server needs internet). Your own skin updates for you after a relog; other players see it right away.
* Nicks and skins are saved in `plugins/SillyNick/data.yml` and re-applied on join.

## Build
`mvn clean package` -> `target/SillyNick-1.0.0.jar`. Or push this folder to GitHub: the included Actions workflow builds the jar and you download it from the Actions tab.
