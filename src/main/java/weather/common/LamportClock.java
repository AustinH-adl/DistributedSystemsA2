package weather.common;

/**
 * Implements a simple Lamport logical clock.
 * <p>
 * Lamport clocks provide a way to order events in a distributed system.
 * This class is thread-safe.
 */
public class LamportClock {
    /** The current Lamport time. */
    private int time;

    /**
     * Constructs a new LamportClock starting at 0.
     */
    public LamportClock() {
        this.time = 0;
    }

    /**
     * Increments the Lamport clock by 1 and returns the new time.
     * <p>
     * Should be called whenever a local event occurs.
     *
     * @return the updated Lamport time
     */
    public synchronized int increment() {
        return ++time;
    }

    /**
     * Updates the Lamport clock based on a received timestamp.
     * <p>
     * Ensures monotonicity: time = max(local, received) + 1.
     *
     * @param received the Lamport timestamp received from another process
     */
    public synchronized void update(int received) {
        time = Math.max(time, received) + 1;
    }

    /**
     * Returns the current Lamport time.
     *
     * @return the current Lamport time
     */
    public synchronized int getTime() {
        return time;
    }
}
