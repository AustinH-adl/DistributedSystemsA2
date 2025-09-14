# Assignment 2

Assignment 2 contains a modular design for a distributed system containing 3 main points of interaction: ContentServer, AggregationServer and GETClient.

The functionality of each of these is as follows:

### Content Server

ContentServer is a Java program that continuously reads weather data from a local file and sends it to a remote server via HTTP PUT requests. It prompts the user for the server address, port, and the path to the local weather file, validating that the file contains a required "id" field. The program converts the file data into a JSON payload and sends it at regular intervals (every 5 seconds), using a Lamport clock to maintain logical timestamps and synchronize updates.

It includes retry logic for network failures or server errors, handling HTTP response codes appropriately, and logs information to assist debugging. Overall, ContentServer provides a resilient, automated way to keep a remote server updated with local weather data.

### GET Client

GETClient is a Java HTTP client designed to fetch weather data from an AggregationServer. It can retrieve either all weather entries or a specific station by ID. The client supports Lamport clock synchronization, ensuring logical time is updated with each server interaction.

It includes retry logic with exponential backoff for handling network failures or server errors, retrying up to five times before aborting. The client parses HTTP responses, handles status codes (200, 400, 500, etc.), and prints the returned data in a readable format.

GETClient can be run from the command line, prompting the user for the server host/port and an optional station ID if not provided as arguments. It establishes a socket connection, sends a properly formatted HTTP GET request, reads headers and body, and synchronizes its Lamport clock with the server’s timestamp.

### Aggregation server

AggregationServer is a multithreaded Java HTTP server that aggregates weather data from multiple clients. It handles GET and PUT requests, allowing clients to fetch the full dataset or specific entries by ID, and to insert or update entries in a persistent JSON datastore.

The server maintains Lamport clocks to ensure logical ordering of tasks and uses a priority queue to process incoming requests in Lamport order, even when multiple clients connect concurrently. Worker threads handle incoming connections, while a single “applier” thread ensures ordered execution of tasks.

AggregationServer also implements automatic expiry of stale entries (older than 30 seconds) and persists the datastore atomically to disk. It supports basic HTTP error handling and sends proper responses for client errors, server errors, and invalid requests.

The server can be started from the command line, with a default port of 4567 (overridable via arguments), and is designed to run continuously while handling multiple client requests reliably.

## Prerequisites

- **Java 24** JDK installed and configured.
- **Maven** installed (`mvn` command available in terminal).
- **IntelliJ IDEA** (Community or Ultimate Edition).

## Setup from ZIP

1. **Extract the ZIP file**
    - Download the `Assignment2.zip`.
    - Extract it to a folder of your choice. The extracted folder should contain:
      ```
      Assignment2/
      ├── pom.xml
      ├── src/
      │   ├── main/
      │   │   └── java/weather/...
      │   └── test/
      │       └── java/...
      └── README.md
      ```

2. **Open the project in IntelliJ IDEA**
    - Launch IntelliJ IDEA.
    - Select `File -> Open` and choose the extracted folder.

3. **Import as Maven project**
    - IntelliJ should detect `pom.xml` and offer to import as a Maven project.
    - If not prompted, right-click `pom.xml` -> `Add as Maven Project`.

4. **Verify Java SDK**
    - Go to `File -> Project Structure -> Project`.
    - Ensure **Project SDK** is Java 24.
    - Ensure **Project language level** matches the SDK.

5. **Run the server**
    - In IntelliJ, right-click `weather.content.ContentServer` -> `Run 'ContentServer.main()'`

6. **Run tests**
    - Right-click the `test` folder or a test class -> `Run`.
