package com.demo.mota.content;

import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.map.GameMap;
import com.demo.mota.engine.map.Position;
import com.demo.mota.engine.map.floor.FloorDefinition;
import com.demo.mota.engine.map.floor.TileSpec;
import com.demo.mota.engine.map.region.RegionInfo;
import com.demo.mota.engine.session.GameSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 内容层：把示例塔的数据读成 {@code TowerContent} */
class ContentLoaderTest {

    private static final TowerContent TOWER = ContentLoader.load(ContentSource.getInstance());

    @Test
    void loadsEveryTableOfTheSampleTower() {
        assertEquals(2, TOWER.regions().all().size());
        assertEquals(1, TOWER.startFloor());
        assertTrue(TOWER.skills().contains("skill-undead-synergy"));
        assertTrue(TOWER.items().contains("key-001-yellow"));
        assertTrue(TOWER.monsters().contains("monster-bat-001"));
        assertEquals(1, TOWER.levels().levels().get(0).levelNumber());
        assertEquals("勇者", TOWER.player().name());
        assertEquals(20, TOWER.rules().undo().maxSteps());
    }

    @Test
    void everyFloorParsesAndReferencesKnownUnits() {
        List<String> unknown = new ArrayList<>();
        for (RegionInfo region : TOWER.regions().all()) {
            for (int floor : region.floors()) {
                FloorDefinition definition = TOWER.floors().load(floor);
                assertEquals(region.regionId(), definition.regionId(), "第 " + floor + " 层的区域");
                definition.items().stream().filter(p -> !TOWER.items().contains(p.id()))
                        .forEach(p -> unknown.add(floor + "F 道具 " + p.id()));
                definition.monsters().stream().filter(p -> !TOWER.monsters().contains(p.id()))
                        .forEach(p -> unknown.add(floor + "F 怪物 " + p.id()));
            }
        }
        assertTrue(unknown.isEmpty(), "楼层引用了表里没有的条目：" + unknown);
    }

    @Test
    void floorDefinitionsAreParsedOnceAndShared() {
        FloorDefinition first = TOWER.floors().load(1);

        assertSame(first, TOWER.floors().load(1));
        assertNotNull(first.playerSpawn(), "开局楼层有出生点");
        assertTrue(first.tileAt(0, 0) instanceof TileSpec.Wall);
    }

    @Test
    void stairsTargetsAreParsedAsNumbers() {
        boolean found = false;
        for (int floor : TOWER.regions().all().get(0).floors()) {
            FloorDefinition definition = TOWER.floors().load(floor);
            for (int y = 0; y < GameMap.SIDE; y++) {
                for (int x = 0; x < GameMap.SIDE; x++) {
                    if (definition.tileAt(x, y) instanceof TileSpec.Stairs stairs) {
                        found = true;
                        assertTrue(new Position(stairs.spawnX(), stairs.spawnY()).isInside());
                        assertTrue(stairs.targetFloor() >= 1);
                    }
                }
            }
        }
        assertTrue(found);
    }

    @Test
    void aNewGameStartsOnTheSpawnOfTheFirstFloor() {
        GameSession session = GameSession.newGame(TOWER);

        assertEquals(1, session.maps().getCurrentMap().getFloorNumber());
        assertEquals(TOWER.floors().load(1).playerSpawn(), session.maps().getPlayerPosition());
        assertFalse(session.canUndo());
        assertTrue(session.maps().getCurrentMap().getMonsters().values().stream()
                .allMatch(monster -> monster.getCurrentDamage() != null), "落图后统一算好了伤害");
    }

    @Test
    void malformedFloorDefinitionsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new FloorDefinition(1, "r", List.of(), List.of(), List.of(), null));
    }
}
