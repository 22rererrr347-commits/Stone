package com.livingstone;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LivingStoneMod implements ModInitializer {
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final List<Entity> leftovers = new ArrayList<>();
    private int clock;

    private Session session(UUID id) {
        return sessions.computeIfAbsent(id, k -> new Session());
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || sp.isSpectator() || sp.isShiftKeyDown() || !sp.getMainHandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hit.getBlockPos();
            BlockState state = world.getBlockState(pos);
            if (!state.is(BlockTags.BASE_STONE_OVERWORLD) || !world.mayInteract(sp, pos) || !sp.mayBuild()) {
                return InteractionResult.PASS;
            }
            Progress p = StoneData.of(sp.server).get(sp.getUUID());
            if (p.phase != Progress.NONE) return InteractionResult.PASS;
            wake(sp, p, pos, state, hit.getDirection());
            return InteractionResult.SUCCESS;
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!entity.getTags().contains(Puppet.TAG)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer sp && hand == InteractionHand.MAIN_HAND) {
                Session s = session(sp.getUUID());
                StoneData data = StoneData.of(sp.server);
                Progress p = data.get(sp.getUUID());
                if (s.actor != null && s.actor.puppet.owns(entity) && p.phase == Progress.BUDDY
                        && s.clickCooldown == 0) {
                    s.clickCooldown = 10;
                    Story.chat(s, sp, p);
                    data.setDirty();
                }
            }
            return InteractionResult.SUCCESS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
                Commands.literal("stone")
                        .then(Commands.literal("pick").then(Commands.argument("id", IntegerArgumentType.integer())
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    Runnable r = session(sp.getUUID()).choices.remove(IntegerArgumentType.getInteger(ctx, "id"));
                                    if (r != null) {
                                        session(sp.getUUID()).choices.clear();
                                        r.run();
                                        StoneData.of(sp.server).setDirty();
                                    }
                                    return 1;
                                })))
                        .then(Commands.literal("come").executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            Session s = session(sp.getUUID());
                            if (StoneData.of(sp.server).get(sp.getUUID()).phase == Progress.BUDDY) s.clear();
                            return 1;
                        }))
                        .then(Commands.literal("reset").executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            StoneData data = StoneData.of(sp.server);
                            Progress p = data.get(sp.getUUID());
                            restore(sp.server, p);
                            session(sp.getUUID()).clear();
                            p.phase = Progress.NONE;
                            p.chapter = 1;
                            p.kills = p.dances = p.accepted = p.done = p.refusals = 0;
                            data.setDirty();
                            sp.sendSystemMessage(Component.literal("Stanley has gone back into hiding."));
                            return 1;
                        }))));

        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killed) -> {
            if (!(killer instanceof ServerPlayer sp) || !(killed instanceof Enemy)) return;
            StoneData data = StoneData.of(sp.server);
            Progress p = data.get(sp.getUUID());
            if (p.phase == Progress.BUDDY && p.chapter == 4 && p.kills < 5) {
                p.kills++;
                data.setDirty();
                Story.stone(session(sp.getUUID()), sp, "BONK! " + p.kills + "/5");
            }
        });

        // Parts saved into the world by a crash get cleaned up when they load.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.getTags().contains(Puppet.TAG) && !Puppet.LIVE.contains(entity.getUUID())) {
                leftovers.add(entity);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(this::tick);

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            server.execute(() -> leave(server, id));
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (UUID id : new ArrayList<>(sessions.keySet())) leave(server, id);
            Puppet.LIVE.clear();
        });
    }

    private void leave(MinecraftServer server, UUID id) {
        Session s = sessions.remove(id);
        if (s == null) return;
        s.clear();
        StoneData data = StoneData.of(server);
        Progress p = data.get(id);
        if (p.phase == Progress.PEEKING) {
            restore(server, p);
            p.phase = Progress.NONE;
            data.setDirty();
        }
    }

    private void wake(ServerPlayer sp, Progress p, BlockPos pos, BlockState state, Direction face) {
        ServerLevel level = sp.serverLevel();
        Session s = session(sp.getUUID());
        s.clear();

        p.phase = Progress.PEEKING;
        p.block = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        p.homeDimension = level.dimension().location().toString();
        p.homeX = pos.getX();
        p.homeY = pos.getY();
        p.homeZ = pos.getZ();
        p.years = 900 + Math.floorMod(pos.asLong() * 31L, 9000L);
        StoneData.of(sp.server).setDirty();

        Vec3 centre = Vec3.atBottomCenterOf(pos);
        float yaw = face.getAxis().isHorizontal()
                ? (float) Math.atan2(face.getStepX(), face.getStepZ())
                : (float) Math.atan2(sp.getX() - centre.x, sp.getZ() - centre.z);

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        Puppet puppet = new Puppet(level, centre, state);
        puppet.yaw = yaw;
        s.actor = new Stanley(puppet, state, Stanley.Mode.PEEK);
        Story.peek(s, sp, p);
    }

    /** Puts the block back if Stanley never came out of it. */
    private void restore(MinecraftServer server, Progress p) {
        if (p.phase != Progress.PEEKING) return;
        BlockPos pos = new BlockPos(p.homeX, p.homeY, p.homeZ);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(p.homeDimension)
                    && level.getBlockState(pos).canBeReplaced()) {
                level.setBlockAndUpdate(pos, stateOf(p));
            }
        }
    }

    private static BlockState stateOf(Progress p) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(p.block)).defaultBlockState();
    }

    private void tick(MinecraftServer server) {
        clock++;
        leftovers.forEach(Entity::discard);
        leftovers.clear();

        StoneData data = StoneData.of(server);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            Session s = session(sp.getUUID());
            Progress p = data.get(sp.getUUID());
            if (s.clickCooldown > 0) s.clickCooldown--;
            if (!sp.isAlive()) continue;

            if (s.actor != null && (s.actor.puppet.level != sp.serverLevel() || s.actor.puppet.broken())) {
                s.clear();
            }
            if (s.actor == null) {
                if (p.phase == Progress.PEEKING) {
                    restore(server, p);
                    p.phase = Progress.NONE;
                    data.setDirty();
                } else if (p.phase == Progress.BUDDY && clock % 20 == 0) {
                    // after rejoining, changing dimension or walking far away
                    Vec3 spot = Ground.find(sp.serverLevel(), sp.getX() + 1.5, sp.getY(), sp.getZ());
                    Puppet puppet = new Puppet(sp.serverLevel(), spot != null ? spot : sp.position(), stateOf(p));
                    puppet.flower = (p.done & 1) != 0;
                    s.actor = new Stanley(puppet, stateOf(p), Stanley.Mode.IDLE);
                    s.actor.say("Wait for me!");
                }
                continue;
            }

            s.actor.tick(sp);
            s.tickQueue();

            if (s.actor.hidden) {
                restore(server, p);
                p.phase = Progress.NONE;
                s.clear();
                data.setDirty();
                continue;
            }
            // walking away from a peeking stone puts it back
            if (p.phase == Progress.PEEKING && s.actor.mode == Stanley.Mode.PEEK
                    && s.actor.puppet.pos.distanceTo(sp.position()) > 16) {
                s.actor.hide();
            }
            if (s.grandma != null) {
                s.grandma.tick(sp);
                if (--s.grandmaTicks <= 0) {
                    s.grandma.particles(net.minecraft.core.particles.ParticleTypes.POOF, 30, 0.4);
                    s.grandma.puppet.remove();
                    s.grandma = null;
                }
            }
            if (p.phase == Progress.BUDDY) {
                boolean crouching = sp.isShiftKeyDown();
                if (crouching && !s.wasCrouching) {
                    Story.crouched(s, sp, p);
                    data.setDirty();
                }
                s.wasCrouching = crouching;
                if (clock % 20 == 0) {
                    Story.check(s, sp, p);
                    data.setDirty();
                }
            }
        }
    }
}
