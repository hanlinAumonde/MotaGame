package com.demo.mota.engine.skill.effect.builtin;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.battle.BattleResult;
import com.demo.mota.engine.battle.BattleSimulator;
import com.demo.mota.engine.battle.BattleSnapshot;
import com.demo.mota.engine.skill.effect.BattleSide;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 基准战斗：玩家 攻20/防0，怪物 生命100/攻10/防0 → 每回合打 20，第 5 回合击杀，挨打 4 次共 40。
 */
class RoundScopedEffectTest {

    private static final BattleSnapshot PLAYER = new BattleSnapshot(
            GameNumber.of(1000), GameNumber.of(20), GameNumber.ZERO);
    private static final BattleSnapshot MONSTER = new BattleSnapshot(
            GameNumber.of(100), GameNumber.of(10), GameNumber.ZERO);

    @Test
    void baseline() {
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER);
        assertEquals(5, result.rounds());
        assertEquals(GameNumber.of(40), result.totalDamage());
    }

    @Test
    void damageMultiplierOnlyAffectsCastRound() {
        // 第 1 回合 ×2：40/20/20/20 → 第 4 回合击杀，挨打 3 次
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new RoundDamageMultiplierEffect(BattleSide.PLAYER, 1, 2.0)));
        assertEquals(4, result.rounds());
        assertEquals(GameNumber.of(30), result.totalDamage());
    }

    @Test
    void damageMultiplierBeforeBattleHasNoEffect() {
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new RoundDamageMultiplierEffect(BattleSide.PLAYER, 0, 2.0)));
        assertEquals(GameNumber.of(40), result.totalDamage());
    }

    @Test
    void stunSkipsMonsterAttackInCastRound() {
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new RoundStunEffect(BattleSide.MONSTER, 2, 1)));
        assertEquals(5, result.rounds());
        assertEquals(GameNumber.of(30), result.totalDamage());
    }

    @Test
    void extraStrikeBeforeBattleActsAsFirstStrike() {
        // 战前先打 20：剩 80，第 4 回合击杀，挨打 3 次
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new ExtraStrikeEffect(BattleSide.PLAYER, 0, 1, 1.0)));
        assertEquals(4, result.rounds());
        assertEquals(GameNumber.of(30), result.totalDamage());
    }

    @Test
    void extraStrikeInRoundAddsDamageToThatRound() {
        // 第 2 回合多打 20：20/40/20/20 → 第 4 回合击杀
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new ExtraStrikeEffect(BattleSide.PLAYER, 2, 1, 1.0)));
        assertEquals(4, result.rounds());
        assertEquals(GameNumber.of(30), result.totalDamage());
    }

    @Test
    void castRoundBeyondBattleLengthDoesNothing() {
        BattleResult result = BattleSimulator.simulate(PLAYER, MONSTER,
                List.of(new RoundDamageMultiplierEffect(BattleSide.PLAYER, 9, 2.0)));
        assertEquals(GameNumber.of(40), result.totalDamage());
    }
}
