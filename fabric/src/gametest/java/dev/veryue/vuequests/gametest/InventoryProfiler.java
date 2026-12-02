package dev.veryue.vuequests.gametest;

import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.metrics.MetricCategory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class InventoryProfiler implements ProfilerFiller {
    private static final ThreadLocal<InventoryProfiler> ACTIVE = new ThreadLocal<>();
    private final Deque<InventoryProfileSection> sections = new ArrayDeque<>();
    private Consumer<String> frameListener;

    public static InventoryProfiler activate() {
        InventoryProfiler collector = ACTIVE.get();
        if (collector == null) {
            collector = new InventoryProfiler();
            ACTIVE.set(collector);
        }
        return collector;
    }

    public static ProfilerFiller attach(ProfilerFiller vanilla) {
        InventoryProfiler collector = ACTIVE.get();
        return collector == null || vanilla == collector ? vanilla : ProfilerFiller.combine(vanilla, collector);
    }

    public static void releaseIfIdle() {
        InventoryProfiler collector = ACTIVE.get();
        if (collector != null && !InventoryTestCounters.active() && !InventoryActionTiming.active()
                && collector.frameListener == null) {
            ACTIVE.remove();
        }
    }

    public static void collectFrames(Consumer<String> listener) {
        activate().frameListener = listener;
    }

    public static void stopFrames() {
        InventoryProfiler collector = ACTIVE.get();
        if (collector != null) {
            collector.frameListener = null;
            releaseIfIdle();
        }
    }

    @Override
    public void startTick() {}

    @Override
    public void endTick() {}

    @Override
    public void push(String name) {
        sections.push(new InventoryProfileSection(name, System.nanoTime()));
    }

    @Override
    public void push(Supplier<String> name) {
        push(name.get());
    }

    @Override
    public void pop() {
        InventoryProfileSection section = sections.poll();
        if (section == null) {
            return;
        }
        long ended = System.nanoTime();
        if (InventoryActionTiming.active()) {
            InventoryActionTiming.record(section.name(), ended - section.startedNanos());
        }
        Consumer<String> listener = frameListener;
        if (listener != null) {
            listener.accept(section.name());
        }
    }

    @Override
    public void popPush(String name) {
        pop();
        push(name);
    }

    @Override
    public void popPush(Supplier<String> name) {
        pop();
        push(name);
    }

    @Override
    public void markForCharting(MetricCategory category) {}

    @Override
    public void incrementCounter(String name, int amount) {
        if (!InventoryTestCounters.active() || !selectedObjective()) {
            return;
        }
        switch (name) {
            case "vuequests.criteria_matches" -> InventoryTestCounters.matches += amount;
            case "vuequests.nbt_checks" -> InventoryTestCounters.nbtChecks += amount;
            case "vuequests.custom_data_extractions" -> InventoryTestCounters.customDataExtractions += amount;
            default -> {}
        }
    }

    @Override
    public void incrementCounter(Supplier<String> name, int amount) {
        if (InventoryTestCounters.active()) {
            incrementCounter(name.get(), amount);
        }
    }

    private boolean selectedObjective() {
        if (InventoryTestCounters.selectedObjective == null) {
            return true;
        }
        String expected = "vuequests.objective/" + InventoryTestCounters.selectedObjective;
        return sections.stream().anyMatch(section -> section.name().equals(expected));
    }
}
