package com.demo.mota.ui.play.map;

import com.demo.mota.engine.map.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayerSyncTest {

    /** 视图就用「模型 + 编号」的字符串代替，便于断言建了 / 拆了哪些 */
    private final List<String> spawned = new ArrayList<>();
    private final List<String> despawned = new ArrayList<>();
    private LayerSync<Object, String> layer;

    @BeforeEach
    void setUp() {
        layer = new LayerSync<>((pos, source) -> {
            String view = source + "@" + pos;
            spawned.add(view);
            return view;
        }, (pos, view) -> despawned.add(view));
    }

    private static Position at(int x, int y) {
        return new Position(x, y);
    }

    @Test
    void firstSyncSpawnsEveryCellAndResyncIsNoOp() {
        Map<Position, Object> map = new HashMap<>();
        map.put(at(0, 0), "wall");
        map.put(at(1, 0), "door");

        layer.sync(map);
        assertEquals(2, spawned.size());

        spawned.clear();
        layer.sync(map);
        assertTrue(spawned.isEmpty());
        assertTrue(despawned.isEmpty());
        assertEquals(2, layer.size());
    }

    @Test
    void removedCellIsDespawned() {
        Map<Position, Object> map = new HashMap<>();
        map.put(at(2, 3), "slime");
        layer.sync(map);

        map.remove(at(2, 3));
        layer.sync(map);

        assertEquals(List.of("slime@" + at(2, 3)), despawned);
        assertEquals(0, layer.size());
    }

    @Test
    void replacedObjectIsComparedByIdentity() {
        Map<Position, Object> map = new HashMap<>();
        String door = new String("tile");
        map.put(at(4, 4), door);
        layer.sync(map);
        spawned.clear();

        // 开门：同一格换成另一个对象，即使内容「相等」也要换视图
        String opened = new String("tile");
        map.put(at(4, 4), opened);
        layer.sync(map);

        assertEquals(1, despawned.size());
        assertEquals(1, spawned.size());
        assertEquals(1, layer.size());
    }

    @Test
    void byValueKeepsTheViewWhenAnEqualModelReplacesIt() {
        LayerSync<String, String> floors = LayerSync.byValue((pos, id) -> {
            spawned.add(id);
            return id;
        }, (pos, view) -> despawned.add(view));
        floors.sync(Map.of(at(4, 4), new String("bg_default")));
        spawned.clear();

        // 开门：背景格是新对象，但底图 id 相等——地砖不动
        floors.sync(Map.of(at(4, 4), new String("bg_default")));
        assertTrue(spawned.isEmpty());
        assertTrue(despawned.isEmpty());

        // 底图真的换了才换视图
        floors.sync(Map.of(at(4, 4), "bg_lava"));
        assertEquals(List.of("bg_default"), despawned);
        assertEquals(List.of("bg_lava"), spawned);
    }

    @Test
    void clearDespawnsEverything() {
        Map<Position, Object> map = new HashMap<>();
        map.put(at(0, 0), "a");
        map.put(at(0, 1), "b");
        layer.sync(map);

        layer.clear();

        assertEquals(2, despawned.size());
        assertEquals(0, layer.size());
        assertTrue(layer.views().isEmpty());
    }

    @Test
    void equalPositionsAreTheSameCell() {
        Object gem = "gem";
        layer.sync(Map.of(at(5, 5), gem));

        // Position 是值对象：换一个相等的实例作键，仍是同一格、同一个对象，不应重建视图
        layer.sync(Map.of(new Position(5, 5), gem));

        assertTrue(despawned.isEmpty());
        assertEquals(1, layer.size());
    }
}
