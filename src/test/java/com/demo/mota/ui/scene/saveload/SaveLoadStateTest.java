package com.demo.mota.ui.scene.saveload;

import com.demo.mota.engine.save.SaveMeta;
import com.demo.mota.engine.save.SaveSlotInfo;
import com.demo.mota.ui.menu.MenuCommand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SaveLoadStateTest {

    private static final SaveMeta META = new SaveMeta("2026-10-17 12:00", "第一区域", 1, 1, "1000");

    private static SaveSlotInfo slot(String id, SaveSlotInfo.Status status) {
        return new SaveSlotInfo(id, id, status, status == SaveSlotInfo.Status.OK ? META : null);
    }

    /** auto（有档）/ slot_01（空）/ slot_02（有档）/ slot_03（损坏） */
    private static List<SaveSlotInfo> slots() {
        return List.of(
                slot("auto", SaveSlotInfo.Status.OK),
                slot("slot_01", SaveSlotInfo.Status.EMPTY),
                slot("slot_02", SaveSlotInfo.Status.OK),
                slot("slot_03", SaveSlotInfo.Status.CORRUPTED));
    }

    @Test
    void savingSkipsAutoSlotAndWritesEmptySlotDirectly() {
        SaveLoadState state = new SaveLoadState();
        state.open(SaveLoadMode.SAVE, slots());
        assertEquals("slot_01", state.getSelectedSlot().slotId(), "自动存档不可写，光标落在第一个手动档位");
        assertFalse(state.isSelectable(0));

        state.handle(MenuCommand.UP);
        assertEquals("slot_03", state.getSelectedSlot().slotId(), "向上越过自动存档绕到末尾");
        state.handle(MenuCommand.DOWN);
        assertEquals("slot_01", state.handle(MenuCommand.CONFIRM));
    }

    @Test
    void confirmingAnOccupiedSlotReturnsItDirectly() {
        // 覆盖的确认由场景弹对话框完成，状态机只回答「要写哪个档位」
        SaveLoadState state = new SaveLoadState();
        state.open(SaveLoadMode.SAVE, slots());
        state.handle(MenuCommand.DOWN);

        assertEquals("slot_02", state.handle(MenuCommand.CONFIRM));
        assertFalse(state.getSelectedSlot().isEmpty());
        assertNull(state.getNotice());
    }

    @Test
    void loadingStartsOnFirstLoadableAndExplainsUnloadableSlots() {
        SaveLoadState state = new SaveLoadState();
        state.open(SaveLoadMode.LOAD, slots());
        assertEquals("auto", state.getSelectedSlot().slotId());
        assertEquals("auto", state.handle(MenuCommand.CONFIRM));

        state.handle(MenuCommand.DOWN);
        assertNull(state.handle(MenuCommand.CONFIRM));
        assertTrue(state.getNotice().contains("还没有存档"));

        state.handle(MenuCommand.DOWN);
        state.handle(MenuCommand.DOWN);
        assertNull(state.handle(MenuCommand.CONFIRM));
        assertTrue(state.getNotice().contains("存档损坏"));
    }
}
