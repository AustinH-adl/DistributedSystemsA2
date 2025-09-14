package JUnit;

import org.junit.jupiter.api.Test;

import java.net.Socket;
import weather.common.RequestTask;
import weather.common.HttpRequest;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RequestTaskTest {

    private HttpRequest createRequest(String method, String path) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Host", "localhost");
        return new HttpRequest(method, path, "HTTP/1.1", headers, "");
    }

    @Test
    void testGetters() throws Exception {
        HttpRequest req = createRequest("GET", "/");
        Socket socket = new Socket();
        int lamport = 5;
        long arrivalSeq = 10;

        RequestTask task = new RequestTask(req, socket, lamport, arrivalSeq);

        assertEquals(req, task.getRequest());
        assertEquals(socket, task.getSocket());
        assertEquals(lamport, task.getLamport());
        assertEquals(arrivalSeq, task.getArrivalSeq());
    }

    @Test
    void testCompareToLamportDifferent() throws Exception {
        HttpRequest req1 = createRequest("GET", "/");
        HttpRequest req2 = createRequest("POST", "/submit");
        Socket s1 = new Socket();
        Socket s2 = new Socket();

        RequestTask t1 = new RequestTask(req1, s1, 3, 100);
        RequestTask t2 = new RequestTask(req2, s2, 5, 50);

        assertTrue(t1.compareTo(t2) < 0, "Task with smaller Lamport clock should come first");
        assertTrue(t2.compareTo(t1) > 0);
    }

    @Test
    void testCompareToLamportEqualArrivalSeq() throws Exception {
        HttpRequest req1 = createRequest("GET", "/");
        HttpRequest req2 = createRequest("POST", "/submit");
        Socket s1 = new Socket();
        Socket s2 = new Socket();

        // Same Lamport clock, different arrival sequence
        RequestTask t1 = new RequestTask(req1, s1, 5, 10);
        RequestTask t2 = new RequestTask(req2, s2, 5, 20);

        assertTrue(t1.compareTo(t2) < 0, "When Lamport clocks equal, smaller arrivalSeq comes first");
        assertTrue(t2.compareTo(t1) > 0);
    }

    @Test
    void testCompareToEqual() throws Exception {
        HttpRequest req1 = createRequest("GET", "/");
        Socket s1 = new Socket();

        RequestTask t1 = new RequestTask(req1, s1, 7, 15);
        RequestTask t2 = new RequestTask(req1, s1, 7, 15);

        assertEquals(0, t1.compareTo(t2), "Tasks with same Lamport and arrivalSeq should be equal");
    }
}
