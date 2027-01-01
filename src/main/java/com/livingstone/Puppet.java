package com.livingstone;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The stone's body: vanilla block displays (body, eyes, pupils, eyelids, flower),
 * a text display for the speech bubble and an interaction box for right-clicks.
 * All of them share one position (bottom centre of the stone).
 */
public class Puppet {
    public static final String TAG = "livingstone_part";
    /** UUIDs of parts that belong to a live puppet. Anything else with TAG is a leftover. */
    public static final Set<UUID> LIVE = new HashSet<>();

    /** One cube stuck on the stone. Offsets and sizes are in stone-widths; +Z is the front. */
    private record Part(Entity entity, Vector3f offset, Vector3f size, int kind) {}

    private static final int BODY = 0, EYE = 1, PUPIL = 2, LID = 3, FLOWER = 4;

    public final ServerLevel level;
    private final List<Part> parts = new ArrayList<>();
    private Entity bubble, hitbox;

    // Pose, set by the actor before each apply()
    public Vec3 pos;
    public float yaw, flip, roll;
    public float height = 1f;
    public float size = 1f;
    public float eyes = 0f;      // 0 hidden .. 1 fully popped
    public float lookX = 0f;     // -1 left .. 1 right
    public boolean blink, flower;

    public Puppet(ServerLevel level, Vec3 pos, BlockState stone) {
        this.level = level;
        this.pos = pos;
        block(stone, BODY, 0, 0, 0, 1, 1, 1);
        for (float side : new float[]{-0.2f, 0.2f}) {
            block(Blocks.WHITE_CONCRETE.defaultBlockState(), EYE, side, 0.12f, 0.51f, 0.26f, 0.30f, 0.06f);
            block(Blocks.BLACK_CONCRETE.defaultBlockState(), PUPIL, side, 0.09f, 0.55f, 0.11f, 0.14f, 0.04f);
            block(stone, LID, side, 0.12f, 0.57f, 0.28f, 0.32f, 0.03f);
        }
        block(Blocks.POPPY.defaultBlockState(), FLOWER, 0.18f, 0.72f, 0f, 0.5f, 0.5f, 0.5f);

        CompoundTag text = base("minecraft:text_display");
        text.putString("billboard", "center");
        text.putString("text", "\"\"");
        text.putInt("line_width", 160);
        text.putInt("background", 0);
        text.putInt("teleport_duration", 2);
        bubble = spawn(text);

        CompoundTag box = base("minecraft:interaction");
        box.putFloat("width", 1.1f);
        box.putFloat("height", 1.1f);
        box.putBoolean("response", true);
        hitbox = spawn(box);
        apply();
    }

    private static CompoundTag base(String id) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        return t;
    }

    private void block(BlockState state, int kind, float x, float y, float z, float w, float h, float d) {
        CompoundTag t = base("minecraft:block_display");
        t.put("block_state", NbtUtils.writeBlockState(state));
        t.putInt("teleport_duration", 2);
        Entity e = spawn(t);
        if (e != null) parts.add(new Part(e, new Vector3f(x, y, z), new Vector3f(w, h, d), kind));
    }

    private Entity spawn(CompoundTag tag) {
        Entity e = EntityType.loadEntityRecursive(tag, level, entity -> {
            entity.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
            return entity;
        });
        if (e == null) return null;
        e.addTag(TAG);
        LIVE.add(e.getUUID());
        level.addFreshEntity(e);
        return e;
    }

    public boolean owns(Entity e) {
        return e == hitbox;
    }

    public boolean broken() {
        return hitbox == null || hitbox.isRemoved() || parts.isEmpty() || parts.get(0).entity().isRemoved();
    }

    public void say(String line) {
        if (bubble == null) return;
        CompoundTag t = bubble.saveWithoutId(new CompoundTag());
        // A quoted JSON string is a valid text component.
        t.putString("text", new com.google.gson.JsonPrimitive(line).toString());
        t.putInt("background", line.isEmpty() ? 0 : 0x90000000);
        bubble.load(t);
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) list.add(FloatTag.valueOf(v));
        return list;
    }

    public void apply() {
        float width = Springs.widthFor(height);
        Quaternionf rot = new Quaternionf().rotateY(yaw).rotateX(flip).rotateZ(roll);
        Vector3f stretch = new Vector3f(width * size, height * size, width * size);
        Vector3f centre = new Vector3f(0, height * size / 2f, 0);

        for (Part part : parts) {
            Vector3f offset = new Vector3f(part.offset());
            Vector3f scale = new Vector3f(part.size());
            if (part.kind() == EYE || part.kind() == PUPIL) {
                scale.mul(eyes, blink ? eyes * 0.08f : eyes, eyes);
                if (part.kind() == PUPIL) offset.x += lookX * 0.06f;
            } else if (part.kind() == LID) {
                if (!blink || eyes <= 0f) scale.set(0, 0, 0);
                else scale.mul(1f, 0.25f, 1f);
            } else if (part.kind() == FLOWER && !flower) {
                scale.set(0, 0, 0);
            }
            scale.mul(stretch);
            Vector3f middle = offset.mul(stretch).rotate(rot).add(centre);
            Vector3f corner = new Vector3f(scale).mul(0.5f).rotate(rot);
            Vector3f move = middle.sub(corner);

            CompoundTag tf = new CompoundTag();
            tf.put("translation", floats(move.x, move.y, move.z));
            tf.put("scale", floats(scale.x, scale.y, scale.z));
            tf.put("left_rotation", floats(rot.x, rot.y, rot.z, rot.w));
            tf.put("right_rotation", floats(0, 0, 0, 1));

            Entity e = part.entity();
            CompoundTag t = e.saveWithoutId(new CompoundTag());
            t.put("transformation", tf);
            t.putInt("interpolation_duration", 2);
            t.putInt("start_interpolation", 0);
            e.load(t);
            e.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        }
        if (bubble != null) bubble.moveTo(pos.x, pos.y + height * size + 0.45, pos.z, 0f, 0f);
        if (hitbox != null) hitbox.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
    }

    public void remove() {
        for (Part p : parts) discard(p.entity());
        discard(bubble);
        discard(hitbox);
        parts.clear();
    }

    private static void discard(Entity e) {
        if (e == null) return;
        LIVE.remove(e.getUUID());
        e.discard();
    }
}
