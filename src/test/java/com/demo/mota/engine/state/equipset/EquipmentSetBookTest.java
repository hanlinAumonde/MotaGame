package com.demo.mota.engine.state.equipset;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.enums.StateType;
import com.demo.mota.engine.item.Equipment;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentSetBookTest {

    private static Equipment equipment(String id) {
        return new Equipment(id, id, "", 0, 1, true, false,
                Map.of(StateType.ATK, GameNumber.of(1)), List.of(), null);
    }

    @Test
    void savingTakesASnapshot() {
        Equipment sword = equipment("sword");
        Equipment shield = equipment("shield");
        Equipment[] equipped = {sword, null, shield};
        EquipmentSetBook book = new EquipmentSetBook(10, 3);

        assertFalse(book.get(0).isSaved());
        assertTrue(book.save(0, equipped));
        equipped[0] = null;

        EquipmentSet set = book.get(0);
        assertTrue(set.isSaved());
        assertSame(sword, set.getSlot(0), "之后的穿脱不影响已存的套装");
        assertNull(set.getSlot(1));
        assertTrue(set.matches(new Equipment[]{sword, null, shield}));
        assertFalse(set.matches(equipped));
    }

    @Test
    void outOfRangeIsRejectedAndTenthSetIsNumberedZero() {
        EquipmentSetBook book = new EquipmentSetBook(10, 2);
        assertFalse(book.save(10, new Equipment[2]));
        assertFalse(book.save(-1, new Equipment[2]));
        assertEquals("第1号套装", book.get(0).getName());
        assertEquals("第0号套装", book.get(9).getName());
    }

    @Test
    void swapKeepsMovedPiecesAndOnlyReportsRealChanges() {
        Equipment sword = equipment("sword");
        Equipment shield = equipment("shield");
        Equipment armor = equipment("armor");
        Equipment[] current = {sword, shield, null};
        Equipment[] target = {shield, null, armor};

        EquipmentSwap swap = EquipmentSwap.plan(current, target, e -> true, (e, slot) -> true);

        assertArrayEquals(new Equipment[]{shield, null, armor}, swap.result());
        assertEquals(List.of(sword), swap.removed());
        assertEquals(List.of(armor), swap.added(), "盾只是换了槽，不算新穿上");
        assertEquals(0, swap.skipped());
    }

    @Test
    void swapSkipsPiecesNotOwnedOrRejectedBySlotRule() {
        Equipment sword = equipment("sword");
        Equipment lost = equipment("lost");
        Equipment ring = equipment("ring");
        Equipment[] current = {sword, null, null};
        Equipment[] target = {sword, lost, ring};

        EquipmentSwap swap = EquipmentSwap.plan(current, target,
                e -> e != lost, (e, slot) -> !(e == ring && slot == 2));

        assertEquals(Arrays.asList(sword, null, null), Arrays.asList(swap.result()));
        assertEquals(List.of(), swap.removed());
        assertEquals(List.of(), swap.added());
        assertEquals(2, swap.skipped());
    }

    @Test
    void restoreKeepsSavedFlagAsGiven() {
        Equipment sword = equipment("sword");
        EquipmentSetBook book = new EquipmentSetBook(3, 2);

        book.restore(0, new Equipment[]{sword, null}, true);
        book.restore(1, new Equipment[2], false);
        book.restore(5, new Equipment[]{sword, null}, true);

        assertTrue(book.get(0).isSaved());
        assertSame(sword, book.get(0).getSlot(0));
        assertFalse(book.get(1).isSaved(), "未保存过的套装恢复后仍是未保存");
    }
}
