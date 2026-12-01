package com.demo.mota.service.asset;

import com.almasb.fxgl.texture.AnimationChannelData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 行走帧序 → FXGL 动画通道的帧区间 */
class CharacterSpriteTest {

    @Test
    void xpWalkCycleBecomesTwoRunsOnTheDirectionRow() {
        // 4 列的行走图，第 2 行（朝右）：[1, 2, 3, 0] → (9..11) + (8..8)
        List<AnimationChannelData> runs = CharacterSprite.frameRuns(List.of(1, 2, 3, 0), 2, 4, 64, 66);

        assertEquals(List.of(new AnimationChannelData(9, 11, 64, 66), new AnimationChannelData(8, 8, 64, 66)), runs);
    }

    @Test
    void singleFrameAndNonConsecutiveColumns() {
        assertEquals(List.of(new AnimationChannelData(0, 0, 32, 33)),
                CharacterSprite.frameRuns(List.of(0), 0, 4, 32, 33));
        assertEquals(List.of(new AnimationChannelData(4, 4, 32, 33), new AnimationChannelData(6, 6, 32, 33),
                        new AnimationChannelData(4, 4, 32, 33)),
                CharacterSprite.frameRuns(List.of(0, 2, 0), 1, 4, 32, 33));
    }
}
