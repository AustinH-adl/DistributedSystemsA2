package JUnit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import weather.common.DatastoreManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DatastoreManagerTest {

    @TempDir
    Path tempDir;

    private Path createTempFile(String name) {
        return tempDir.resolve(name);
    }

    @Test
    void testUpsertAndGetAll() throws IOException {
        Path file = createTempFile("datastore.json");
        DatastoreManager manager = new DatastoreManager(file.toString());

        JsonObject obj1 = new JsonObject();
        obj1.addProperty("temp", 25.0);
        JsonObject obj2 = new JsonObject();
        obj2.addProperty("temp", 18.5);

        // New entry should return true
        assertTrue(manager.upsertEntry("A", obj1));
        // Updating existing returns false
        assertFalse(manager.upsertEntry("A", obj2));

        JsonObject all = manager.getAllAsJson();
        assertEquals(1, all.size());
        assertEquals(18.5, all.getAsJsonObject("A").get("temp").getAsDouble());
    }

    @Test
    void testUpdateLastSeenAndExpire() throws IOException {
        Path file = createTempFile("datastore.json");
        DatastoreManager manager = new DatastoreManager(file.toString());

        JsonObject obj = new JsonObject();
        obj.addProperty("temp", 20);

        manager.upsertEntry("X", obj);
        long now = System.currentTimeMillis();

        // Force lastSeen to past
        manager.updateLastSeen("X", now - 1000);

        // Expire with cutoff just after old timestamp
        boolean expired = manager.expireEntriesBefore(now - 500);
        assertTrue(expired);
        assertEquals(0, manager.getAllAsJson().size());
    }

    @Test
    void testPersistAndReload() throws IOException {
        Path file = createTempFile("datastore.json");
        DatastoreManager manager = new DatastoreManager(file.toString());

        JsonObject obj1 = new JsonObject();
        obj1.addProperty("temp", 15);
        JsonObject obj2 = new JsonObject();
        obj2.addProperty("temp", 22);

        manager.upsertEntry("A", obj1);
        manager.upsertEntry("B", obj2);

        manager.persist();

        // Verify file actually exists and contains expected keys
        assertTrue(Files.exists(file), "Datastore file should exist after persist()");
        String raw = Files.readString(file);
        JsonObject fromDisk = JsonParser.parseString(raw).getAsJsonObject();
        assertTrue(fromDisk.has("A"));
        assertTrue(fromDisk.has("B"));

        // Reload from disk into a new instance
        DatastoreManager reloaded = new DatastoreManager(file.toString());
        JsonObject all = reloaded.getAllAsJson();
        assertEquals(2, all.size());
        assertEquals(15, all.getAsJsonObject("A").get("temp").getAsInt());
        assertEquals(22, all.getAsJsonObject("B").get("temp").getAsInt());
    }

    @Test
    void testExpireNothing() throws IOException {
        Path file = createTempFile("datastore.json");
        DatastoreManager manager = new DatastoreManager(file.toString());

        JsonObject obj = new JsonObject();
        obj.addProperty("temp", 10);
        manager.upsertEntry("Y", obj);

        // Cutoff in the past, no entry should expire
        boolean removed = manager.expireEntriesBefore(System.currentTimeMillis() - 10000);
        assertFalse(removed);

        // Cutoff in the future, entry should expire
        boolean removed2 = manager.expireEntriesBefore(System.currentTimeMillis() + 10000);
        assertTrue(removed2);
        assertEquals(0, manager.getAllAsJson().size());
    }

    @Test
    void testPersistenceAcrossInstances() throws IOException {
        Path file = createTempFile("datastore.json");

        // Instance 1: create and persist
        DatastoreManager manager1 = new DatastoreManager(file.toString());
        JsonObject obj = new JsonObject();
        obj.addProperty("city", "Adelaide");
        manager1.upsertEntry("ID1", obj);
        manager1.persist();

        // Instance 2: reload from the same file
        DatastoreManager manager2 = new DatastoreManager(file.toString());
        JsonObject all = manager2.getAllAsJson();

        assertEquals(1, all.size());
        assertEquals("Adelaide", all.getAsJsonObject("ID1").get("city").getAsString());
    }
}
