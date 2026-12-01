package com.demo.mota.engine.skill.book;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.enums.StateType;
import com.demo.mota.engine.item.Equipment;
import com.demo.mota.engine.skill.Skill;
import com.demo.mota.engine.skill.SkillParams;
import com.demo.mota.engine.skill.SkillType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SkillBookTest {

    private static Skill skill(String id, SkillType type) {
        return new Skill(id, id, type, "", "", "", SkillParams.EMPTY);
    }

    private static Equipment equipment(String id, Skill... skills) {
        return new Equipment(id, id, "", 0, 1, true, false,
                Map.of(StateType.ATK, GameNumber.of(1)), List.of(skills), null);
    }

    @Test
    void revokingEquipmentKeepsSkillThatWasAlsoLearned() {
        Skill slash = skill("slash", SkillType.ACTIVE);
        Equipment sword = equipment("sword", slash);
        SkillBook book = new SkillBook();

        assertTrue(book.grant(slash, SkillSource.Learned.INSTANCE));
        assertFalse(book.grant(slash, new SkillSource.FromEquipment(sword)), "已拥有时只追加来源");

        assertEquals(List.of(), book.revoke(new SkillSource.FromEquipment(sword)));
        assertTrue(book.has("slash"));
        assertFalse(book.get("slash").isFromEquipment());

        assertTrue(book.revoke("slash", SkillSource.Learned.INSTANCE));
        assertFalse(book.has("slash"));
    }

    @Test
    void sameNamedEquipmentInstancesAreDistinctSources() {
        Skill wall = skill("wall", SkillType.PASSIVE);
        Equipment shieldA = equipment("shield", wall);
        Equipment shieldB = equipment("shield", wall);
        SkillBook book = new SkillBook();

        book.grant(wall, new SkillSource.FromEquipment(shieldA));
        book.grant(wall, new SkillSource.FromEquipment(shieldB));
        book.revoke(new SkillSource.FromEquipment(shieldA));
        assertTrue(book.has("wall"), "另一面盾牌仍在提供该技能");

        assertEquals(List.of("wall"), book.revoke(new SkillSource.FromEquipment(shieldB)));
        assertFalse(book.has("wall"));
    }

    @Test
    void onlyPassiveSkillsCanBeToggled() {
        SkillBook book = new SkillBook();
        book.grant(skill("wall", SkillType.PASSIVE), SkillSource.Learned.INSTANCE);
        book.grant(skill("slash", SkillType.ACTIVE), SkillSource.Learned.INSTANCE);

        assertTrue(book.setPassiveEnabled("wall", false));
        assertFalse(book.get("wall").isEnabled());
        assertFalse(book.setPassiveEnabled("slash", false));
        assertTrue(book.get("slash").isEnabled());
    }
}
