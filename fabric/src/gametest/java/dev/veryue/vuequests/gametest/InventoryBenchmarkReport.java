package dev.veryue.vuequests.gametest;

import com.google.gson.GsonBuilder;
import com.sun.management.ThreadMXBean;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class InventoryBenchmarkReport {
    final List<InventoryBenchmarkSample> samples = new ArrayList<>();
    final List<Map<String, Object>> replays = new ArrayList<>();
    final Map<String, Long> tickNanos = new LinkedHashMap<>();
    final ThreadMXBean allocation;
    String serverMode = "game-test-server";
    int warmupIterations = Integer.getInteger("vuequests.tests.benchmarkWarmup", 100);
    final Path directory = Path.of(System.getProperty("vuequests.tests.reportDirectory"))
            .resolve("run-" + ProcessHandle.current().pid());

    InventoryBenchmarkReport() {
        allocation = ManagementFactory.getThreadMXBean() instanceof ThreadMXBean bean
                && bean.isThreadAllocatedMemorySupported() ? bean : null;
        if (allocation != null && !allocation.isThreadAllocatedMemoryEnabled()) {
            allocation.setThreadAllocatedMemoryEnabled(true);
        }
    }

    long allocated() {
        return allocation == null ? -1 : allocation.getThreadAllocatedBytes(Thread.currentThread().threadId());
    }

    void measure(String workload, String phase, String temperature, int index, int operations, Runnable action) {
        long bytes = allocated();
        long start = System.nanoTime();
        action.run();
        long elapsed = System.nanoTime() - start;
        long after = allocated();
        samples.add(new InventoryBenchmarkSample(workload, phase, temperature, index, elapsed,
                bytes < 0 ? -1 : after - bytes, operations));
    }

    void replay(InventoryWorkload workload, String phase, int payloadBytes, Runnable action) {
        InventoryTestCounters.reset();
        InventoryTestCounters.start();
        try {
            action.run();
        } finally {
            InventoryTestCounters.stop();
        }
        Map<String, Object> counters = new LinkedHashMap<>();
        counters.put("workload", workload);
        counters.put("phase", phase);
        counters.put("encodedNbtBytes", payloadBytes);
        counters.put("nbtDepth", InventoryCriteriaFixture.DEPTH + 2);
        counters.put("slotsVisited", InventoryTestCounters.slots);
        counters.put("matcherCalls", InventoryTestCounters.matches);
        counters.put("nbtChecks", InventoryTestCounters.nbtChecks);
        counters.put("customDataExtractions", InventoryTestCounters.customDataExtractions);
        counters.put("progressPackets", InventoryTestCounters.packets);
        counters.put("progressPayloadBytes", InventoryTestCounters.packetBytes);
        replays.add(counters);
    }

    void write() {
        try {
            Files.createDirectories(directory);
            StringBuilder csv = new StringBuilder("workload,phase,temperature,index,nanos,allocatedBytes,operations\n");
            for (InventoryBenchmarkSample sample : samples) {
                csv.append(sample.workload()).append(',').append(sample.phase()).append(',').append(sample.temperature())
                        .append(',').append(sample.index()).append(',').append(sample.nanos()).append(',')
                        .append(sample.allocatedBytes()).append(',').append(sample.operations()).append('\n');
            }
            Files.writeString(directory.resolve("samples.csv"), csv);
            Map<String, List<InventoryBenchmarkSample>> groups = samples.stream().collect(Collectors.groupingBy(
                    sample -> sample.workload() + "/" + sample.phase() + "/" + sample.temperature(), LinkedHashMap::new, Collectors.toList()));
            Map<String, Object> summary = new LinkedHashMap<>();
            groups.forEach((key, values) -> {
                double[] times = values.stream().mapToDouble(value -> (double) value.nanos() / value.operations()).sorted().toArray();
                double[] bytes = values.stream().mapToDouble(value -> (double) value.allocatedBytes() / value.operations()).sorted().toArray();
                summary.put(key, Map.of("samples", values.size(), "medianNanosPerOperation", percentile(times, .5),
                        "p95NanosPerOperation", percentile(times, .95), "p99NanosPerOperation", percentile(times, .99),
                        "medianAllocatedBytesPerOperation", percentile(bytes, .5)));
            });
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("commit", System.getProperty("vuequests.tests.commit", "unknown"));
            metadata.put("minecraft", SharedConstants.getCurrentVersion().name());
            metadata.put("fabricApi", FabricLoader.getInstance().getModContainer("fabric-api").orElseThrow().getMetadata().getVersion().getFriendlyString());
            metadata.put("fabricLoader", FabricLoader.getInstance().getModContainer("fabricloader").orElseThrow().getMetadata().getVersion().getFriendlyString());
            metadata.put("java", System.getProperty("java.runtime.version"));
            metadata.put("cpu", System.getProperty("vuequests.tests.cpu", "unknown"));
            metadata.put("processors", Runtime.getRuntime().availableProcessors());
            metadata.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
            metadata.put("jvmFlags", ManagementFactory.getRuntimeMXBean().getInputArguments());
            metadata.put("seed", InventoryCriteriaFixture.SEED);
            metadata.put("serverMode", serverMode);
            metadata.put("warmup", warmupIterations);
            metadata.put("workingTree", "Includes uncommitted migration and test changes; retain diff with baseline");
            metadata.put("packetBytes", "Encoded quest progress payload bytes, excluding channel, framing and compression");
            metadata.put("timing", "Single server thread; fixtures and resets outside timed section; detailed counters replayed separately");
            Files.writeString(directory.resolve("summary.json"), new GsonBuilder().setPrettyPrinting().create().toJson(
                    Map.of("metadata", metadata, "summary", summary, "counterReplays", replays, "containingTickNanos", tickNanos)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    static double percentile(double[] sorted, double fraction) {
        return sorted[Math.max(0, (int) Math.ceil(sorted.length * fraction) - 1)];
    }
}
