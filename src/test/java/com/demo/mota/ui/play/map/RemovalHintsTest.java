package com.demo.mota.ui.play.map;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.action.GameEvent.OpenKind;
import com.demo.mota.engine.action.GameEvent;
import com.demo.mota.engine.map.Direction;
import com.demo.mota.engine.map.Position;
import com.demo.mota.ui.play.map.RemovalHints.Exit;
import com.demo.mota.ui.play.map.RemovalHints.Layer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RemovalHintsTest {

    private final RemovalHints hints = new RemovalHints();

    private static Position at(int x, int y) {
        return new Position(x, y);
    }

    @Test
    void eachEventMarksItsOwnLayerAndCell() {
        hints.record(new GameEvent.TileOpened(at(1, 1), OpenKind.DOOR));
        hints.record(new GameEvent.TileOpened(at(2, 2), OpenKind.DARK_WALL));
        hints.record(new GameEvent.TileOpened(at(3, 3), OpenKind.TRICKY_WALL));
        hints.record(new GameEvent.MonsterRemoved(at(4, 4), "slime"));
        hints.record(new GameEvent.ItemPicked(at(5, 5), "gem"));

        assertEquals(Exit.DOOR_OPENED, hints.take(Layer.FEATURE, at(1, 1)));
        assertEquals(Exit.WALL_OPENED, hints.take(Layer.FEATURE, at(2, 2)));
        assertEquals(Exit.WALL_OPENED, hints.take(Layer.FEATURE, at(3, 3)));
        assertEquals(Exit.MONSTER_DEFEATED, hints.take(Layer.MONSTER, at(4, 4)));
        assertEquals(Exit.ITEM_PICKED, hints.take(Layer.ITEM, at(5, 5)));
    }

    @Test
    void wrongLayerOrCellHasNoHintAndTakeConsumes() {
        hints.record(new GameEvent.MonsterRemoved(at(4, 4), "slime"));

        assertNull(hints.take(Layer.FEATURE, at(4, 4)), "同一格的别的层没有记录：立即移除");
        assertNull(hints.take(Layer.MONSTER, at(4, 5)));
        assertEquals(Exit.MONSTER_DEFEATED, hints.take(Layer.MONSTER, at(4, 4)));
        assertNull(hints.take(Layer.MONSTER, at(4, 4)), "取出即删除");
    }

    @Test
    void unrelatedEventsAndClearLeaveNothing() {
        hints.record(new GameEvent.PlayerTurned(Direction.UP));
        hints.record(new GameEvent.BattleFought(at(1, 1), "slime", GameNumber.of(5), true));
        hints.record(new GameEvent.ItemPicked(at(2, 2), "key"));
        hints.clear();

        assertNull(hints.take(Layer.MONSTER, at(1, 1)));
        assertNull(hints.take(Layer.ITEM, at(2, 2)));
    }
}
