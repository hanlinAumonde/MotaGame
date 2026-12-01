package com.demo.mota.engine.save;

import com.demo.mota.engine.enums.Direction;
import com.demo.mota.engine.enums.KeyColor;
import com.demo.mota.engine.enums.StateType;
import com.demo.mota.engine.snapshot.FloorState;
import com.demo.mota.engine.snapshot.GameSnapshot;
import com.demo.mota.engine.snapshot.PlayerSnapshot;
import com.demo.mota.engine.snapshot.WorldSnapshot;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class SaveRepositoryTest {

    @TempDir
    Path dir;

    private SaveRepository repository() {
        return new SaveRepository(dir, 3, SaveMigrations.standard());
    }

    private static final SaveMeta META = new SaveMeta("2026-10-17 12:00", "第一区域", 3, 5, "1200");

    /** 一份内容尽量齐全的快照：大数值、装备下标、技能来源、预设里的普攻格、地图变化 */
    private static GameSnapshot sampleSnapshot() {
        PlayerSnapshot player = new PlayerSnapshot(
                Map.of(StateType.HP, "123456789012345678901234567890", StateType.MAX_HP, "2000",
                        StateType.ATK, "17", StateType.DEF, "13"),
                Direction.LEFT, 5, "42", 300,
                Map.of(KeyColor.YELLOW, 3, KeyColor.BLUE, 1),
                List.of("sword-001", "sword-001"),
                List.of(-1, 1, -1),
                List.of(new PlayerSnapshot.EquipmentSetSnapshot(true, List.of(0, -1, -1))),
                List.of(new PlayerSnapshot.OwnedSkillSnapshot("skill-quick-draw", true, List.of(0, 1), true)),
                List.of(new PlayerSnapshot.PresetSnapshot("预设1", Arrays.asList("skill-a", null, "skill-b"))),
                0,
                List.of(new PlayerSnapshot.ItemStack("FloorJumper-001", 2)),
                List.of("monster-book-001"));
        WorldSnapshot world = new WorldSnapshot("region-1", 3, 6, 7, List.of(
                new FloorState(1, List.of(new FloorState.Cell(1, 2)), List.of(), List.of(new FloorState.Cell(4, 4)),
                        List.of(new FloorState.TrickyBinding(5, 7, List.of("m-a"))))));
        return new GameSnapshot(player, world);
    }

    @Test
    void writeThenReadRoundTrips() throws Exception {
        SaveRepository repo = repository();
        GameSnapshot snapshot = sampleSnapshot();
        repo.write("slot_02", META, snapshot);

        SaveFile read = repo.read("slot_02");
        assertEquals(SaveMigrations.CURRENT_VERSION, read.version());
        assertEquals(META, read.meta());
        assertEquals(snapshot, read.snapshot());
        assertFalse(Files.exists(dir.resolve("slot_02.json.tmp")), "临时文件已被替换掉");
    }

    @Test
    void slotIndexListsAutoFirstAndTracksWrites() throws Exception {
        SaveRepository repo = repository();
        List<SaveSlotInfo> slots = repo.refresh();
        assertEquals(List.of("auto", "slot_01", "slot_02", "slot_03"), slots.stream().map(SaveSlotInfo::slotId).toList());
        assertEquals("自动存档", slots.get(0).name());
        assertEquals("存档 03", slots.get(3).name());
        assertTrue(slots.stream().allMatch(SaveSlotInfo::isEmpty));
        assertFalse(repo.hasAnySave());

        repo.write(SaveRepository.AUTO_SLOT, META, sampleSnapshot());
        assertTrue(repo.hasAnySave(), "写入后不必重新扫描索引就已更新");
        assertEquals(META, repo.getSlots().get(0).meta());
        assertEquals(repo.getSlots(), repository().refresh(), "与重新扫描磁盘的结果一致");
    }

    @Test
    void brokenFilesAreMarkedCorruptedInsteadOfThrowing() throws Exception {
        Files.writeString(dir.resolve("slot_01.json"), "{ not json");
        Files.writeString(dir.resolve("slot_02.json"), "[1, 2]");
        Files.writeString(dir.resolve("slot_03.json"), "{\"version\": 1, \"meta\": null}");

        List<SaveSlotInfo> slots = repository().refresh();
        assertEquals(SaveSlotInfo.Status.CORRUPTED, slots.get(1).status());
        assertEquals(SaveSlotInfo.Status.CORRUPTED, slots.get(2).status());
        assertEquals(SaveSlotInfo.Status.CORRUPTED, slots.get(3).status(), "缺少快照本体");
        SaveException e = assertThrows(SaveException.class, () -> repository().read("slot_01"));
        assertEquals(SaveSlotInfo.Status.CORRUPTED, e.getStatus());
        assertEquals(SaveSlotInfo.Status.EMPTY,
                assertThrows(SaveException.class, () -> repository().read("auto")).getStatus());
    }

    @Test
    void unknownFieldsAreIgnoredAndMissingFieldsDefault() throws Exception {
        Files.writeString(dir.resolve("slot_01.json"), """
                {
                  "version": 1,
                  "addedInAFutureMinorUpdate": {"x": 1},
                  "meta": {"savedAt": "2026-01-01 00:00", "floor": 2, "somethingNew": true},
                  "snapshot": {
                    "player": {"levelNumber": 3, "gold": 10},
                    "world": {"regionId": "region-1", "currentFloor": 2, "playerX": 1, "playerY": 1}
                  }
                }
                """);
        SaveFile read = repository().read("slot_01");
        assertEquals(2, read.meta().floor());
        PlayerSnapshot player = read.snapshot().player();
        assertEquals(3, player.levelNumber());
        assertTrue(player.equipmentsOwned().isEmpty(), "缺省的集合字段按空处理");
        assertTrue(player.baseStats().isEmpty());
        assertTrue(read.snapshot().world().floors().isEmpty());
    }

    @Test
    void tooNewVersionIsReportedSeparately() throws Exception {
        Files.writeString(dir.resolve("slot_01.json"), "{\"version\": 99, \"snapshot\": {}}");
        assertEquals(SaveSlotInfo.Status.TOO_NEW, repository().refresh().get(1).status());
    }

    @Test
    void olderVersionIsMigratedStepByStep() throws Exception {
        // 假想 v0 把楼层号叫 floorNo，v1 改名为 currentFloor
        UnaryOperator<ObjectNode> renameFloor = root -> {
            ObjectNode world = (ObjectNode) root.path("snapshot").path("world");
            world.set("currentFloor", world.remove("floorNo"));
            return root;
        };
        SaveRepository repo = new SaveRepository(dir, 3, new SaveMigrations(1, Map.of(0, renameFloor)));
        Files.writeString(dir.resolve("slot_01.json"), """
                {"version": 0, "snapshot": {"player": {}, "world": {"regionId": "region-1", "floorNo": 4}}}
                """);

        SaveFile read = repo.read("slot_01");
        assertEquals(1, read.version());
        assertEquals(4, read.snapshot().world().currentFloor());
    }

    @Test
    void missingMigrationStepIsReportedAsUnsupported() throws Exception {
        SaveRepository repo = new SaveRepository(dir, 3, new SaveMigrations(2, Map.of()));
        Files.writeString(dir.resolve("slot_01.json"), "{\"version\": 1, \"snapshot\": {}}");
        assertEquals(SaveSlotInfo.Status.UNSUPPORTED, repo.refresh().get(1).status());
    }
}
