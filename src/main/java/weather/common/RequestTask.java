package weather.common;

import java.net.Socket;

/**
 * Represents a single HTTP request task to be processed by the AggregationServer.
 * <p>
 * Each task stores the original HttpRequest, the client socket, the Lamport
 * timestamp at the time of arrival, and a unique arrival sequence number.
 * Implements Comparable to allow ordering in a PriorityQueue based on Lamport time
 * and then arrival sequence for tie-breaking.
 */
public class RequestTask implements Comparable<RequestTask> {
    private final HttpRequest request;
    private final Socket socket;
    private final int lamport;
    private final long arrivalSeq;

    /**
     * Constructs a RequestTask.
     *
     * @param request     the HttpRequest object
     * @param socket      the client socket associated with this request
     * @param lamport     the Lamport clock value at arrival
     * @param arrivalSeq  the unique arrival sequence number for tie-breaking
     */
    public RequestTask(HttpRequest request, Socket socket, int lamport, long arrivalSeq) {
        this.request = request;
        this.socket = socket;
        this.lamport = lamport;
        this.arrivalSeq = arrivalSeq;
    }

    /** @return the HttpRequest associated with this task */
    public HttpRequest getRequest() { return request; }

    /** @return the client Socket associated with this task */
    public Socket getSocket() { return socket; }

    /** @return the Lamport clock value when this task was enqueued */
    public int getLamport() { return lamport; }

    /** @return the arrival sequence number of this task */
    public long getArrivalSeq() { return arrivalSeq; }

    /**
     * Compares this task to another task for ordering in a PriorityQueue.
     * <p>
     * Ordering is first by Lamport clock value (ascending),
     * then by arrival sequence number for tasks with equal Lamport time.
     *
     * @param o another RequestTask to compare to
     * @return negative if this < o, 0 if equal, positive if this > o
     */
    @Override
    public int compareTo(RequestTask o) {
        int cmp = Integer.compare(this.lamport, o.lamport);
        if (cmp != 0) return cmp;
        return Long.compare(this.arrivalSeq, o.arrivalSeq);
    }
}
