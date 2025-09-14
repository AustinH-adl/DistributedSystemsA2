package weather.common;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.*;

/**
 * Manages an in-memory and on-disk JSON datastore for weather data.
 * <p>
 * Each entry is a JsonObject keyed by a unique ID. Supports atomic writes,
 * entry expiration based on last seen timestamps, and retrieval of all data as JSON.
 */
public class DatastoreManager {

    /** Path to the JSON file backing the datastore on disk. */
    private final Path storeFile;

    /** Gson instance for JSON serialization/deserialization. */
    private final Gson gson = new Gson();

    /** In-memory map of id -> JsonObject containing weather data. */
    private final Map<String, JsonObject> store = new LinkedHashMap<>();

    /** Map of id -> last seen timestamp (epoch millis) for expiry management. */
    private final Map<String, Long> lastSeen = new HashMap<>();

    /**
     * Constructs a DatastoreManager backed by the given file name.
     * Creates the file if it does not exist and loads existing entries into memory.
     *
     * @param fileName the JSON file to persist the datastore
     * @throws IOException if file creation or reading fails
     */
    public DatastoreManager(String fileName) throws IOException {
        this.storeFile = Path.of(fileName);

        // Ensure file exists
        if (Files.notExists(storeFile)) {
            Files.createFile(storeFile);
            try (Writer w = Files.newBufferedWriter(storeFile)) {
                gson.toJson(new JsonObject(), w); // write empty JSON object
            }
        }
        System.out.print("File stored at " + storeFile.toString());

        loadFromDisk();
    }

    /**
     * Loads entries from disk into memory.
     * Any parsing errors result in starting with an empty datastore.
     */
    private void loadFromDisk() throws IOException {
        if (Files.exists(storeFile)) {
            try (Reader r = Files.newBufferedReader(storeFile)) {
                JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
                for (String key : root.keySet()) {
                    store.put(key, root.getAsJsonObject(key));
                    // Initialize lastSeen to current runtime timestamp
                    lastSeen.put(key, Instant.now().toEpochMilli());
                }
            } catch (Exception e) {
                System.err.println("Could not parse existing datastore, starting fresh: " + e.getMessage());
                store.clear();
                lastSeen.clear();
            }
        }
    }

    /**
     * Persist the in-memory store to disk.
     * Writes first to a temporary file and then renames it atomically if possible.
     * Falls back to non-atomic write if atomic move is unsupported.
     */
    public void persist() {
        try {
            JsonObject root = new JsonObject();
            for (Map.Entry<String, JsonObject> e : store.entrySet()) {
                root.add(e.getKey(), e.getValue());
            }

            Path tmp = storeFile.resolveSibling(storeFile.getFileName().toString() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                gson.toJson(root, w);
            }

            // Atomic replace to avoid partial writes
            Files.move(tmp, storeFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            // fallback to non-atomic write if ATOMIC_MOVE unsupported
            try {
                JsonObject root = new JsonObject();
                for (Map.Entry<String, JsonObject> map : store.entrySet()) {
                    root.add(map.getKey(), map.getValue());
                }
                try (Writer w = Files.newBufferedWriter(storeFile)) {
                    gson.toJson(root, w);
                }
            } catch (Exception ex) {
                System.err.println("Failed to persist datastore: " + ex.getMessage());
            }
        }
    }

    /**
     * Insert a new entry or update an existing entry.
     *
     * @param id  unique identifier of the entry
     * @param obj JsonObject representing the data
     * @return true if the entry was newly created, false if an existing entry was updated
     */
    public boolean upsertEntry(String id, JsonObject obj) {
        boolean created = !store.containsKey(id);
        store.put(id, obj.deepCopy());
        lastSeen.put(id, Instant.now().toEpochMilli());
        return created;
    }

    /**
     * Update the last seen timestamp for a given entry.
     *
     * @param id          unique identifier of the entry
     * @param epochMillis timestamp in milliseconds
     */
    public void updateLastSeen(String id, long epochMillis) {
        lastSeen.put(id, epochMillis);
    }

    /**
     * Retrieve the entire datastore as a JsonObject.
     *
     * @return JsonObject containing all entries keyed by their id
     */
    public JsonObject getAllAsJson() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, JsonObject> e : store.entrySet()) {
            root.add(e.getKey(), e.getValue());
        }
        return root;
    }

    /**
     * Remove entries whose lastSeen timestamp is older than the given cutoff.
     *
     * @param cutoffEpochMillis cutoff timestamp in milliseconds
     * @return true if any entries were removed, false otherwise
     */
    public boolean expireEntriesBefore(long cutoffEpochMillis) {
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, Long> e : lastSeen.entrySet()) {
            if (e.getValue() < cutoffEpochMillis) toRemove.add(e.getKey());
        }
        for (String id : toRemove) {
            store.remove(id);
            lastSeen.remove(id);
        }
        return !toRemove.isEmpty();
    }
}
