package com.demo.mota.engine.state;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.enums.KeyColor;
import com.demo.mota.engine.enums.StateType;
import com.demo.mota.engine.item.Equipment;
import com.demo.mota.engine.skill.SkillCast;
import com.demo.mota.engine.skill.preset.PresetEditResult;
import com.demo.mota.engine.skill.preset.PresetSlotView;
import com.demo.mota.engine.snapshot.PlayerSnapshot;
import com.demo.mota.engine.state.level.LevelUpResult;
import com.demo.mota.engine.testing.TestTower;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 玩家状态（不再依赖 JavaFX 与配置单例，按内存里的小塔构造） */
class PlayerStateManagerTest {

    private static final TowerContent TOWER = TestTower.with();

    private static PlayerStateManager newPlayer() {
        return new PlayerStateManager(TOWER.player(), TOWER);
    }

    private static Equipment sword() {
        return (Equipment) TOWER.items().create("sword");
    }

    private static List<String> castIds(PlayerStateManager player) {
        return player.getBattleSkillCasts().stream().map(cast -> cast.skill().skillId() + "@" + cast.castRound()).toList();
    }

    @Test
    void startsFromTheTowerDefinitionWithOneKeyOfEachColor() {
        PlayerStateManager player = newPlayer();

        assertEquals(GameNumber.of(100), player.getCurrentHP());
        assertEquals(GameNumber.of(100), player.getMaxHP());
        assertEquals(GameNumber.of(10), player.getEffectiveATK());
        assertEquals(1, player.getLevelNumber());
        assertEquals(1, player.getKeyCount(KeyColor.YELLOW));
        assertEquals(1, player.getKeyCount(KeyColor.BLUE));
        assertEquals(1, player.getKeyCount(KeyColor.RED));
    }

    @Test
    void presetSkillFallsBackToNormalAttackWhileItsEquipmentIsOff() {
        PlayerStateManager player = newPlayer();
        Equipment sword = sword();
        player.gainItem(sword);
        assertTrue(player.equip(sword, 0));
        assertEquals(PresetEditResult.OK, player.assignPresetSlot(0, 1, "s-equip"));
        assertEquals(List.of("s-equip@1"), castIds(player));

        player.unequip(0);

        assertEquals(List.of(), castIds(player), "卸下装备后该格按普攻");
        List<PresetSlotView> slots = player.getArmedPresetSlots();
        assertEquals(1, slots.size());
        assertFalse(slots.get(0).effective(), "预设本身不动，只是画灰");

        player.equip(sword, 0);
        assertEquals(List.of("s-equip@1"), castIds(player), "穿回来自动恢复");
    }

    @Test
    void equipmentBonusOnlyCountsWhileWorn() {
        PlayerStateManager player = newPlayer();
        Equipment sword = sword();
        player.gainItem(sword);

        assertEquals(GameNumber.of(10), player.getEffectiveATK());
        player.equip(sword, 0);
        assertEquals(GameNumber.of(20), player.getEffectiveATK());
    }

    @Test
    void levelUpAppliesBonusesThenFullHealsAndLearnsSkills() {
        PlayerStateManager player = newPlayer();
        player.updateState(StateType.HP, GameNumber.of(30));

        LevelUpResult result = player.updateLevel(GameNumber.of(5));

        assertTrue(result.didLevelUp());
        assertEquals(2, player.getLevelNumber());
        assertEquals(GameNumber.of(150), player.getMaxHP(), "默认加成：生命上限 +50");
        assertEquals(GameNumber.of(150), player.getCurrentHP(), "2 级回满的是升级后的新上限");
        assertEquals(List.of("s-learn"), player.getSkills().stream().map(s -> s.skillId()).toList());
    }

    @Test
    void notEnoughExperienceIsNotALevelUp() {
        PlayerStateManager player = newPlayer();

        LevelUpResult result = player.updateLevel(GameNumber.of(4));

        assertFalse(result.didLevelUp());
        assertEquals(GameNumber.of(4), player.getCurrentExp());
    }

    @Test
    void snapshotRoundTripRestoresTheSameState() {
        PlayerStateManager player = newPlayer();
        Equipment sword = sword();
        player.gainItem(sword);
        player.equip(sword, 2);
        player.assignPresetSlot(0, 0, "s-equip");
        player.updateLevel(GameNumber.of(5));
        player.consumeKey(KeyColor.RED);
        PlayerSnapshot snapshot = player.toSnapshot();

        PlayerStateManager restored = newPlayer();
        restored.applySnapshot(snapshot);

        assertEquals(snapshot, restored.toSnapshot());
        assertEquals(List.of("s-equip@0"), castIds(restored));
        assertEquals(0, restored.getKeyCount(KeyColor.RED));
    }

    @Test
    void snapshotEntriesMissingFromTheCatalogAreSkipped() {
        PlayerStateManager player = newPlayer();
        Equipment sword = sword();
        player.gainItem(sword);
        player.equip(sword, 0);
        PlayerSnapshot snapshot = player.toSnapshot();
        PlayerSnapshot tampered = new PlayerSnapshot(snapshot.baseStats(), snapshot.direction(),
                snapshot.levelNumber(), snapshot.experience(), snapshot.gold(), snapshot.keyCounts(),
                List.of("removed-item", "sword"), List.of(1), snapshot.equipmentSets(), snapshot.skills(),
                snapshot.presets(), snapshot.armedIndex(), snapshot.genericItems(), snapshot.auxiliaryItems());

        PlayerStateManager restored = newPlayer();
        restored.applySnapshot(tampered);

        assertEquals(1, restored.getEquipmentsOwned().size(), "查不到的道具跳过");
        assertEquals("sword", restored.getEquipped(0).getItemId(), "其余下标不错位");
    }

    @Test
    void castsFollowTheArmedPresetRounds() {
        PlayerStateManager player = newPlayer();
        player.updateLevel(GameNumber.of(5));
        player.assignPresetSlot(0, 3, "s-learn");

        List<SkillCast> casts = player.getBattleSkillCasts();

        assertEquals(1, casts.size());
        assertEquals(3, casts.get(0).castRound());
    }
}
