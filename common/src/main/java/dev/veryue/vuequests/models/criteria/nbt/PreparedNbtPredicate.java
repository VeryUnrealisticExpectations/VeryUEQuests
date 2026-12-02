package dev.veryue.vuequests.models.criteria.nbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.profiling.Profiler;

import java.util.function.Predicate;

public class PreparedNbtPredicate implements Predicate<CompoundTag> {
    private final NbtValue expected;

    public PreparedNbtPredicate(CompoundTag expected) {
        this.expected = NbtValue.prepare(expected);
    }

    @Override
    public boolean test(CompoundTag actual) {
        return testPrepared(NbtValue.prepare(actual));
    }

    public boolean testPrepared(NbtValue actual) {
        Profiler.get().incrementCounter("vuequests.nbt_checks");
        return expected.sameValue(actual);
    }
}
