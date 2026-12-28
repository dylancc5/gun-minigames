# Gun Minigames: how to join

You need Minecraft Java Edition and the file `Gun-Minigames.zip`.

## Set up (once, about 10 minutes)

1. Install Prism Launcher from https://prismlauncher.org and sign in with your Microsoft account.
2. Click **Add Instance**, then **Import**, and choose `Gun-Minigames.zip`.
3. Launch it. The first launch downloads the mods.

**Updates:** press Play. The game updates itself before it starts.

**Played before?** This is a new instance. To keep your key bindings and video settings, close Minecraft, right-click the old instance, click **Folder**, and copy `minecraft/options.txt` into the same place in the new one. Then delete the old instance.

## Join a game

**Same Wi-Fi as the host:** click **Multiplayer**. The world appears at the bottom of the list after a few seconds.

**Anywhere else, once:**

1. Install Tailscale from https://tailscale.com/download and sign in with any account.
2. Open the invite link from the host and accept it.
3. In Minecraft, click **Multiplayer → Add Server** and enter the address from the host. It never changes.

After that, turn Tailscale on and join from the server list. You can only reach the game, nothing else on the host's computer.

**If Tailscale doesn't work:** ask the host for the public address and paste it into **Direct Connection**. It is new every time.

**Lag:** hold Tab to see everyone's delay. The higher it is, the longer a shot straight out of a sprint takes, and the further you have to aim ahead of a running player. If yours is high, use a cable or sit closer to the router, and stop downloads.

## Play

Right-click a booth in the lobby, or the compass, to pick a mode. Everyone votes on the map and an optional twist, then the match starts. Closed the vote, sat out or just joined? Right-click the compass again.

After a match, the button in the middle of the lobby and the clock next to your compass start the same mode again.

| Mode | How to win |
|---|---|
| Battle royale | Be the last one alive. Steer your glide, loot chests, stay inside the storm. Guards with swords stand at supply drops and at three camps (orange on the map); turn them off on the vote screen. |
| Team deathmatch | First team to 15 kills, or the team ahead after 5 minutes. Ask for a side on the vote screen. Everyone's outline flashes through walls every 8 seconds, and when they shoot without a silencer. |
| Free for all | First to 15 kills, or the most after 5 minutes. Vote for picking a loadout each respawn, or the same gun for everyone, changing every minute. |
| Gun game | Every kill gives you the next gun and full health. After 20 guns, finish with a knife kill. Outlines work as in team deathmatch. |
| King of the hill | A second alone inside the ring is a point; with two players in it nobody scores. The ring moves every minute. First to 60, or the most after 5 minutes. |
| One in the chamber | One bullet and nothing else. Any hit kills. A kill gives you a bullet at once; an empty gun gets one after 7 seconds. First to 15, or the most after 5 minutes. |
| Kill confirm | Everyone for themselves. The dead drop a tag, and anyone can take it: it gives you full health, ammo and gadgets. Die and you drop all of yours. First to hold 10, or the most after 5 minutes. |
| Blackout | Everyone for themselves in a pitch-black hall, all with the same rifle. Its scope shows bodies glowing. It runs for 7 seconds, then recharges while lowered; the green bar shows what is left. Firing lights you up. You have one flare. A kill gives you full health and ammo. First to 15, or the most after 5 minutes. |
| 1v1 challenge | Right-click a player in the lobby, or pick one from the compass menu. Add a twist if you like. After the match, the clock asks for a rematch. |

In team deathmatch, free for all and king of the hill, the dead leave a star. It gives you full health, ammo and gadgets.

**Explosives only** gives everyone a rocket launcher and a grenade launcher. **Melee only** gives everyone a knife; in battle royale, chests hold blades. In both you pick your gadget before you respawn.

The shooting range is the booth behind you when you arrive in the lobby, or the target in the compass menu. Its own compass picks guns and attachments and starts the 60-second challenge: 100 points for a target, 150 with a headshot. Everyone gets the same gun, and it changes every day. The best five scores are on the lobby wall.

| Control | Default |
|---|---|
| Shoot / aim | Left / right mouse |
| Reload | R |
| Fire mode | G |
| Open a chest | Right-click |
| Sprint | Tap your sprint key once; it lasts until you let go of W |
| Slide | Shift while sprinting, or just before you land |
| Whole map | Hold M |
| Scores, your guns, next gun, delay | Hold Tab |
| Skip the kill cam | X |
| Change who you spectate | Left / right mouse |
| Free camera while spectating | Shift |

In both deathmatches and king of the hill, health doesn't come back by itself. Dead players leave a star for 10 seconds: touch it for full health, ammo and gadgets.

In battle royale the blue bar above your hotbar is your shield. Small and Big Shields from chests fill it, and it blocks damage from players but not from the storm or falls.

A mark near the edge of the screen points to where a shot came from: white for shots within 60 blocks, red when you're hit. The top is straight ahead, the bottom is behind you. A silencer hides you until you hit someone.

The round map shows your teammates, and a red dot for 2 seconds when an enemy fires without a silencer.

Pearls come back: you have two, each takes 20 seconds to recharge, and a throw costs 2.5 hearts.

You can change every key under **Options → Controls → Key Binds**.

---

## For the host

1. In Prism, launch **Gun Minigames** and open the **Gun Minigames** world.
2. Press **Esc → Open to LAN → Start LAN World**. The port is always 25565.
3. If macOS asks whether Java may accept incoming connections, click **Allow**.

**Friends on other networks**

- Send each friend their own invite: in the Tailscale admin page, open this laptop's **⋯ → Share**. Links expire after 30 days.
- Their address is this laptop's Tailscale address, then `:25565`.
- Backup without Tailscale: turn on **Public address** in the Open to LAN screen, then send the address from chat. Anyone who has it can try to join, so only send it to friends. It is off again the next time you start the game.

**Everything else**

- `/games cancel` stops the current match or vote.
- Settings are in `config/gungames.json` inside the instance folder.
- Match logs are in `gungames-logs`. `python3 tools/balance.py` in the project folder summarises them, including everyone's delay.
- New version for everyone: `python3 tools/release.py 0.7.1 "what changed"`. Go back with `--rollback 0.7.0`.
