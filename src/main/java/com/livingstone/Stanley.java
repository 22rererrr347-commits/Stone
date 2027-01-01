package com.livingstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The living stone: owns a Puppet and decides how it moves. */
public class Stanley {
    public enum Mode { PEEK, HIDE, LAUNCH, IDLE, HOP, DANCE }

    public final Puppet puppet;
    public final BlockState stone;
    public Mode mode;
    private int t;                 // ticks in the current mode
    private int age;
    private int landed = 100;      // ticks since last landing, drives the jelly wobble
    private int bubbleTicks;
    private Vec3 from, to;
    private float peekYaw;
    private final Vec3 origin;
    /** Set when a hide animation has finished and the block should come back. */
    public boolean hidden;

    public Stanley(Puppet puppet, BlockState stone, Mode mode) {
        this.puppet = puppet;
        this.stone = stone;
        this.mode = mode;
        this.origin = puppet.pos;
        this.peekYaw = puppet.yaw;
    }

    public void say(String line) {
        puppet.say(line);
        bubbleTicks = 90;
        sound(SoundEvents.VILLAGER_AMBIENT, 0.5f, 1.7f + puppet.level.random.nextFloat() * 0.3f);
    }

    public void sound(SoundEvent s, float volume, float pitch) {
        puppet.level.playSound(null, puppet.pos.x, puppet.pos.y, puppet.pos.z, s, SoundSource.NEUTRAL, volume, pitch);
    }

    public void particles(ParticleOptions type, int count, double spread) {
        puppet.level.sendParticles(type, puppet.pos.x, puppet.pos.y + 0.5, puppet.pos.z,
                count, spread, spread, spread, 0.05);
    }

    private void crumbs(int count) {
        particles(new BlockParticleOption(ParticleTypes.BLOCK, stone), count, 0.4);
    }

    private void set(Mode next) {
        mode = next;
        t = 0;
    }

    public void hide() {
        set(Mode.HIDE);
        say("NOPE NOPE NOPE");
    }

    public void launch(Vec3 landing) {
        from = puppet.pos;
        to = landing;
        set(Mode.LAUNCH);
        say("okay... okay... here I COME!");
    }

    public void dance() {
        if (mode == Mode.IDLE) set(Mode.DANCE);
    }

    public void tick(ServerPlayer player) {
        t++;
        age++;
        landed++;
        if (bubbleTicks > 0 && --bubbleTicks == 0) puppet.say("");

        Vec3 look = player.position().subtract(puppet.pos);
        float toPlayer = (float) Math.atan2(look.x, look.z);
        puppet.blink = age % 53 < 3;

        switch (mode) {
            case PEEK -> peek();
            case HIDE -> hideAway();
            case LAUNCH -> fly(toPlayer);
            case IDLE -> idle(player, toPlayer);
            case HOP -> hop();
            case DANCE -> boogie(toPlayer);
        }
        puppet.apply();
    }

    private void peek() {
        Vec3 front = new Vec3(Math.sin(peekYaw), 0, Math.cos(peekYaw));
        // wiggle, then creep out of the wall
        float out = t < 14 ? 0f : Springs.popOut((t - 14) / 14f) * 0.28f;
        puppet.pos = origin.add(front.scale(out));
        puppet.roll = t < 14 ? (float) Math.sin(t * 1.9) * 0.07f : Springs.wobble(t - 14, 0.1f);
        if (t % 5 == 0 && t < 15) {
            crumbs(6);
            sound(SoundEvents.STONE_HIT, 1f, 1.4f);
        }
        puppet.eyes = t < 28 ? 0f : Springs.popOut((t - 28) / 8f);
        if (t == 28) sound(SoundEvents.SLIME_SQUISH_SMALL, 1f, 1.8f);
        // shifty eyes: left... right... at you
        int c = t % 60;
        puppet.lookX = t < 40 ? 0 : c < 15 ? -1 : c < 30 ? 1 : 0;
        puppet.height = 1f + (t > 28 ? Springs.wobble(t - 28, 0.18f) : 0f);
    }

    private void hideAway() {
        float k = Springs.smooth(t / 10f);
        puppet.pos = puppet.pos.lerp(origin, k);
        puppet.eyes = 1f - k;
        puppet.height = 1f + (float) Math.sin(t * 2.2) * 0.2f * (1f - k);
        puppet.roll = 0;
        if (t >= 12) {
            hidden = true;
        }
    }

    private void fly(float toPlayer) {
        final int windUp = 16, air = 24;
        if (t <= windUp) {
            // anticipation: squish down and tremble
            float k = Springs.smooth(t / (float) windUp);
            puppet.height = 1f - 0.5f * k;
            puppet.roll = (float) Math.sin(t * 2.4) * 0.06f * k;
            puppet.eyes = 1f;
            puppet.lookX = 0;
            if (t == windUp) {
                crumbs(40);
                sound(SoundEvents.SLIME_JUMP, 1.2f, 0.8f);
                sound(SoundEvents.STONE_BREAK, 1.2f, 0.8f);
            }
            return;
        }
        float k = Springs.clamp((t - windUp) / (float) air);
        puppet.pos = from.lerp(to, k).add(0, Springs.arc(k, 2.2f), 0);
        puppet.height = 1f + 0.6f * (1f - k) * (1f - k) + 0.2f * k * k;
        puppet.flip = Springs.smooth(k) * (float) (Math.PI * 2);
        puppet.yaw = toPlayer;
        puppet.roll = 0;
        if (k >= 1f) {
            puppet.flip = 0;
            land(1.6f);
            set(Mode.IDLE);
        }
    }

    private void land(float force) {
        landed = 0;
        puppet.pos = to;
        crumbs((int) (10 * force));
        sound(SoundEvents.SLIME_SQUISH, 0.8f * force, 1.1f);
        sound(SoundEvents.STONE_FALL, force, 0.9f);
    }

    private void idle(ServerPlayer player, float toPlayer) {
        float breathe = (float) Math.sin(age * 0.15) * 0.025f;
        puppet.height = 1f + breathe - Springs.wobble(landed, 0.45f);
        puppet.yaw = toPlayer;
        puppet.roll = Springs.wobble(landed, 0.08f);
        puppet.eyes = 1f;
        int c = age % 140;
        puppet.lookX = c > 100 && c < 115 ? -1 : c >= 115 && c < 130 ? 1 : 0;

        double d = puppet.pos.distanceTo(player.position());
        if (d > 20) {
            poofTo(player.position());
        } else if (d > 3.2 && landed > 5) {
            Vec3 step = player.position().subtract(puppet.pos).multiply(1, 0, 1);
            if (step.lengthSqr() < 0.01) return;
            Vec3 wanted = puppet.pos.add(step.normalize().scale(Math.min(1.8, step.length() - 2)));
            Vec3 ground = Ground.find(puppet.level, wanted.x, puppet.pos.y, wanted.z);
            if (ground != null) {
                from = puppet.pos;
                to = ground;
                set(Mode.HOP);
                sound(SoundEvents.SLIME_JUMP_SMALL, 0.6f, 1.3f);
            } else if (d > 7) {
                poofTo(player.position());
            }
        }
    }

    private void poofTo(Vec3 where) {
        particles(ParticleTypes.POOF, 20, 0.3);
        puppet.pos = where;
        to = where;
        particles(ParticleTypes.POOF, 20, 0.3);
        landed = 0;
        sound(SoundEvents.SLIME_SQUISH, 1f, 1.4f);
    }

    private void hop() {
        final int crouch = 3, air = 10;
        if (t <= crouch) {
            puppet.height = 1f - 0.1f * t;
            return;
        }
        float k = Springs.clamp((t - crouch) / (float) air);
        double lift = Math.max(0, to.y - from.y);
        puppet.pos = from.lerp(to, k).add(0, Springs.arc(k, (float) (0.7 + lift * 0.6)), 0);
        puppet.height = 1f + 0.35f * (float) Math.abs(Math.cos(k * Math.PI));
        puppet.flip = (float) Math.sin(k * Math.PI * 2) * 0.25f;
        puppet.yaw = (float) Math.atan2(to.x - from.x, to.z - from.z);
        if (k >= 1f) {
            puppet.flip = 0;
            land(0.8f);
            set(Mode.IDLE);
        }
    }

    private void boogie(float toPlayer) {
        puppet.height = 1f + (float) Math.sin(t * 0.8) * 0.3f;
        puppet.roll = (float) Math.sin(t * 0.4) * 0.35f;
        puppet.yaw = toPlayer + (t > 30 ? Springs.smooth((t - 30) / 20f) * (float) (Math.PI * 2) : 0);
        if (t % 8 == 0) {
            particles(ParticleTypes.NOTE, 2, 0.5);
            sound(SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.8f + (t % 24) / 24f);
        }
        if (t >= 55) {
            puppet.roll = 0;
            landed = 0;
            set(Mode.IDLE);
        }
    }

    /** Where to land when popping out: a little in front of the wall, on solid ground. */
    public static Vec3 landingSpot(Puppet p, BlockPos home, float yaw) {
        Vec3 c = Vec3.atBottomCenterOf(home);
        for (double dist = 2.0; dist >= 1.0; dist -= 0.5) {
            Vec3 g = Ground.find(p.level, c.x + Math.sin(yaw) * dist, c.y, c.z + Math.cos(yaw) * dist);
            if (g != null) return g;
        }
        return c;
    }
}
