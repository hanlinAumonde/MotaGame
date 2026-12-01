package com.demo.mota.app.input;

import com.almasb.fxgl.input.Input;
import com.demo.mota.engine.enums.Direction;
import com.demo.mota.engine.rules.GameRules;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 对局按键：用一个真的 FXGL {@link Input} 加 {@code mockKeyPress / mockKeyRelease} 驱动（与游戏里同一套动作分派），
 * 断言翻译出的命令。重点是组合键 D / W 的单按判定，以及 FXGL {@code clearAll()} 补发松开时的陷阱。
 */
class GameplayInputTest {

    /** 记下收到的命令 */
    private static final class Recorder implements GameplayInput.Commands {
        final List<String> log = new ArrayList<>();

        @Override
        public void pressDirection(Direction direction) {
            log.add("press " + direction);
        }

        @Override
        public void releaseDirection(Direction direction) {
            log.add("release " + direction);
        }

        @Override
        public void turn() {
            log.add("turn");
        }

        @Override
        public void undoLastAction() {
            log.add("undo");
        }

        @Override
        public void openEquipment() {
            log.add("equipment");
        }

        @Override
        public void openEquipmentSets() {
            log.add("sets");
        }

        @Override
        public void openSkillSetup() {
            log.add("skills");
        }

        @Override
        public void togglePreset(int index) {
            log.add("preset " + index);
        }

        @Override
        public void applyEquipmentSet(int index) {
            log.add("set " + index);
        }
    }

    private final Recorder commands = new Recorder();
    private final Input input = new Input();
    private GameplayInput gameplay;

    @BeforeEach
    void register() {
        // 默认规则：技能组与套装都用数字键 1~0
        gameplay = new GameplayInput(commands, GameRules.DEFAULT);
        gameplay.register(input);
    }

    private void tap(KeyCode key) {
        input.mockKeyPress(key);
        input.mockKeyRelease(key);
    }

    @Test
    void directionBeginsOnceWhileHeldAndEndsOnRelease() {
        input.mockKeyPress(KeyCode.UP);
        input.mockKeyPress(KeyCode.UP);    // 系统的自动重复
        input.mockKeyRelease(KeyCode.UP);

        assertEquals(List.of("press UP", "release UP"), commands.log);
    }

    @Test
    void singleKeyCommands() {
        tap(KeyCode.Z);
        tap(KeyCode.BACK_SPACE);
        tap(KeyCode.Q);
        tap(KeyCode.A);

        assertEquals(List.of("turn", "undo", "equipment", "sets"), commands.log);
    }

    @Test
    void tappingDOpensSkillSetupOnRelease() {
        input.mockKeyPress(KeyCode.D);
        assertEquals(List.of(), commands.log, "按下时还不知道是不是单按");
        input.mockKeyRelease(KeyCode.D);

        assertEquals(List.of("skills"), commands.log);
    }

    @Test
    void digitWhileHoldingDTogglesAPresetAndIsNotATap() {
        input.mockKeyPress(KeyCode.D);
        tap(KeyCode.DIGIT2);
        input.mockKeyRelease(KeyCode.D);

        assertEquals(List.of("preset 1"), commands.log);
    }

    @Test
    void digitWhileHoldingWAppliesASetAndDigitAloneDoesNothing() {
        tap(KeyCode.DIGIT1);
        input.mockKeyPress(KeyCode.W);
        tap(KeyCode.DIGIT3);
        input.mockKeyRelease(KeyCode.W);

        assertEquals(List.of("set 2"), commands.log);
    }

    @Test
    void anyOtherKeyWhileHoldingDIsNotATap() {
        // X 是 FXGL 的菜单键、K 没有绑定动作：触发监听都能看到
        for (KeyCode other : List.of(KeyCode.X, KeyCode.K, KeyCode.LEFT)) {
            commands.log.clear();
            input.mockKeyPress(KeyCode.D);
            tap(other);
            input.mockKeyRelease(KeyCode.D);

            assertEquals(false, commands.log.contains("skills"), "按住 D 时按了 " + other);
        }
    }

    @Test
    void clearAllWithoutResetWouldFakeATap() {
        // 记录陷阱本身：FXGL 叠上子场景时对对局输入 clearAll()，给仍按着的 D 补发松开
        input.mockKeyPress(KeyCode.D);
        input.clearAll();

        assertEquals(List.of("skills"), commands.log);
    }

    @Test
    void resettingChordsBeforeClearAllAvoidsTheFakeTap() {
        // Navigator 叠子场景前、窗口失焦时的做法
        input.mockKeyPress(KeyCode.D);
        input.mockKeyPress(KeyCode.RIGHT);
        gameplay.resetChords();
        input.clearAll();

        assertEquals(List.of("press RIGHT", "release RIGHT"), commands.log, "方向键照常补发松开");

        // 回来之后 D 的松开落在已清空的输入上，也不会再触发
        input.mockKeyRelease(KeyCode.D);
        assertEquals(2, commands.log.size());
    }
}
