package dev.veryue.vuequests.gametest;

public class InventoryActionTiming {
    private static boolean enabled;
    private static Thread owner;
    public static volatile long refreshNanos;
    public static volatile long submitNanos;
    public static volatile long syncNanos;
    public static volatile long fullSyncNanos;

    public static void start() {
        reset();
        owner = Thread.currentThread();
        enabled = true;
        InventoryProfiler.activate();
    }

    public static void stop() {
        enabled = false;
        owner = null;
        InventoryProfiler.releaseIfIdle();
    }

    public static boolean active() {
        return enabled && owner == Thread.currentThread();
    }

    public static void record(String section, long nanos) {
        switch (section) {
            case "vuequests.inventory_refresh" -> refreshNanos += nanos;
            case "vuequests.objective_interaction" -> submitNanos += nanos;
            case "vuequests.progress_sync" -> syncNanos += nanos;
            case "vuequests.full_sync" -> fullSyncNanos += nanos;
            default -> {}
        }
    }

    public static void reset() {
        refreshNanos = 0;
        submitNanos = 0;
        syncNanos = 0;
        fullSyncNanos = 0;
    }
}
