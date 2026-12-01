package com.demo.mota.service.asset;

import com.demo.mota.content.ContentLoader;
import com.demo.mota.content.ContentSource;
import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.map.region.RegionInfo;
import com.demo.mota.service.asset.SpriteCatalog.CharacterDef;
import com.demo.mota.service.asset.SpriteCatalog.Geometry;
import com.demo.mota.service.asset.SpriteCatalog.SheetDef;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 精灵目录与各数据表的图片引用回归（只读 JSON 与 PNG 尺寸，不碰 JavaFX / FXGL）。
 *
 * <p>发行模式下 FXGL 只输出致命日志，运行时的缺图告警看不到，所以在这里把「引用了不存在的精灵 /
 * 图片、格子越界」挡在构建阶段。
 */
class SpriteCatalogTest {

    private static final String TEXTURES = "/assets/textures/";
    private static final SpriteCatalog CATALOG = SpriteCatalog.load(ContentSource.getInstance());
    private static final TowerContent TOWER = ContentLoader.load(ContentSource.getInstance());

    private static BufferedImage texture(String path) throws IOException {
        try (InputStream in = SpriteCatalogTest.class.getResourceAsStream(TEXTURES + path)) {
            assertNotNull(in, "缺少图片 " + TEXTURES + path);
            return ImageIO.read(in);
        }
    }

    private static Geometry geometryOf(String sheetId) throws IOException {
        SheetDef sheet = CATALOG.sheets().get(sheetId);
        assertNotNull(sheet, "图集 " + sheetId + " 未登记");
        BufferedImage image = texture(sheet.image());
        return sheet.geometry(image.getWidth(), image.getHeight());
    }

    @Test
    void sheetGeometryFromCellOrGrid() {
        Geometry byCell = new SheetDef("t.png", new SpriteCatalog.Pair(32, 32), null).geometry(256, 1024);
        assertEquals(new Geometry(32, 32, 8, 32), byCell);
        // 128×132 的 4×4 行走图：单帧 32×33，高度除不尽 32，只能由行列数反推
        Geometry byGrid = new SheetDef("c.png", null, new SpriteCatalog.Pair(4, 4)).geometry(128, 132);
        assertEquals(new Geometry(32, 33, 4, 4), byGrid);
        assertTrue(byGrid.contains(3, 3));
        assertFalse(byGrid.contains(4, 0));
        assertThrows(IllegalArgumentException.class, () -> new SheetDef("x.png", null, null).geometry(32, 32));
    }

    @Test
    void everySpriteAndCharacterFrameLiesInsideItsSheet() throws IOException {
        assertTrue(CATALOG.scale() >= 1);
        for (Map.Entry<String, SpriteCatalog.SpriteDef> e : CATALOG.sprites().entrySet()) {
            Geometry geometry = geometryOf(e.getValue().sheet());
            assertTrue(geometry.contains(e.getValue().cell().x(), e.getValue().cell().y()),
                    "精灵 " + e.getKey() + " 的格子越界");
        }
        for (Map.Entry<String, CharacterDef> e : CATALOG.characters().entrySet()) {
            CharacterDef character = e.getValue();
            Geometry geometry = geometryOf(character.sheet());
            assertFalse(character.rows().isEmpty(), "角色 " + e.getKey() + " 没有声明朝向");
            for (int row : character.rows().values()) {
                assertTrue(geometry.contains(character.idle(), row), "角色 " + e.getKey() + " 的静止帧越界");
                for (int col : character.walk()) {
                    assertTrue(geometry.contains(col, row), "角色 " + e.getKey() + " 的行走帧越界");
                }
            }
        }
        assertNotNull(CATALOG.characters().get(AssetService.PLAYER), "精灵目录里缺少主角");
    }

    /** 道具 / 怪物 / 技能表的 sprite：要么是目录里登记的 id，要么是 textures 下存在的图片 */
    @Test
    void contentTablesReferenceExistingSprites() throws IOException {
        Set<String> refs = new TreeSet<>();
        refs.addAll(TOWER.skills().referencedSprites());
        refs.addAll(TOWER.items().referencedSprites());
        refs.addAll(TOWER.monsters().referencedSprites());
        assertFalse(refs.isEmpty());
        for (String ref : refs) {
            if (SpriteCatalog.isImagePath(ref)) {
                texture(ref);
            } else {
                assertTrue(CATALOG.sprites().containsKey(ref), "精灵目录里没有 \"" + ref + "\"");
            }
        }
    }

    /** 楼层里各格的 xxxResourceId 都必须是目录里登记的精灵 */
    @Test
    void floorTilesReferenceCatalogSprites() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (RegionInfo region : TOWER.regions().all()) {
            for (int floor : region.floors()) {
                String path = "/assets/levels/floor_" + floor + ".json";
                JsonNode root;
                try (InputStream in = getClass().getResourceAsStream(path)) {
                    assertNotNull(in, "缺少楼层 " + path);
                    root = mapper.readTree(in);
                }
                for (JsonNode row : root.get("tiles")) {
                    for (JsonNode tile : row) {
                        for (Iterator<Map.Entry<String, JsonNode>> it = tile.properties().iterator(); it.hasNext(); ) {
                            Map.Entry<String, JsonNode> field = it.next();
                            if (!field.getKey().endsWith("ResourceId") || !field.getValue().isTextual()) {
                                continue;
                            }
                            checked++;
                            if (!CATALOG.sprites().containsKey(field.getValue().asText())) {
                                missing.add(floor + "F " + field.getKey() + "=" + field.getValue().asText());
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checked > 13 * 13, "没有读到楼层的地块引用");
        assertTrue(missing.isEmpty(), "楼层引用了目录里没有的精灵：" + missing);
    }

    @Test
    void imagePathsAreRecognisedByExtension() {
        assertTrue(SpriteCatalog.isImagePath("monsters/031-01.png"));
        assertTrue(SpriteCatalog.isImagePath("A.PNG"));
        assertFalse(SpriteCatalog.isImagePath("door_yellow"));
        assertFalse(SpriteCatalog.isImagePath("monster.bat"));
    }
}
