package com.demo.mota.app.input;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChordKeyTest {

    @Test
    void tapWithoutComboCountsAsTap() {
        ChordKey d = new ChordKey(KeyCode.D);
        assertTrue(d.press(KeyCode.D));
        assertTrue(d.isHeld());
        assertTrue(d.release(KeyCode.D), "单按一下");
        assertFalse(d.isHeld());
    }

    @Test
    void comboDuringHoldIsNotATapAndAutoRepeatDoesNotResetIt() {
        ChordKey d = new ChordKey(KeyCode.D);
        d.press(KeyCode.D);
        d.markUsed();
        assertFalse(d.press(KeyCode.D), "自动重复的按下不算刚按下");
        assertFalse(d.release(KeyCode.D), "组合过数字键，不算单按");
    }

    @Test
    void otherKeysAndStrayReleasesAreIgnored() {
        ChordKey w = new ChordKey(KeyCode.W);
        assertFalse(w.press(KeyCode.D));
        assertFalse(w.release(KeyCode.W), "没按下过就松开（按下落在别的界面）");
        w.press(KeyCode.W);
        w.reset();
        assertFalse(w.isHeld());
    }
}
