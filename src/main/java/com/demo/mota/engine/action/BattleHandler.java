package com.demo.mota.engine.action;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.map.GameMap;
import com.demo.mota.engine.map.Position;
import com.demo.mota.engine.skill.SkillCast;
import com.demo.mota.engine.skill.cost.SkillCostRegistry;
import com.demo.mota.engine.skill.effect.SkillEffectResolver;
import com.demo.mota.engine.state.PlayerStateManager;
import com.demo.mota.engine.state.StateType;
import com.demo.mota.engine.state.level.LevelUpResult;
import com.demo.mota.engine.state.monster.DamageRange;
import com.demo.mota.engine.state.monster.Monster;

public class BattleHandler {

    /**
     * 一场战斗的结算。
     *
     * @param won     是否击败了怪物
     * @param damage  玩家实际掉的血
     * @param levelUp 获胜后的经验结算（没升级时 {@code didLevelUp()} 为 false）；输了为 null
     */
    public record BattleReport(boolean won, GameNumber damage, LevelUpResult levelUp) {
    }

    /**
     * 结算一场战斗。
     *
     * <p><b>不再拒绝致命战斗</b>：撞上去就是打，血照扣，扣光了就是死。
     * 地图上的红色伤害数字因此从「这只怪不能碰」变成了「碰了会死」的警告，
     * 要不要冒险交给玩家。判死不在这里做——扣完血由调用链上层统一检查
     * {@code PlayerStateManager.isDead()}，好让岩浆、毒这些将来的掉血途径共用一个判定点。
     *
     * @return 结算结果；{@code won} 为 false 表示玩家在这一战里倒下了
     */
    public BattleReport executeBattle(PlayerStateManager player, GameMap map, Position monsterPos) {
        Monster monster = map.getMonsterAt(monsterPos);
        if (monster == null) {
            return new BattleReport(true, GameNumber.ZERO, null);
        }

        GameNumber currentHealth = player.getCurrentHP();

        // OVER_KILL：打不动（伤害为 0 或回合超限），耗到最后倒下的只会是玩家
        if (monster.getCurrentDamageRange() == DamageRange.OVER_KILL) {
            player.updateState(StateType.HP, GameNumber.ZERO);
            return new BattleReport(false, currentHealth, null);
        }

        // 预计算伤害即打完这一战要挨的总伤害；够不够扛得住只看当前生命值
        GameNumber damage = monster.getCurrentDamage();
        if (damage.compareTo(currentHealth) >= 0) {
            player.updateState(StateType.HP, GameNumber.ZERO);
            return new BattleReport(false, currentHealth, null);
        }

        player.updateState(StateType.HP, currentHealth.minus(damage));
        payActiveSkillCosts(player, monster.getCurrentRounds());

        player.updateGoldAmount(monster.getGoldReward());
        LevelUpResult levelUp = player.updateLevel(monster.getExperienceReward());

        return new BattleReport(true, damage, levelUp);
    }

    /**
     * 支付本场实际释放了的主动技能的消耗：战前（第 0 回合）一定放出，
     * 第 r 回合的技能只有战斗打到了第 r 回合才算放出——怪物提前倒下，后面排的技能不扣。
     * 参与结算的释放与伤害预览出自同一份 {@code affordableCasts}，扣的正是算进伤害的那一批。
     */
    private void payActiveSkillCosts(PlayerStateManager player, int rounds) {
        SkillCostRegistry costs = SkillCostRegistry.getInstance();
        for (SkillCast cast : SkillEffectResolver.affordableCasts(player)) {
            if (!cast.isPassive() && cast.castRound() <= rounds) {
                costs.pay(cast, player);
            }
        }
    }

    /**
     * 重算当前地图上所有怪物的预计伤害。
     *
     * <p>地图作为技能效果的上下文一并传入：像「亡灵协同」这种按同层同类数量加成的技能，
     * 每死掉一只同类，其余怪物的数值都会变，因此必须在<b>怪物增减 / 玩家属性变化</b>后
     * 整张地图一起重算，而不是只更新被打的那一只。
     */
    public void recalculateAllDamage(PlayerStateManager player, GameMap map) {
        for (Monster monster : map.getMonsters().values()) {
            monster.updateCurrentDamage(player, map);
        }
    }
}
