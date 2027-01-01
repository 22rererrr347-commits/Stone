package com.livingstone;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** All the dialog, choices and quests. Edit the text here to make it your own. */
public final class Story {
    private Story() {}

    private static final int FLOWER = 1, STARS = 2, CHICKEN = 4, DANCE = 8;

    // ---------------------------------------------------------------- talking

    static void stone(Session s, ServerPlayer player, String line) {
        player.sendSystemMessage(Component.literal("[Stanley] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(line).withStyle(ChatFormatting.WHITE)));
        if (s.actor != null) s.actor.say(line);
    }

    private static void you(ServerPlayer player, String line) {
        player.sendSystemMessage(Component.literal("[You] " + line).withStyle(ChatFormatting.AQUA));
    }

    private record Choice(String label, Runnable action) {}

    private static Choice choice(String label, Runnable action) {
        return new Choice(label, action);
    }

    /** Shows clickable answers in chat. Clicking runs /stone pick <id>. */
    private static void ask(Session s, ServerPlayer player, Choice... choices) {
        s.choices.clear();
        MutableComponent row = Component.literal("  ");
        for (Choice c : choices) {
            int id = ++s.nextChoice;
            s.choices.put(id, () -> {
                you(player, c.label());
                c.action().run();
            });
            row.append(Component.literal("[" + c.label() + "]").withStyle(style -> style
                    .withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/stone pick " + id))));
            row.append("  ");
        }
        player.sendSystemMessage(row);
        player.sendSystemMessage(Component.literal("  (press T, then click an answer)")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    // ---------------------------------------------------------------- opening

    public static void peek(Session s, ServerPlayer player, Progress p) {
        s.later(34, () -> {
            stone(s, player, p.refusals == 0 ? "psst... is it safe?" : "...you again. Is it safe NOW?");
            ask(s, player,
                    choice("Yes, coast is clear", () -> popOut(s, player, p)),
                    choice("NO. Stay hidden!", () -> {
                        p.refusals++;
                        s.choices.clear();
                        if (s.actor != null) s.actor.hide();
                    }));
        });
    }

    private static void popOut(Session s, ServerPlayer player, Progress p) {
        if (s.actor == null || s.actor.mode != Stanley.Mode.PEEK) return;
        p.phase = Progress.BUDDY;
        Vec3 to = Stanley.landingSpot(s.actor.puppet,
                new net.minecraft.core.BlockPos(p.homeX, p.homeY, p.homeZ), s.actor.puppet.yaw);
        s.actor.launch(to);
        String kind = p.block.substring(p.block.indexOf(':') + 1).replace('_', ' ');
        s.later(55, () -> stone(s, player, "OH. Oh, that's AIR. I forgot about air."));
        s.later(115, () -> stone(s, player, "I've been hiding in that wall for " + p.years + " years. Living as ordinary " + kind + "."));
        s.later(185, () -> {
            stone(s, player, "I'm Stanley. You're the first one who knocked politely.");
            ask(s, player,
                    choice("Hiding from what?", () -> backstory(s, player, p)),
                    choice("You're a rock.", () -> {
                        stone(s, player, "And you're a tall wet sponge. Nobody's perfect.");
                        s.later(60, () -> backstory(s, player, p));
                    }));
        });
    }

    private static void backstory(Session s, ServerPlayer player, Progress p) {
        stone(s, player, "From THE FURNACE. It took my Grandma Pebble. She went in bumpy... came out SMOOTH.");
        s.later(75, () -> stone(s, player, "But I heard she got away. I just can't remember where we agreed to meet."));
        s.later(150, () -> {
            stone(s, player, "Help me remember? I'll follow you. I'm great company. I barely eat.");
            ask(s, player,
                    choice("I'm in. Buddies!", () -> {
                        stone(s, player, "BUDDIES. Right-click me anytime.");
                        if (s.actor != null) s.actor.dance();
                        s.later(50, () -> mission(s, player, p));
                    }),
                    choice("Do I get a choice?", () -> {
                        stone(s, player, "You did. You said the coast was clear. That's legally binding.");
                        s.later(60, () -> mission(s, player, p));
                    }));
        });
    }

    // ---------------------------------------------------------------- main mission

    private static void mission(Session s, ServerPlayer player, Progress p) {
        switch (p.chapter) {
            case 1 -> stone(s, player, "Chapter 1: It was DARK in there. My memory needs light. Bring me 8 torches.");
            case 2 -> stone(s, player, "Chapter 2: Grandma said something underground. Take me below height 30.");
            case 3 -> stone(s, player, "Chapter 3: My cousin Skip went skipping. Take me to a river, beach or ocean.");
            case 4 -> stone(s, player, "Chapter 4: The Furnace's goons are about. Defeat 5 monsters. (" + p.kills + "/5)");
            case 5 -> stone(s, player, "Chapter 5: I REMEMBER! We meet back home. Take me to my hole and right-click me. "
                    + "(" + p.homeX + ", " + p.homeY + ", " + p.homeZ + ")");
            default -> stone(s, player, "Mission complete. Now we just vibe.");
        }
    }

    private static void advance(Session s, ServerPlayer player, Progress p, String memory) {
        p.chapter++;
        s.choices.clear();
        if (s.actor != null) {
            s.actor.dance();
            s.actor.particles(ParticleTypes.HAPPY_VILLAGER, 25, 0.7);
            s.actor.sound(SoundEvents.PLAYER_LEVELUP, 0.7f, 1.3f);
        }
        stone(s, player, memory);
        s.later(80, () -> mission(s, player, p));
    }

    // ---------------------------------------------------------------- right-clicking Stanley

    public static void chat(Session s, ServerPlayer player, Progress p) {
        if (!s.queue.isEmpty()) return; // let him finish talking

        if (p.chapter == 1 && take(player, Items.TORCH, 8)) {
            advance(s, player, p, "LIGHT! I remember now... Grandma had a mustache. Made of moss.");
            return;
        }
        if ((p.accepted & FLOWER) != 0 && (p.done & FLOWER) == 0 && player.getMainHandItem().is(ItemTags.SMALL_FLOWERS)) {
            player.getMainHandItem().shrink(1);
            finishSide(s, player, p, FLOWER, "Is this... for ME? I look INCREDIBLE.", new ItemStack(Items.EMERALD, 3));
            return;
        }
        if (p.chapter == 5 && nearHome(player, p)) {
            finale(s, player, p);
            return;
        }

        stone(s, player, pick(player, "What's up, buddy?", "I was just thinking about gravel. Wild guys.",
                "Do you ever just... sit? I'm a professional.", "If anyone asks, I'm decorative."));
        ask(s, player,
                choice("What's the mission?", () -> mission(s, player, p)),
                choice("Side quests?", () -> sideMenu(s, player, p)),
                choice("How long were you in there?", () -> stone(s, player, p.years
                        + " years. I counted. I lost count twice and started over out of respect.")),
                choice("Dance!", () -> {
                    if (s.actor != null) s.actor.dance();
                    stone(s, player, "Watch these moves. I have no legs and I will not let that stop me.");
                }));
    }

    // ---------------------------------------------------------------- side quests

    private static void sideMenu(Session s, ServerPlayer player, Progress p) {
        stone(s, player, "I have... dreams. Small rocky dreams.");
        java.util.List<Choice> list = new java.util.ArrayList<>();
        offer(list, s, player, p, FLOWER, "Fashion Icon", "Hold a small flower and right-click me.");
        offer(list, s, player, p, STARS, "Stargazing", "Stand with me under the open sky at night.");
        offer(list, s, player, p, CHICKEN, "The Chicken Summit", "Take me near a chicken. I have questions.");
        offer(list, s, player, p, DANCE, "Crouch Party", "Crouch 8 times next to me.");
        if (list.isEmpty()) {
            stone(s, player, "You did ALL my dreams. I'll have to invent new ones.");
        } else {
            ask(s, player, list.toArray(new Choice[0]));
        }
    }

    private static void offer(java.util.List<Choice> list, Session s, ServerPlayer player, Progress p,
                              int flag, String name, String how) {
        if ((p.done & flag) != 0) return;
        list.add(choice(name, () -> {
            p.accepted |= flag;
            stone(s, player, name + ": " + how);
        }));
    }

    private static void finishSide(Session s, ServerPlayer player, Progress p, int flag, String line, ItemStack reward) {
        p.done |= flag;
        stone(s, player, line);
        give(player, reward);
        if (s.actor != null) {
            s.actor.puppet.flower = (p.done & FLOWER) != 0;
            s.actor.dance();
            s.actor.particles(ParticleTypes.HEART, 8, 0.6);
        }
    }

    private static boolean open(Progress p, int flag) {
        return (p.accepted & flag) != 0 && (p.done & flag) == 0;
    }

    /** Checks the quests that complete on their own. Runs once a second. */
    public static void check(Session s, ServerPlayer player, Progress p) {
        if (s.actor == null || s.actor.mode != Stanley.Mode.IDLE || !s.queue.isEmpty()) return;
        var level = player.serverLevel();
        var at = player.blockPosition();

        if (p.chapter == 2 && at.getY() < 30) {
            advance(s, player, p, "This echo... Grandma said: 'If we get split up, go where it's wet. Ask Skip.'");
        } else if (p.chapter == 3 && (level.getBiome(at).is(BiomeTags.IS_RIVER)
                || level.getBiome(at).is(BiomeTags.IS_OCEAN) || level.getBiome(at).is(BiomeTags.IS_BEACH))) {
            advance(s, player, p, "Skip left a message! It says 'blub'. Classic Skip. Also the goons are onto us.");
        } else if (p.chapter == 4 && p.kills >= 5) {
            advance(s, player, p, "You absolute LEGEND. The way is clear for Grandma.");
        } else if (open(p, STARS) && level.isNight() && level.canSeeSky(at.above())) {
            finishSide(s, player, p, STARS, "So many sky pebbles. One of them winked at me.", new ItemStack(Items.GLOWSTONE_DUST, 16));
        } else if (open(p, CHICKEN) && !level.getEntitiesOfClass(Chicken.class, player.getBoundingBox().inflate(6)).isEmpty()) {
            finishSide(s, player, p, CHICKEN, "I asked about the egg thing. She said 'bok'. Chilling.", new ItemStack(Items.ARROW, 24));
        }
    }

    public static void crouched(Session s, ServerPlayer player, Progress p) {
        if (!open(p, DANCE) || s.actor == null || s.actor.puppet.pos.distanceTo(player.position()) > 6) return;
        s.actor.sound(SoundEvents.SLIME_SQUISH_SMALL, 1f, 0.8f + p.dances * 0.1f);
        if (++p.dances >= 8) {
            finishSide(s, player, p, DANCE, "BEST. PARTY. Of the last several thousand years.", new ItemStack(Items.COOKIE, 12));
        }
    }

    // ---------------------------------------------------------------- finale

    private static boolean nearHome(ServerPlayer player, Progress p) {
        return player.serverLevel().dimension().location().toString().equals(p.homeDimension)
                && player.blockPosition().distSqr(new net.minecraft.core.BlockPos(p.homeX, p.homeY, p.homeZ)) < 36;
    }

    private static void finale(Session s, ServerPlayer player, Progress p) {
        s.choices.clear();
        stone(s, player, "This is the spot. Grandma? GRANDMA?!");
        s.later(50, () -> {
            if (s.actor == null) return;
            Vec3 beside = s.actor.puppet.pos.add(1.2, 0, 0);
            Puppet g = new Puppet(player.serverLevel(), beside, Blocks.SMOOTH_STONE.defaultBlockState());
            g.flower = true;
            g.size = 0.8f;
            s.grandma = new Stanley(g, Blocks.SMOOTH_STONE.defaultBlockState(), Stanley.Mode.IDLE);
            s.grandmaTicks = 500;
            s.grandma.particles(ParticleTypes.POOF, 40, 0.5);
            s.grandma.say("Is that my little gravel-muffin?!");
            player.sendSystemMessage(Component.literal("[Grandma Pebble] Is that my little gravel-muffin?!")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        });
        s.later(120, () -> {
            stone(s, player, "GRANDMA! You're so... smooth.");
            if (s.actor != null) s.actor.dance();
            if (s.grandma != null) s.grandma.dance();
        });
        s.later(200, () -> {
            p.chapter = 6;
            stone(s, player, "She's retiring to a garden path. I'm staying with my best friend. That's you. Obviously.");
            give(player, new ItemStack(Items.DIAMOND, 5));
            give(player, new ItemStack(Items.GOLDEN_APPLE, 2));
        });
    }

    // ---------------------------------------------------------------- helpers

    private static String pick(ServerPlayer player, String... lines) {
        return lines[player.getRandom().nextInt(lines.length)];
    }

    private static boolean take(ServerPlayer player, Item item, int count) {
        if (player.getInventory().countItem(item) < count) return false;
        player.getInventory().clearOrCountMatchingItems(st -> st.is(item), count, player.inventoryMenu.getCraftSlots());
        return true;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}
