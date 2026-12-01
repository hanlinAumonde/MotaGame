package com.demo.mota.engine.skill.preset;

import com.demo.mota.engine.skill.Skill;
import com.demo.mota.engine.skill.SkillParams;
import com.demo.mota.engine.skill.SkillType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillPresetBookTest {

    @Test
    void toggleArmsThenDisarmsSamePreset() {
        SkillPresetBook book = new SkillPresetBook(3, 11);
        assertNull(book.getArmed());

        assertEquals(1, book.toggleArmed(1));
        assertSame(book.get(1), book.getArmed());

        assertEquals(2, book.toggleArmed(2), "切到另一套直接替换");
        assertEquals(SkillPresetBook.NONE, book.toggleArmed(2), "再按同一套即取消");
        assertEquals(SkillPresetBook.NONE, book.toggleArmed(5), "越界下标不改变状态");
    }

    @Test
    void assignAndClearSlots() {
        SkillPresetBook book = new SkillPresetBook(1, 11);
        book.assign(0, 3, "slash");
        assertEquals("slash", book.get(0).getSlot(3));
        assertNull(book.get(0).getSlot(4));
        book.clear(0, 3);
        assertTrue(book.get(0).isEmpty());
    }

    @Test
    void armDoesNotToggle() {
        SkillPresetBook book = new SkillPresetBook(2, 11);
        book.arm(1);
        book.arm(1);
        assertEquals(1, book.getArmedIndex(), "放进栏位即就绪：重复就绪不会被取消");
    }

    @Test
    void countOfExcludesTargetRound() {
        SkillPresetBook book = new SkillPresetBook(1, 11);
        book.assign(0, 1, "slash");
        book.assign(0, 4, "slash");
        assertEquals(2, book.get(0).countOf("slash", -1));
        assertEquals(1, book.get(0).countOf("slash", 4), "覆盖同一格不算新增一次");
    }

    @Test
    void castLimitDefaultsToOnceAndNegativeMeansUnlimited() {
        Skill once = new Skill("a", "a", SkillType.ACTIVE, "", "", "", SkillParams.EMPTY);
        assertEquals(Skill.DEFAULT_MAX_CASTS, once.maxCasts());
        assertTrue(once.canCastAgain(0));
        assertFalse(once.canCastAgain(1));

        Skill twice = new Skill("b", "b", SkillType.ACTIVE, "", "", "", SkillParams.EMPTY, null, 2);
        assertTrue(twice.canCastAgain(1));
        assertFalse(twice.canCastAgain(2));

        Skill unlimited = new Skill("c", "c", SkillType.ACTIVE, "", "", "", SkillParams.EMPTY, null, -5);
        assertFalse(unlimited.hasCastLimit());
        assertTrue(unlimited.canCastAgain(100));
    }

    @Test
    void fixedPresetsOverrideLeadingPresetsAndTruncateExtraSlots() {
        SkillPresetBook book = new SkillPresetBook(2, 3);
        book.load(List.of(SkillPreset.of("固定", 3, List.of("", "a", "b", "c"))));
        assertEquals("固定", book.get(0).getName());
        assertEquals(Arrays.asList(null, "a", "b"), book.get(0).slots(), "空串视为普攻，超出格数的丢弃");
        assertEquals("预设2", book.get(1).getName());
    }

    @Test
    void restoreOverwritesPresetsAndRejectsOutOfRangeArmedIndex() {
        SkillPresetBook book = new SkillPresetBook(3, 4);
        book.restore(List.of(SkillPreset.of("甲", 4, Arrays.asList("s1", null, "s2"))), 0);
        assertEquals("甲", book.get(0).getName());
        assertEquals(Arrays.asList("s1", null, "s2", null), book.get(0).slots());
        assertEquals(0, book.getArmedIndex());

        book.restore(List.of(), 7);
        assertEquals(SkillPresetBook.NONE, book.getArmedIndex(), "越界的激活下标视为未激活");
    }
}
