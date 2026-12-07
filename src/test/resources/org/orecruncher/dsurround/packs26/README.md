The config files and `sounds.json` of the 26.x line's two resource packs (`packs/` in
https://github.com/OreCruncher/DynamicSurroundingsFabric, as of fe307fa3), without their music: the music
manager's tests (`ResourcePackMusicTests`) load them as a player's resource pack gives them, so the packs keep running
on this line unchanged. Copy them again when the packs change.
