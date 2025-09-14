package JUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.Path;
import java.util.Map;
import weather.common.FileReaderComponent;

import static org.junit.jupiter.api.Assertions.*;


class FileReaderTest {

@TempDir
Path tempDir;

@Test
void testReadFile() throws IOException {
    // Prepare test file
    Path tempFile = tempDir.resolve("weather.txt");
    String content = """
                id:IDS60901
                name:Adelaide (West Terrace /  ngayirdapira)
                state: SA
                time_zone:CST
                lat:-34.9
                lon:138.6
                local_date_time:15/04:00pm
                local_date_time_full:20230715160000
                air_temp:13.3
                apparent_t:9.5
                cloud:Partly cloudy
                dewpt:5.7
                press:1023.9
                rel_hum:60
                wind_dir:S
                wind_spd_kmh:15
                wind_spd_kt:8
                """;

    // Write to temp file
    try (BufferedWriter writer = new BufferedWriter(new FileWriter(tempFile.toFile()))) {
        writer.write(content);
    }

    FileReaderComponent reader = new FileReaderComponent();
    Map<String, String> map = reader.readFile(tempFile.toString());

    // Assertions
    assertEquals("IDS60901", map.get("id"));
    assertEquals("Adelaide (West Terrace /  ngayirdapira)", map.get("name"));
    assertEquals("SA", map.get("state"));
    assertEquals("CST", map.get("time_zone"));
    assertEquals("-34.9", map.get("lat"));
    assertEquals("138.6", map.get("lon"));
    assertEquals("15/04:00pm", map.get("local_date_time"));
    assertEquals("20230715160000", map.get("local_date_time_full"));
    assertEquals("13.3", map.get("air_temp"));
    assertEquals("9.5", map.get("apparent_t"));
    assertEquals("Partly cloudy", map.get("cloud"));
    assertEquals("5.7", map.get("dewpt"));
    assertEquals("1023.9", map.get("press"));
    assertEquals("60", map.get("rel_hum"));
    assertEquals("S", map.get("wind_dir"));
    assertEquals("15", map.get("wind_spd_kmh"));
    assertEquals("8", map.get("wind_spd_kt"));
}

@Test
void testReadFileEmptyLines() throws IOException {
    // Prepare test file with empty lines
    Path tempFile = tempDir.resolve("weather_empty.txt");
    String content = """
                id:IDS60901

                name:Adelaide
                """;

    try (BufferedWriter writer = new BufferedWriter(new FileWriter(tempFile.toFile()))) {
        writer.write(content);
    }

    FileReaderComponent reader = new FileReaderComponent();
    Map<String, String> map = reader.readFile(tempFile.toString());

    assertEquals(2, map.size());
    assertEquals("IDS60901", map.get("id"));
    assertEquals("Adelaide", map.get("name"));
}
}