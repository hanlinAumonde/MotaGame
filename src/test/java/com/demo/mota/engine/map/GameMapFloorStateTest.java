package com.demo.mota.engine.map;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.item.Item;
import com.demo.mota.engine.item.KeyColor;
import com.demo.mota.engine.item.Portion;
import com.demo.mota.engine.map.tile.BackGroundTile;
import com.demo.mota.engine.map.tile.DoorTile;
import com.demo.mota.engine.map.tile.Tile;
import com.demo.mota.engine.map.tile.TrickyTile;
import com.demo.mota.engine.map.tile.WallTile;
import com.demo.mota.engine.map.tile.WallType;
import com.demo.mota.engine.snapshot.FloorState;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 楼层变化的导出 / 施加：撤销与存档都靠它把一层地图还原回去 */
class GameMapFloorStateTest {

    private static Position at(int x, int y) {
        return new Position(x, y);
    }

    private static Item potion(String id) {
        return new Portion(id, id, "", 0, 1, false, true, GameNumber.of(50));
    }

    /** 模拟「从楼层文件解析出来」的初始状态：每次调用都是一份全新的地图 */
    private static GameMap freshMap() {
        Tile[][] tiles = new Tile[GameMap.SIDE][GameMap.SIDE];
        for (int x = 0; x < GameMap.SIDE; x++) {
            for (int y = 0; y < GameMap.SIDE; y++) {
                tiles[x][y] = new BackGroundTile(at(x, y), "floor");
            }
        }
        tiles[1][1] = new DoorTile(at(1, 1), "floor", KeyColor.YELLOW, "door");
        tiles[2][2] = new WallTile(at(2, 2), "floor", WallType.DARK, "wall");
        tiles[3][3] = new TrickyTile(at(3, 3), "floor", List.of("m-a", "m-b"), "tricky");
        Map<Position, Item> items = new HashMap<>();
        items.put(at(4, 4), potion("p1"));
        items.put(at(5, 5), potion("p2"));
        return new GameMap(tiles, 3, items, Map.of());
    }

    @Test
    void untouchedFloorExportsNoChanges() {
        FloorState state = freshMap().toFloorState();
        assertEquals(3, state.floor());
        assertTrue(state.takenItems().isEmpty());
        assertTrue(state.openedTiles().isEmpty());
        assertEquals(List.of(new FloorState.TrickyBinding(3, 3, List.of("m-a", "m-b"))), state.trickyBindings());
    }

    @Test
    void changesSurviveExportAndReapplyOnAFreshFloor() {
        GameMap played = freshMap();
        played.removeItemAt(at(4, 4));
        played.openTile(at(1, 1));
        ((TrickyTile) played.getTileAt(at(3, 3))).removeBoundMonster("m-a");
        FloorState state = played.toFloorState();

        GameMap restored = freshMap();
        restored.applyFloorState(state);

        assertNull(restored.getItemAt(at(4, 4)));
        assertNotNull(restored.getItemAt(at(5, 5)));
        assertInstanceOf(BackGroundTile.class, restored.getTileAt(at(1, 1)));
        assertInstanceOf(WallTile.class, restored.getTileAt(at(2, 2)), "没开过的格子保持原样");
        assertEquals(List.of("m-b"), ((TrickyTile) restored.getTileAt(at(3, 3))).getBoundMonsterIds());
        assertEquals(state, restored.toFloorState(), "恢复后再导出与原快照一致");
    }

    @Test
    void openedTrickyTileIsNoLongerReportedAsBinding() {
        GameMap played = freshMap();
        played.openTile(at(3, 3));
        FloorState state = played.toFloorState();
        assertTrue(state.trickyBindings().isEmpty());
        assertEquals(List.of(new FloorState.Cell(3, 3)), state.openedTiles());
    }

    @Test
    void staleEntriesFromChangedTowerDataAreIgnored() {
        FloorState stale = new FloorState(3,
                List.of(new FloorState.Cell(9, 9)),
                List.of(new FloorState.Cell(8, 8)),
                List.of(new FloorState.Cell(-1, 40)),
                List.of(new FloorState.TrickyBinding(6, 6, List.of("m-x"))));
        GameMap map = freshMap();
        assertDoesNotThrow(() -> map.applyFloorState(stale));
        assertEquals(2, map.getItems().size());
        assertTrue(map.toFloorState().openedTiles().isEmpty());
    }
}
