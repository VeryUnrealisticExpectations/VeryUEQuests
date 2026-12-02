package dev.veryue.vuequests.gametest;

public record InventoryBenchmarkSample(String workload, String phase, String temperature, int index,
                                      long nanos, long allocatedBytes, int operations) {}
