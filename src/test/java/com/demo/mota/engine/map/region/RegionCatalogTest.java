package com.demo.mota.engine.map.region;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RegionCatalogTest {

    private static final RegionInfo LOWER = new RegionInfo("r1", "下层", List.of(1, 2, 3));
    private static final RegionInfo MIDDLE = new RegionInfo("r2", "中层", List.of(4, 5));
    private static final RegionInfo UPPER = new RegionInfo("r3", "上层", List.of(6));

    private static RegionCatalog catalog() {
        return new RegionCatalog(List.of(LOWER, MIDDLE, UPPER));
    }

    @Test
    void regionOfFindsOwningRegion() {
        RegionCatalog catalog = catalog();
        assertEquals("r1", catalog.regionOf(3).regionId());
        assertEquals("r2", catalog.regionOf(4).regionId());
        assertEquals(2, catalog.indexOf("r3"));
        assertThrows(IllegalStateException.class, () -> catalog.regionOf(7));
    }

    @Test
    void relationFollowsManifestOrder() {
        RegionCatalog catalog = catalog();
        assertEquals(RegionRelation.SAME, catalog.relation(MIDDLE, 5));
        assertEquals(RegionRelation.FORWARD, catalog.relation(MIDDLE, 6));
        assertEquals(RegionRelation.BACKWARD, catalog.relation(MIDDLE, 1));
    }

    @Test
    void floorInTwoRegionsIsRejected() {
        RegionInfo overlapping = new RegionInfo("r2", "中层", List.of(3, 4));
        assertThrows(IllegalArgumentException.class, () -> new RegionCatalog(List.of(LOWER, overlapping)));
    }

    @Test
    void duplicateRegionIdIsRejected() {
        RegionInfo sameId = new RegionInfo("r1", "另一个", List.of(9));
        assertThrows(IllegalArgumentException.class, () -> new RegionCatalog(List.of(LOWER, sameId)));
    }

    @Test
    void regionWithoutFloorsIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RegionInfo("r9", "空", List.of()));
    }
}
