package weather.common;

import java.io.*;
import java.util.*;

/**
 * Reads a simple key-value file where each line is in the format `key: value`.
 * <p>
 * Blank lines are ignored. Only the first colon in a line is used to separate key and value.
 * Leading and trailing whitespace around keys and values is trimmed.
 */
public class FileReaderComponent {

    /**
     * Reads a file at the given path and parses it into a map of key-value pairs.
     *
     * @param filePath the path to the file to read
     * @return a LinkedHashMap containing the key-value pairs in file order
     * @throws IOException if the file cannot be read
     */
    public Map<String, String> readFile(String filePath) throws IOException {
        Map<String, String> map = new LinkedHashMap<>();

        try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // skip blank lines
                if (line.trim().isEmpty()) continue;

                // split line into key and value at first colon
                String[] parts = line.split(":", 2);

                if (parts.length == 2) {
                    map.put(parts[0].trim(), parts[1].trim());
                }
            }
        }

        return map;
    }
}
