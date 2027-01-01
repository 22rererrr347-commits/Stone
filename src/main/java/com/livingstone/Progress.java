package com.livingstone;

import net.minecraft.nbt.CompoundTag;

/** Everything about one player's buddy that gets saved with the world. */
public class Progress {
    public static final int NONE = 0, PEEKING = 1, BUDDY = 2;

    public int phase = NONE;
    public String block = "minecraft:stone";
    public String homeDimension = "minecraft:overworld";
    public int homeX, homeY, homeZ;
    public long years;
    public int chapter = 1;          // 1..5, 6 = story finished
    public int kills, dances;
    public int accepted, done;       // side quest bit flags
    public int refusals;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("phase", phase);
        t.putString("block", block);
        t.putString("homeDimension", homeDimension);
        t.putInt("x", homeX);
        t.putInt("y", homeY);
        t.putInt("z", homeZ);
        t.putLong("years", years);
        t.putInt("chapter", chapter);
        t.putInt("kills", kills);
        t.putInt("dances", dances);
        t.putInt("accepted", accepted);
        t.putInt("done", done);
        t.putInt("refusals", refusals);
        return t;
    }

    public static Progress load(CompoundTag t) {
        Progress p = new Progress();
        p.phase = t.getInt("phase");
        p.block = t.getString("block");
        p.homeDimension = t.getString("homeDimension");
        p.homeX = t.getInt("x");
        p.homeY = t.getInt("y");
        p.homeZ = t.getInt("z");
        p.years = t.getLong("years");
        p.chapter = t.getInt("chapter");
        p.kills = t.getInt("kills");
        p.dances = t.getInt("dances");
        p.accepted = t.getInt("accepted");
        p.done = t.getInt("done");
        p.refusals = t.getInt("refusals");
        return p;
    }
}
