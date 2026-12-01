package dev.veryue.vuequests.data.quest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

public class QuestConfigStorage {

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path root;

    public QuestConfigStorage(Path directory) {
        root = directory.toAbsolutePath().normalize();
    }

    public Map<Path, JsonObject> read() {
        return read((path, failure) -> {
            throw new IllegalStateException("Could not read quest section " + path, failure);
        });
    }

    Map<Path, JsonObject> read(BiConsumer<Path, Exception> readFailure) {
        Map<Path, JsonObject> sections = new LinkedHashMap<>();
        if (Files.notExists(root)) {
            return sections;
        }
        try {
            if (!Files.isDirectory(root)) {
                throw new IOException("Expected a directory");
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path path : files.filter(Files::isRegularFile)
                        .filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                        sections.put(path, JsonParser.parseReader(reader).getAsJsonObject());
                    } catch (IOException | RuntimeException exception) {
                        readFailure.accept(path, exception);
                    }
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read quest config directory " + root, exception);
        }
        return sections;
    }

    String sourceName(Path path) {
        return "config/vuequests/" + root.relativize(path).toString().replace('\\', '/');
    }

    public void export(QuestData data, HolderLookup.Provider registryLookup) throws IOException {
        var ops = registryLookup.createSerializationContext(JsonOps.INSTANCE);
        List<JsonObject> sections = data.sections().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> QuestSectionVersions.encode(ops, entry.getValue())).toList();
        writeSections(sections, false);
    }

    public void save(List<JsonObject> sections) throws IOException {
        writeSections(sections, true);
    }

    private void writeSections(List<JsonObject> sections, boolean replace) throws IOException {
        Map<UUID, Path> existing = new HashMap<>();
        Map<Path, JsonObject> existingSections = read();
        for (Map.Entry<Path, JsonObject> entry : existingSections.entrySet()) {
            UUID id = sectionId(entry.getValue());
            if (existing.putIfAbsent(id, entry.getKey()) != null) {
                throw new IllegalArgumentException("Duplicate section UUID " + id + " in " + root);
            }
        }
        Map<Path, String> writes = new LinkedHashMap<>();
        Set<Path> desired = new HashSet<>();
        Set<Path> reserved = new HashSet<>(existing.values());
        Set<UUID> ids = new HashSet<>();
        for (JsonObject section : sections) {
            UUID id = sectionId(section);
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Duplicate section UUID " + id);
            }
            Path target = existing.get(id);
            if (target == null) {
                target = root.resolve(id + ".json");
                int suffix = 1;
                while (!reserved.add(target)) {
                    target = root.resolve(id + "_" + suffix++ + ".json");
                }
            }
            JsonObject previous = existingSections.get(target);
            desired.add(target);
            if (!section.equals(previous)) {
                writes.put(target, JSON.toJson(section) + "\n");
            }
        }
        writeFiles(writes);
        if (replace) {
            for (Path path : existing.values()) {
                if (!desired.contains(path)) {
                    Files.delete(path);
                }
            }
        }
    }

    private UUID sectionId(JsonObject section) {
        return UUID.fromString(section.get("section_id").getAsString());
    }

    public static void writeFiles(Map<Path, String> files) throws IOException {
        Map<Path, Path> staged = new LinkedHashMap<>();
        Map<Path, Path> originals = new LinkedHashMap<>();
        List<Path> applied = new ArrayList<>();
        try {
            for (Map.Entry<Path, String> entry : files.entrySet()) {
                Path path = entry.getKey();
                Files.createDirectories(path.getParent());
                Path temporary = Files.createTempFile(path.getParent(), "quest-", ".tmp");
                staged.put(path, temporary);
                Files.writeString(temporary, entry.getValue(), StandardCharsets.UTF_8);
                if (Files.exists(path)) {
                    Path original = Files.createTempFile(path.getParent(), "quest-original-", ".tmp");
                    originals.put(path, original);
                    Files.copy(path, original, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            for (Map.Entry<Path, Path> entry : staged.entrySet()) {
                replace(entry.getValue(), entry.getKey());
                applied.add(entry.getKey());
            }
        } catch (IOException | RuntimeException failure) {
            for (Path path : applied.reversed()) {
                try {
                    Path original = originals.get(path);
                    if (original == null) {
                        Files.deleteIfExists(path);
                    } else {
                        replace(original, path);
                    }
                } catch (IOException | RuntimeException restoreFailure) {
                    Path backup = originals.remove(path);
                    failure.addSuppressed(new IOException("Could not restore " + path +
                            (backup == null ? "" : " from recovery copy " + backup), restoreFailure));
                }
            }
            throw failure;
        } finally {
            cleanup(staged.values());
            cleanup(originals.values());
        }
    }

    private static void cleanup(Iterable<Path> paths) {
        for (Path path : paths) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // A temporary file can be left behind without changing which section files load.
            }
        }
    }

    private static void replace(Path temporary, Path target) throws IOException {
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
