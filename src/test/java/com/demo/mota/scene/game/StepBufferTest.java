package com.demo.mota.scene.game;

import com.demo.mota.engine.enums.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StepBufferTest {

    private final StepBuffer steps = new StepBuffer();

    @Test
    void emptyBufferHasNoNextStep() {
        assertNull(steps.next());
        assertNull(steps.repeatDue(10, 0.5));
    }

    @Test
    void heldDirectionKeepsWalkingUntilReleased() {
        steps.press(Direction.LEFT, 0);
        assertEquals(Direction.LEFT, steps.next());
        assertEquals(Direction.LEFT, steps.next());

        steps.release(Direction.LEFT);
        assertNull(steps.next());
    }

    @Test
    void queuedTapIsTakenOnceAndBeatsHeldDirection() {
        steps.press(Direction.UP, 0);
        steps.queue(Direction.RIGHT);

        assertEquals(Direction.RIGHT, steps.next());
        assertEquals(Direction.UP, steps.next());
    }

    @Test
    void quickTapDuringAnimationStillWalksOneStep() {
        // 动画期间按下又松开：按着的记录没了，但缓下来的一步还在
        steps.press(Direction.DOWN, 0);
        steps.queue(Direction.DOWN);
        steps.release(Direction.DOWN);

        assertEquals(Direction.DOWN, steps.next());
        assertNull(steps.next());
    }

    @Test
    void laterPressedHeldDirectionWins() {
        steps.press(Direction.UP, 0);
        steps.press(Direction.RIGHT, 0);
        assertEquals(Direction.RIGHT, steps.next());

        steps.release(Direction.RIGHT);
        assertEquals(Direction.UP, steps.next());
    }

    @Test
    void repeatIsDueOnlyAfterTheLatestDirectionWasHeldLongEnough() {
        steps.press(Direction.UP, 1.0);
        assertNull(steps.repeatDue(1.4, 0.5));
        assertEquals(Direction.UP, steps.repeatDue(1.5, 0.5));

        // 后按的方向重新计时
        steps.press(Direction.LEFT, 1.6);
        assertNull(steps.repeatDue(1.7, 0.5));
        assertEquals(Direction.LEFT, steps.repeatDue(2.1, 0.5));

        // 松开后按着的那个接着算（它早就按够久了）
        steps.release(Direction.LEFT);
        assertEquals(Direction.UP, steps.repeatDue(2.1, 0.5));
    }

    @Test
    void clearForgetsEverything() {
        steps.press(Direction.UP, 0);
        steps.queue(Direction.LEFT);
        steps.clear();

        assertNull(steps.next());
        assertNull(steps.repeatDue(10, 0.5));
    }
}
