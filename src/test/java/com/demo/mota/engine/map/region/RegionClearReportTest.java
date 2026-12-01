package com.demo.mota.engine.map.region;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegionClearReportTest {

    @Test
    void zeroCountsAreDroppedAndReportIsClear() {
        RegionClearReport report = new RegionClearReport("r1", Map.of(1, 0, 2, 0), Map.of(1, 0));
        assertTrue(report.isClear());
        assertTrue(report.remainingMonsters().isEmpty());
        assertEquals(0, report.totalMonsters());
        assertEquals(0, report.totalGems());
    }

    @Test
    void remainingContentIsSummedAcrossFloors() {
        RegionClearReport report = new RegionClearReport("r1", Map.of(1, 2, 3, 1), Map.of(2, 0, 3, 4));
        assertFalse(report.isClear());
        assertEquals(3, report.totalMonsters());
        assertEquals(4, report.totalGems());
        assertEquals(Map.of(3, 4), report.remainingGems());
    }

    @Test
    void gemsAloneBlockClear() {
        RegionClearReport report = new RegionClearReport("r1", Map.of(), Map.of(5, 1));
        assertFalse(report.isClear());
    }
}
