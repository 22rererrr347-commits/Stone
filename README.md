# Stone
OlEn


# Living Stone (Fabric mod for Minecraft Java 1.21.1)

Right-click a stone block with an EMPTY hand. It was hiding. Now it's your buddy.

## Build it (one time)
1. Install Java 21 (JDK) from https://adoptium.net
2. Unzip, open a terminal in this folder.
3. Windows: `gradlew.bat build`   Mac/Linux: `chmod +x gradlew && ./gradlew build`
   (first run downloads Minecraft, so give it several minutes)
4. Your mod is `build/libs/living-stone-1.0.0.jar` (not the "-sources" one).

No Java setup? Push this folder (including the hidden .github folder) to a GitHub repo,
open the Actions tab, and download `living-stone-jar` from the finished run.

## Install it
1. Run the Fabric installer for 1.21.1: https://fabricmc.net/use/installer/
2. Put Fabric API for 1.21.1 (https://modrinth.com/mod/fabric-api) and the jar above in `.minecraft/mods`.
3. Start the "fabric-loader-1.21.1" profile. Test in a new or backed-up world.

## Playing
- Works on stone, deepslate, granite, diorite, andesite and tuff.
- Press T to open chat and click your answers.
- Right-click Stanley to talk and turn things in.
- `/stone come` brings him to you. `/stone reset` starts the story over.

| Chapter | Goal |
|---|---|
| 1 | Bring 8 torches |
| 2 | Go below height 30 |
| 3 | Visit a river, beach or ocean |
| 4 | Defeat 5 monsters |
| 5 | Return to his hole and right-click him |

Side quests: give him a small flower, stargaze, meet a chicken, crouch 8 times beside him.

## Changing things
- Dialog and quests: `src/main/java/com/livingstone/Story.java`
- Bounciness and timing: `Springs.java` and `Stanley.java`
