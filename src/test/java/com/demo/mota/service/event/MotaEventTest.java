package com.demo.mota.service.event;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.action.GameEvent;
import com.demo.mota.engine.map.Direction;
import com.demo.mota.engine.map.Position;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class MotaEventTest {

    private static final Position AT = new Position(1, 1);

    @Test
    void domainEventsAreGroupedByCategory() {
        assertEquals(MotaEvent.MAP, new MotaEvent(new GameEvent.PlayerTurned(Direction.UP)).getEventType());
        assertEquals(MotaEvent.MAP, new MotaEvent(new GameEvent.ItemPicked(AT, "gem")).getEventType());
        assertEquals(MotaEvent.BATTLE,
                new MotaEvent(new GameEvent.BattleFought(AT, "slime", GameNumber.of(1), true)).getEventType());
        assertEquals(MotaEvent.PLAYER, new MotaEvent(new GameEvent.LeveledUp(1, 2, List.of())).getEventType());
        assertEquals(MotaEvent.FLOOR, new MotaEvent(new GameEvent.FloorChanged(1, 2)).getEventType());
    }

    @Test
    void everyCategoryIsASubtypeOfAny() {
        for (var type : List.of(MotaEvent.MAP, MotaEvent.BATTLE, MotaEvent.PLAYER, MotaEvent.FLOOR)) {
            assertSame(MotaEvent.ANY, type.getSuperType());
        }
    }
}
