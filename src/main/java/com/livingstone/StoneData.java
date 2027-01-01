package com.livingstone;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class StoneData extends SavedData {
    private final Map<UUID, Progress> players = new HashMap<>();

    public Progress get(UUID id) {
        return players.computeIfAbsent(id, k -> new Progress());
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        players.forEach((id, p) -> all.put(id.toString(), p.save()));
        tag.put("players", all);
        return tag;
    }

    private static StoneData load(CompoundTag tag, HolderLookup.Provider registries) {
        StoneData data = new StoneData();
        CompoundTag all = tag.getCompound("players");
        for (String key : all.getAllKeys()) {
            data.players.put(UUID.fromString(key), Progress.load(all.getCompound(key)));
        }
        return data;
    }

    public static StoneData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StoneData::new, StoneData::load, null), "livingstone");
    }
}
