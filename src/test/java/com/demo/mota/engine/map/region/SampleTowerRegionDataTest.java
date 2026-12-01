package com.demo.mota.engine.map.region;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 示例塔的区域数据回归（只读 JSON，不碰 JavaFX）。
 *
 * <p>对每个区域做一次「不经过检测格」的连通性搜索：门 / 暗墙 / 机关墙一律视作可通过（钥匙与机关另算），
 * 普通墙 / 岩浆墙 / 绿门（全塔没有绿钥匙）不可通过，楼梯在区域内部互相连通。据此断言：
 * 需计数的怪物与能力宝石都在检测格之前可达（否则检查永远过不去）、标了豁免的确实打不到、
 * 通往下一区域的楼梯只能经检测格到达。
 */
class SampleTowerRegionDataTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String LEVEL_DIR = "/assets/levels/";
    private static final String REGIONS = "/assets/json/regions.json";

    private record Cell(int floor, int x, int y) {}

    private static JsonNode read(String path) throws IOException {
        try (InputStream in = SampleTowerRegionDataTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "缺少资源 " + path);
            return MAPPER.readTree(in);
        }
    }

    private static List<RegionInfo> regions() throws IOException {
        List<RegionInfo> result = new ArrayList<>();
        for (JsonNode node : read(REGIONS).get("regions")) {
            List<Integer> floors = new ArrayList<>();
            node.get("floors").forEach(f -> floors.add(f.asInt()));
            result.add(new RegionInfo(node.get("regionId").asText(), node.get("name").asText(), floors));
        }
        return result;
    }

    private static Map<Integer, JsonNode> floorsOf(RegionInfo region) throws IOException {
        Map<Integer, JsonNode> floors = new TreeMap<>();
        for (int floor : region.floors()) {
            floors.put(floor, read(LEVEL_DIR + "floor_" + floor + ".json"));
        }
        return floors;
    }

    private static JsonNode tile(JsonNode floor, int x, int y) {
        return floor.get("tiles").get(y).get(x);
    }

    @Test
    void everyFloorDeclaresTheRegionOfTheManifest() throws IOException {
        RegionCatalog catalog = new RegionCatalog(regions());
        assertEquals(10, catalog.all().stream().mapToInt(r -> r.floors().size()).sum());
        for (RegionInfo region : catalog.all()) {
            for (Map.Entry<Integer, JsonNode> e : floorsOf(region).entrySet()) {
                assertEquals(region.regionId(), e.getValue().path("regionId").asText(null),
                        "第 " + e.getKey() + " 层的 regionId");
            }
        }
    }

    @Test
    void countableContentIsReachableBeforeTheGate() throws IOException {
        List<RegionInfo> regions = regions();
        RegionCatalog catalog = new RegionCatalog(regions);
        for (RegionInfo region : regions) {
            Map<Integer, JsonNode> floors = floorsOf(region);
            Set<Cell> reachable = explore(catalog, region, floors, false);

            for (Map.Entry<Integer, JsonNode> e : floors.entrySet()) {
                int floor = e.getKey();
                for (JsonNode m : e.getValue().get("monsters")) {
                    Cell cell = new Cell(floor, m.get("x").asInt(), m.get("y").asInt());
                    boolean exempt = m.path("clearExempt").asBoolean(false);
                    if (exempt) {
                        assertFalse(reachable.contains(cell), "豁免怪物应当打不到：" + cell);
                    } else {
                        assertTrue(reachable.contains(cell), "怪物在检测格之前不可达：" + cell);
                    }
                }
                for (JsonNode item : e.getValue().get("items")) {
                    if (!item.get("itemId").asText().startsWith("ability-gem")) continue;
                    if (item.path("clearExempt").asBoolean(false)) continue;
                    Cell cell = new Cell(floor, item.get("x").asInt(), item.get("y").asInt());
                    assertTrue(reachable.contains(cell), "能力宝石在检测格之前不可达：" + cell);
                }
            }
        }
    }

    @Test
    void exitStairsAreOnlyReachableThroughTheGate() throws IOException {
        List<RegionInfo> regions = regions();
        RegionCatalog catalog = new RegionCatalog(regions);
        int gatedRegions = 0;
        for (RegionInfo region : regions) {
            Map<Integer, JsonNode> floors = floorsOf(region);
            List<Cell> exits = stairs(catalog, region, floors, RegionRelation.FORWARD);
            boolean hasGate = floors.entrySet().stream().anyMatch(e -> hasGate(e.getValue()));
            if (hasGate) gatedRegions++;
            if (exits.isEmpty() || !hasGate) continue;

            Set<Cell> closed = explore(catalog, region, floors, false);
            Set<Cell> open = explore(catalog, region, floors, true);
            for (Cell exit : exits) {
                assertFalse(closed.contains(exit), "出口楼梯绕过了检测格：" + exit);
                assertTrue(open.contains(exit), "检测格开启后仍到不了出口楼梯：" + exit);
            }
        }
        // 示例塔：第 5 层与第 10 层各一个检测格
        assertEquals(2, gatedRegions);
    }

    @Test
    void regionsHoldEnoughKeysForTheirDoors() throws IOException {
        // 开局各色钥匙各 1 把，只计入第一个区域
        Map<String, Integer> carried = new HashMap<>(Map.of("yellow", 1, "blue", 1, "red", 1));
        for (RegionInfo region : regions()) {
            Map<String, Integer> keys = new HashMap<>(carried);
            Map<String, Integer> doors = new HashMap<>();
            for (JsonNode floor : floorsOf(region).values()) {
                for (JsonNode item : floor.get("items")) {
                    String id = item.get("itemId").asText();
                    if (id.startsWith("key-")) keys.merge(id.substring(id.lastIndexOf('-') + 1), 1, Integer::sum);
                }
                for (JsonNode row : floor.get("tiles")) {
                    for (JsonNode t : row) {
                        if ("DOOR".equals(t.get("type").asText())) doors.merge(t.get("keyColor").asText(), 1, Integer::sum);
                    }
                }
            }
            for (String color : List.of("yellow", "blue", "red")) {
                assertTrue(keys.getOrDefault(color, 0) >= doors.getOrDefault(color, 0),
                        region.regionId() + " 的" + color + "钥匙不够：" + keys + " / " + doors);
            }
            carried.clear();
        }
    }

    // ── 搜索 ─────────────────────────────────────────────

    private static boolean hasGate(JsonNode floor) {
        for (JsonNode row : floor.get("tiles")) {
            for (JsonNode t : row) {
                if ("REGION_GATE".equals(t.get("type").asText())) return true;
            }
        }
        return false;
    }

    /** 区域内指定方向的楼梯（FORWARD = 出口，BACKWARD = 从上一区域上来时的落脚处） */
    private static List<Cell> stairs(RegionCatalog catalog, RegionInfo region, Map<Integer, JsonNode> floors,
                                     RegionRelation relation) {
        List<Cell> result = new ArrayList<>();
        floors.forEach((floor, data) -> {
            JsonNode rows = data.get("tiles");
            for (int y = 0; y < rows.size(); y++) {
                for (int x = 0; x < rows.get(y).size(); x++) {
                    JsonNode t = rows.get(y).get(x);
                    if (!"FLOOR_SWITCHER".equals(t.get("type").asText())) continue;
                    if (catalog.relation(region, t.get("aimedFloorId").asInt()) == relation) {
                        result.add(new Cell(floor, x, y));
                    }
                }
            }
        });
        return result;
    }

    private static Set<Cell> explore(RegionCatalog catalog, RegionInfo region, Map<Integer, JsonNode> floors,
                                     boolean gatesOpen) {
        Deque<Cell> queue = new ArrayDeque<>();
        int first = region.floors().getFirst();
        JsonNode spawn = floors.get(first).get("playerSpawn");
        if (catalog.indexOf(region.regionId()) == 0 && spawn != null) {
            queue.add(new Cell(first, spawn.get("x").asInt(), spawn.get("y").asInt()));
        }
        // 从上一区域上来的落脚处：本区域里往回走的楼梯
        queue.addAll(stairs(catalog, region, floors, RegionRelation.BACKWARD));
        assertFalse(queue.isEmpty(), region.regionId() + " 没有入口");

        Set<Cell> seen = new HashSet<>(queue);
        while (!queue.isEmpty()) {
            Cell c = queue.poll();
            JsonNode here = tile(floors.get(c.floor()), c.x(), c.y());
            if ("FLOOR_SWITCHER".equals(here.get("type").asText())) {
                int target = here.get("aimedFloorId").asInt();
                if (region.contains(target)) {
                    Cell landing = new Cell(target, here.get("targetSpawnX").asInt(), here.get("targetSpawnY").asInt());
                    if (seen.add(landing)) queue.add(landing);
                }
            }
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                int nx = c.x() + d[0], ny = c.y() + d[1];
                JsonNode rows = floors.get(c.floor()).get("tiles");
                if (ny < 0 || ny >= rows.size() || nx < 0 || nx >= rows.get(ny).size()) continue;
                if (!passable(rows.get(ny).get(nx), gatesOpen)) continue;
                Cell next = new Cell(c.floor(), nx, ny);
                if (seen.add(next)) queue.add(next);
            }
        }
        return seen;
    }

    private static boolean passable(JsonNode t, boolean gatesOpen) {
        return switch (t.get("type").asText()) {
            case "BACKGROUND", "TRICKY", "FLOOR_SWITCHER" -> true;
            case "DOOR" -> !"green".equals(t.get("keyColor").asText());
            case "WALL" -> "DARK".equals(t.get("wallType").asText());
            case "REGION_GATE" -> gatesOpen;
            default -> false;
        };
    }
}
