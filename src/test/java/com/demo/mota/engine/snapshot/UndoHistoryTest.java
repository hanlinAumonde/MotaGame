package com.demo.mota.engine.snapshot;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UndoHistoryTest {

    /** 撤销历史只认快照对象本身，这里用楼层号区分即可 */
    private static GameSnapshot snapshot(int floor) {
        return new GameSnapshot(null, new WorldSnapshot("r", floor, 0, 0, List.of()));
    }

    @Test
    void popsMostRecentFirst() {
        UndoHistory history = new UndoHistory(5);
        history.push(snapshot(1), "a");
        history.push(snapshot(2), "b");

        assertEquals("b", history.pop().label());
        assertEquals(1, history.pop().snapshot().world().currentFloor());
        assertNull(history.pop(), "空了之后返回 null");
        assertTrue(history.isEmpty());
    }

    @Test
    void dropsOldestWhenFull() {
        UndoHistory history = new UndoHistory(2);
        history.push(snapshot(1), "a");
        history.push(snapshot(2), "b");
        history.push(snapshot(3), "c");

        assertEquals(2, history.size());
        assertEquals("c", history.pop().label());
        assertEquals("b", history.pop().label());
        assertNull(history.pop());
    }

    @Test
    void zeroCapacityDisablesUndo() {
        UndoHistory history = new UndoHistory(0);
        assertFalse(history.isEnabled());
        history.push(snapshot(1), "a");
        assertTrue(history.isEmpty());
    }

    @Test
    void clearDropsEverything() {
        UndoHistory history = new UndoHistory(3);
        history.push(snapshot(1), "a");
        history.push(snapshot(2), "b");
        history.clear();
        assertTrue(history.isEmpty());
        assertNull(history.pop());
    }
}
