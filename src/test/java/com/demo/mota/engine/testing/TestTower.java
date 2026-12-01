package com.demo.mota.engine.testing;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.catalog.ItemCatalog;
import com.demo.mota.engine.catalog.ItemDefinition;
import com.demo.mota.engine.catalog.LevelTable;
import com.demo.mota.engine.catalog.LevelTable.BonusDefinition;
import com.demo.mota.engine.catalog.LevelTable.LevelDefinition;
import com.demo.mota.engine.catalog.MonsterCatalog;
import com.demo.mota.engine.catalog.MonsterDefinition;
import com.demo.mota.engine.catalog.PlayerDefinition;
import com.demo.mota.engine.catalog.SkillCatalog;
import com.demo.mota.engine.catalog.SkillDefinition;
import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.enums.Direction;
import com.demo.mota.engine.enums.KeyColor;
import com.demo.mota.engine.enums.WallType;
import com.demo.mota.engine.map.GameMap;
import com.demo.mota.engine.map.Position;
import com.demo.mota.engine.map.floor.FloorDefinition;
import com.demo.mota.engine.map.floor.FloorDefinition.Placement;
import com.demo.mota.engine.map.floor.TileSpec;
import com.demo.mota.engine.map.region.RegionCatalog;
import com.demo.mota.engine.map.region.RegionInfo;
import com.demo.mota.engine.rules.GameRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 测试用的小塔（全在内存里）：两个区域（区域一 = 第 1、2 层，区域二 = 第 3 层），一套最小的技能 / 道具 / 怪物 / 等级表。
 * 楼层用 {@link Floor} 按需搭，没给出的楼层是四周围墙、中间空地的空房间。
 *
 * <p>玩家开局：生命 100 / 攻 10 / 防 10，朝下，各色钥匙各 1 把（开局钥匙组 {@code key-001-*}）。
 * 怪物（对开局玩家）：
 * <ul>
 *   <li>{@code slime}：生命 20 / 攻 20 / 防 0，两回合打死，挨 10 点；金币 1、经验 1</li>
 *   <li>{@code boss}：打不过（必死）</li>
 *   <li>{@code rich}：一碰就死、不掉血，给 10 点经验（够升一级）</li>
 *   <li>{@code guard}：与 slime 同样强度，用来绑机关墙</li>
 * </ul>
 */
public final class TestTower {

    public static final String REGION_1 = "r1";
    public static final String REGION_2 = "r2";

    private TestTower() {
    }

    /** 由给定楼层组成的塔（没给的楼层是空房间） */
    public static TowerContent with(Floor... floors) {
        Map<Integer, FloorDefinition> byNumber = new HashMap<>();
        for (Floor floor : floors) {
            byNumber.put(floor.number, floor.build());
        }
        return new TowerContent(GameRules.DEFAULT, regions(), skills(), items(), monsters(), levels(), player(),
                number -> byNumber.computeIfAbsent(number, n -> floor(n).spawn(6, 6).build()));
    }

    /** 一层空房间：四周围墙、中间是空地；出生点等由调用方补 */
    public static Floor floor(int number) {
        return new Floor(number, number <= 2 ? REGION_1 : REGION_2);
    }

    public static RegionCatalog regions() {
        return new RegionCatalog(List.of(
                new RegionInfo(REGION_1, "区域一", List.of(1, 2)),
                new RegionInfo(REGION_2, "区域二", List.of(3))));
    }

    public static SkillCatalog skills() {
        return new SkillCatalog(List.of(
                new SkillDefinition("s-equip", "装备技", "ACTIVE", "", null, "round-damage-multiplier",
                        Map.of("multiplier", 2.0), null, null),
                new SkillDefinition("s-learn", "习得技", "ACTIVE", "", null, "round-damage-multiplier",
                        Map.of("multiplier", 2.0), null, null)));
    }

    public static ItemCatalog items() {
        return new ItemCatalog(List.of(
                key("key-001-yellow", "yellow"), key("key-001-blue", "blue"), key("key-001-red", "red"),
                item("gem-atk", "AbilityGem", Map.of("abilityType", "attack", "abilityValue", 5)),
                item("potion", "Portion", Map.of("healingAmount", 100)),
                item("sword", "Equipment", Map.of("stats", Map.of("attack", 10), "skills", List.of("s-equip"),
                        "slotType", "weapon"))), skills());
    }

    public static MonsterCatalog monsters() {
        return new MonsterCatalog(List.of(
                monster("slime", 20, 20, 0, 1, 1),
                monster("guard", 20, 20, 0, 1, 1),
                monster("boss", 1000, 100, 0, 0, 0),
                monster("rich", 1, 0, 0, 0, 10)), skills());
    }

    /** 1 级 → 2 级要 5 点经验；2 级习得 {@code s-learn} 并回满；默认加成：生命上限 +50 */
    public static LevelTable levels() {
        return new LevelTable(List.of(new BonusDefinition("maxHealth", "flat", 50)), List.of(
                new LevelDefinition(1, "1级", GameNumber.of(5), null, null, null),
                new LevelDefinition(2, "2级", GameNumber.of(10), null, true, List.of("s-learn")),
                new LevelDefinition(3, "3级", GameNumber.of(100), null, null, null)));
    }

    public static PlayerDefinition player() {
        return new PlayerDefinition("hero", "勇者", GameNumber.of(100), GameNumber.of(100),
                GameNumber.of(10), GameNumber.of(10), Direction.DOWN);
    }

    private static ItemDefinition key(String id, String color) {
        return item(id, "Key", Map.of("keyColor", color));
    }

    private static ItemDefinition item(String id, String type, Map<String, Object> parameters) {
        return new ItemDefinition(id, type, id, "", 0, true, false, parameters, null);
    }

    private static MonsterDefinition monster(String id, long hp, long atk, long def, long gold, long exp) {
        return new MonsterDefinition(id, id, GameNumber.of(hp), GameNumber.of(atk), GameNumber.of(def),
                gold, GameNumber.of(exp), null, List.of(), List.of());
    }

    /** 一层楼的搭建器：默认四周围墙、中间空地 */
    public static final class Floor {
        private final int number;
        private final String regionId;
        private final TileSpec[][] tiles = new TileSpec[GameMap.SIDE][GameMap.SIDE];
        private final List<Placement> items = new ArrayList<>();
        private final List<Placement> monsters = new ArrayList<>();
        private Position spawn;

        private Floor(int number, String regionId) {
            this.number = number;
            this.regionId = regionId;
            for (int y = 0; y < GameMap.SIDE; y++) {
                for (int x = 0; x < GameMap.SIDE; x++) {
                    boolean border = x == 0 || y == 0 || x == GameMap.SIDE - 1 || y == GameMap.SIDE - 1;
                    tiles[y][x] = border ? new TileSpec.Wall("bg", WallType.NORMAL, "wall") : new TileSpec.Background("bg");
                }
            }
        }

        public Floor spawn(int x, int y) {
            spawn = new Position(x, y);
            return this;
        }

        public Floor ground(int x, int y) {
            tiles[y][x] = new TileSpec.Background("bg");
            return this;
        }

        public Floor wall(int x, int y) {
            tiles[y][x] = new TileSpec.Wall("bg", WallType.NORMAL, "wall");
            return this;
        }

        public Floor darkWall(int x, int y) {
            tiles[y][x] = new TileSpec.Wall("bg", WallType.DARK, "wall");
            return this;
        }

        public Floor door(int x, int y, KeyColor color) {
            tiles[y][x] = new TileSpec.Door("bg", color, "door");
            return this;
        }

        public Floor stairs(int x, int y, int targetFloor, int spawnX, int spawnY) {
            tiles[y][x] = new TileSpec.Stairs("bg", targetFloor, "stairs", spawnX, spawnY);
            return this;
        }

        public Floor tricky(int x, int y, String... boundMonsterIds) {
            tiles[y][x] = new TileSpec.Tricky("bg", List.of(boundMonsterIds), "tricky");
            return this;
        }

        public Floor gate(int x, int y) {
            tiles[y][x] = new TileSpec.RegionGate("bg", "gate");
            return this;
        }

        public Floor item(String id, int x, int y) {
            items.add(new Placement(id, x, y, false));
            return this;
        }

        public Floor monster(String id, int x, int y) {
            return monster(id, x, y, false);
        }

        public Floor monster(String id, int x, int y, boolean clearExempt) {
            monsters.add(new Placement(id, x, y, clearExempt));
            return this;
        }

        FloorDefinition build() {
            List<List<TileSpec>> rows = new ArrayList<>();
            for (TileSpec[] row : tiles) {
                rows.add(List.of(row));
            }
            return new FloorDefinition(number, regionId, rows, items, monsters, spawn);
        }
    }
}
