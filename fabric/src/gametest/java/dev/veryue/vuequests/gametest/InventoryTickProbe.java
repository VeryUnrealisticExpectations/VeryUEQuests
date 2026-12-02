package dev.veryue.vuequests.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class InventoryTickProbe {
    private static final Queue<Runnable> PENDING = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    static void run(ClientGameTestContext context, Runnable action) {
        if (INSTALLED.compareAndSet(false, true)) {
            ServerTickEvents.START_SERVER_TICK.register(server -> {
                Runnable task;
                while ((task = PENDING.poll()) != null) {
                    task.run();
                }
            });
        }
        AtomicBoolean done = new AtomicBoolean();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        PENDING.add(() -> {
            try {
                action.run();
            } catch (Throwable exception) {
                failure.set(exception);
            } finally {
                done.set(true);
            }
        });
        context.waitFor(client -> done.get());
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }
}
