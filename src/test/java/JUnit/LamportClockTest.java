package JUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import weather.common.LamportClock;

import static org.junit.jupiter.api.Assertions.*;

class LamportClockTest {

    private LamportClock clock;

    @BeforeEach
    void setUp() {
        // Create clock obj
        clock = new LamportClock();
    }

    @Test
    void testInitialTime() {
        assertEquals(0, clock.getTime(), "Initial time should be 0");
    }

    @Test
    void testIncrement() {
        int t1 = clock.increment();
        assertEquals(1, t1, "Time after first increment should be 1");
        int t2 = clock.increment();
        assertEquals(2, t2, "Time after second increment should be 2");
    }

    @Test
    void testUpdateWithHigherTime() {
        clock.increment(); // time = 1
        clock.update(5);   // received = 5
        assertEquals(6, clock.getTime(), "Time should update to max(received, local) + 1");
    }

    @Test
    void testUpdateWithLowerTime() {
        clock.increment(); // time = 1
        clock.update(0);   // received = 0
        assertEquals(2, clock.getTime(), "Time should update to max(received, local) + 1");
    }

    @Test
    void testMultipleIncrementsAndUpdates() {
        clock.increment(); // 1
        clock.increment(); // 2
        clock.update(5);   // max(2,5)+1 = 6
        assertEquals(6, clock.getTime());
        clock.increment(); // 7
        assertEquals(7, clock.getTime());
    }
}

