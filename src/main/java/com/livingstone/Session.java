package com.livingstone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Things about one online player that don't need saving. */
public class Session {
    private static final class Task {
        int ticks;
        final Runnable run;
        Task(int ticks, Runnable run) { this.ticks = ticks; this.run = run; }
    }

    public Stanley actor, grandma;
    public int grandmaTicks;
    public final Map<Integer, Runnable> choices = new HashMap<>();
    public int nextChoice;
    public final List<Task> queue = new ArrayList<>();
    public boolean wasCrouching;
    public int clickCooldown;

    public void later(int ticks, Runnable run) {
        queue.add(new Task(ticks, run));
    }

    public void tickQueue() {
        List<Runnable> due = new ArrayList<>();
        queue.removeIf(task -> {
            if (--task.ticks > 0) return false;
            due.add(task.run);
            return true;
        });
        due.forEach(Runnable::run);
    }

    public void clear() {
        if (actor != null) actor.puppet.remove();
        if (grandma != null) grandma.puppet.remove();
        actor = null;
        grandma = null;
        queue.clear();
        choices.clear();
    }
}
