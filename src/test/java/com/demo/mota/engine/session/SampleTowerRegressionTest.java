package com.demo.mota.engine.session;

import com.demo.mota.content.ContentLoader;
import com.demo.mota.content.ContentSource;
import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.enums.Direction;
import com.demo.mota.engine.enums.KeyColor;
import com.demo.mota.engine.event.BattleHandler;
import com.demo.mota.engine.event.MoveResult;
import com.demo.mota.engine.map.GameMap;
import com.demo.mota.engine.map.MapManager;
import com.demo.mota.engine.map.Position;
import com.demo.mota.engine.map.region.RegionInfo;
import com.demo.mota.engine.snapshot.UndoHistory;
import com.demo.mota.engine.state.PlayerStateManager;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 示例塔的行为回归（「金标」对照）：把整座塔跑一遍、逐行记下结果，与 {@code golden/sample-tower.txt} 比对。
 *
 * <ul>
 *   <li>每一层：地块类型、每只怪物对开局玩家的伤害 / 分级 / 回合数、每个道具；</li>
 *   <li>一次 6000 步的确定性探索（固定随机种子，优先走去得少的格子）：每一步的结果类型、说明与玩家状态，
 *       每 37 步撤销一次、死了就撤销——覆盖走动、战斗胜负、拾取、开门、暗墙、换层、区域检测格与撤销。</li>
 * </ul>
 *
 * <p>引擎重构（行为不变）后跑它，任何一行不同都说明规则被改动了；楼层换存储格式（如 Tiled）后，
 * 它也能证明新格式读出来的塔与原来一模一样。<b>有意</b>修改了塔的数据或规则时，
 * 用 {@code -Dgolden.update=true} 重新生成金标文件，并在提交里说明原因。
 */
class SampleTowerRegressionTest {

    private static final String GOLDEN = "/golden/sample-tower.txt";
    private static final Path GOLDEN_SOURCE = Path.of("src/test/resources/golden/sample-tower.txt");

    private static final int STEPS = 6000;
    private static final long SEED = 20261022L;

    @Test
    void sampleTowerBehavesExactlyAsRecorded() throws IOException {
        List<String> actual = run(ContentLoader.load(ContentSource.getInstance()));

        if (Boolean.getBoolean("golden.update")) {
            Files.createDirectories(GOLDEN_SOURCE.getParent());
            Files.write(GOLDEN_SOURCE, actual, StandardCharsets.UTF_8);
            return;
        }
        List<String> expected = readGolden();
        for (int i = 0; i < Math.max(expected.size(), actual.size()); i++) {
            String want = i < expected.size() ? expected.get(i) : "<无>";
            String got = i < actual.size() ? actual.get(i) : "<无>";
            if (!want.equals(got)) {
                fail("第 " + (i + 1) + " 行与金标不同（有意修改塔的数据时用 -Dgolden.update=true 重新生成）\n"
                        + "  期望：" + want + "\n  实际：" + got);
            }
        }
    }

    private static List<String> readGolden() throws IOException {
        try (InputStream in = SampleTowerRegressionTest.class.getResourceAsStream(GOLDEN)) {
            assertNotNull(in, "缺少金标文件 " + GOLDEN + "，先用 -Dgolden.update=true 生成");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    private static List<String> run(TowerContent content) {
        List<String> lines = new ArrayList<>();
        dumpFloors(content, lines);
        walk(content, lines);
        return lines;
    }

    /** 每一层的地块、怪物伤害（对开局玩家）与道具 */
    private static void dumpFloors(TowerContent content, List<String> lines) {
        PlayerStateManager initial = GameSession.newGame(content).player();
        for (RegionInfo region : content.regions().all()) {
            MapManager maps = new MapManager(content.regions(), content.floors(), content.mapFactory());
            maps.enterRegion(region.regionId());
            for (int floor : region.floors()) {
                maps.loadFloor(floor);
                GameMap map = maps.getCurrentMap();
                new BattleHandler().recalculateAllDamage(initial, map);
                lines.add("FLOOR " + floor + " " + region.regionId());
                StringBuilder grid = new StringBuilder();
                for (int y = 0; y < GameMap.SIDE; y++) {
                    for (int x = 0; x < GameMap.SIDE; x++) {
                        grid.append(map.getTileAt(new Position(x, y)).getClass().getSimpleName().charAt(0));
                    }
                    grid.append('|');
                }
                lines.add("  tiles " + grid);
                sorted(map.getMonsters()).forEach(e -> lines.add("  M " + pos(e.getKey()) + " "
                        + e.getValue().getCharacterId() + " dmg=" + e.getValue().getCurrentDamage() + " "
                        + e.getValue().getCurrentDamageRange() + " r=" + e.getValue().getCurrentRounds()));
                sorted(map.getItems()).forEach(e -> lines.add("  I " + pos(e.getKey()) + " " + e.getValue().getItemId()));
            }
        }
    }

    /** 确定性探索：优先走向去得少的格子，定期撤销，死了就撤销 */
    private static void walk(TowerContent content, List<String> lines) {
        GameSession session = GameSession.newGame(content);
        Random random = new Random(SEED);
        Direction[] dirs = Direction.values();
        Map<String, Integer> visits = new HashMap<>();
        for (int step = 0; step < STEPS; step++) {
            if (session.player().isDead() || step % 37 == 36) {
                if (session.canUndo()) {
                    UndoHistory history = session.undoHistory();
                    UndoHistory.Entry entry = history.pop();
                    session = GameSession.restore(content, entry.snapshot(), history);
                    lines.add(step + " UNDO " + entry.label() + " " + state(session));
                    continue;
                }
                if (session.player().isDead()) break;
            }
            Position at = session.maps().getPlayerPosition();
            int floorNow = session.maps().getCurrentMap().getFloorNumber();
            visits.merge(floorNow + pos(at), 1, Integer::sum);
            Direction chosen = null;
            int best = Integer.MAX_VALUE;
            int offset = random.nextInt(4);
            for (int k = 0; k < 4; k++) {
                Direction candidate = dirs[(k + offset) % 4];
                Position target = targetOf(at, candidate);
                int score = visits.getOrDefault(floorNow + pos(target), 0) + (target.equals(at) ? 1000 : 0);
                if (score < best) {
                    best = score;
                    chosen = candidate;
                }
            }
            visits.merge(floorNow + pos(targetOf(at, chosen)), 3, Integer::sum);
            MoveResult result = session.move(chosen);
            lines.add(step + " " + chosen + " " + result.type() + " " + result.detail() + " " + state(session));
        }
    }

    /** 相邻格；走出地图时原地不动（与探索的打分规则配合：撞边界的方向几乎不会被选中） */
    private static Position targetOf(Position at, Direction direction) {
        Position next = at.adjacent(direction);
        return next == null ? at : next;
    }

    private static <T> List<Map.Entry<Position, T>> sorted(Map<Position, T> cells) {
        return cells.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Position, T> e) -> e.getKey().y())
                        .thenComparing(e -> e.getKey().x()))
                .toList();
    }

    private static String pos(Position p) {
        return "(" + p.x() + "," + p.y() + ")";
    }

    private static String state(GameSession session) {
        PlayerStateManager p = session.player();
        MapManager m = session.maps();
        return "hp=" + p.getCurrentHP() + "/" + p.getMaxHP() + " atk=" + p.getEffectiveATK() + " def=" + p.getEffectiveDEF()
                + " gold=" + p.getCurrentGoldAmount() + " lv=" + p.getLevelNumber() + " exp=" + p.getCurrentExp()
                + " keys=" + p.getKeyCount(KeyColor.YELLOW) + p.getKeyCount(KeyColor.BLUE) + p.getKeyCount(KeyColor.RED)
                + " f=" + m.getCurrentMap().getFloorNumber() + " " + m.getCurrentRegion().regionId()
                + " at=" + pos(m.getPlayerPosition()) + " dir=" + p.getCurrentDirection()
                + " skills=" + p.getSkills().size() + " undo=" + session.undoHistory().size();
    }
}
