package com.demo.mota.engine.session;

import com.demo.mota.engine.GameNumber;
import com.demo.mota.engine.catalog.TowerContent;
import com.demo.mota.engine.enums.Direction;
import com.demo.mota.engine.enums.KeyColor;
import com.demo.mota.engine.event.GameEvent;
import com.demo.mota.engine.event.GameEvent.OpenKind;
import com.demo.mota.engine.event.MoveResult;
import com.demo.mota.engine.map.Position;
import com.demo.mota.engine.map.tile.BackGroundTile;
import com.demo.mota.engine.map.tile.DoorTile;
import com.demo.mota.engine.snapshot.UndoHistory;
import com.demo.mota.engine.testing.TestTower;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.demo.mota.engine.testing.TestTower.floor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 一局的命令与它们产生的领域事件（内存里的小塔，见 {@link TestTower}） */
class GameSessionTest {

    private static Position at(int x, int y) {
        return new Position(x, y);
    }

    private static GameSession start(TestTower.Floor firstFloor) {
        return GameSession.newGame(TestTower.with(firstFloor));
    }

    @Test
    void stepEmitsTurnOnlyWhenFacingChanges() {
        GameSession session = start(floor(1).spawn(6, 6));

        MoveResult first = session.move(Direction.LEFT);
        assertEquals(MoveResult.Type.MOVED, first.type());
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.LEFT),
                new GameEvent.PlayerStepped(at(6, 6), at(5, 6))), first.events());

        MoveResult second = session.move(Direction.LEFT);
        assertEquals(List.of(new GameEvent.PlayerStepped(at(5, 6), at(4, 6))), second.events());
        assertEquals(at(4, 6), session.maps().getPlayerPosition());
    }

    @Test
    void wallOnlyTurnsAndMapEdgeIsNoMove() {
        GameSession session = start(floor(1).spawn(6, 1).ground(6, 0).wall(5, 1));

        MoveResult blocked = session.move(Direction.LEFT);
        assertEquals(MoveResult.Type.BLOCKED, blocked.type());
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.LEFT)), blocked.events());

        session.move(Direction.UP);
        MoveResult edge = session.move(Direction.UP);
        assertEquals(MoveResult.Type.NO_MOVE, edge.type());
        assertEquals(List.of(), edge.events());
        assertEquals(at(6, 0), session.maps().getPlayerPosition());
    }

    @Test
    void doorUsesAKeyAndOpensOnlyWithOne() {
        GameSession session = start(floor(1).spawn(6, 6)
                .door(6, 5, KeyColor.YELLOW).door(6, 3, KeyColor.YELLOW));

        MoveResult opened = session.move(Direction.UP);
        assertEquals(MoveResult.Type.DOOR_OPENED, opened.type());
        assertEquals("黄门", opened.detail());
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.UP),
                new GameEvent.TileOpened(at(6, 5), OpenKind.DOOR)), opened.events());
        assertInstanceOf(BackGroundTile.class, session.maps().getCurrentMap().getTileAt(at(6, 5)));
        assertEquals(0, session.player().getKeyCount(KeyColor.YELLOW));

        session.move(Direction.UP);
        session.move(Direction.UP);
        MoveResult noKey = session.move(Direction.UP);
        assertEquals(MoveResult.Type.BLOCKED, noKey.type());
        assertEquals(List.of(), noKey.events());
        assertInstanceOf(DoorTile.class, session.maps().getCurrentMap().getTileAt(at(6, 3)));
    }

    @Test
    void pickingAnItemThenSteppingOntoItsCell() {
        GameSession session = start(floor(1).spawn(6, 6).item("gem-atk", 5, 6));

        MoveResult picked = session.move(Direction.LEFT);
        assertEquals(MoveResult.Type.ITEM_PICKED, picked.type());
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.LEFT),
                new GameEvent.ItemPicked(at(5, 6), "gem-atk"),
                new GameEvent.PlayerStepped(at(6, 6), at(5, 6))), picked.events());
        assertEquals(GameNumber.of(15), session.player().getEffectiveATK());
    }

    @Test
    void wonBattleReportsDamageAndRemovesTheMonster() {
        GameSession session = start(floor(1).spawn(6, 6).monster("slime", 6, 7));

        MoveResult won = session.move(Direction.DOWN);
        assertEquals(MoveResult.Type.BATTLE_WON, won.type());
        assertEquals(List.of(new GameEvent.BattleFought(at(6, 7), "slime", GameNumber.of(10), true),
                new GameEvent.MonsterRemoved(at(6, 7), "slime")), won.events());
        assertEquals(GameNumber.of(90), session.player().getCurrentHP());
        assertEquals(at(6, 6), session.maps().getPlayerPosition(), "打完怪原地不动");
    }

    @Test
    void lostBattleEndsWithPlayerDied() {
        GameSession session = start(floor(1).spawn(6, 6).monster("boss", 6, 7));

        MoveResult lost = session.move(Direction.DOWN);
        assertEquals(MoveResult.Type.BATTLE_LOST, lost.type());
        assertEquals(List.of(new GameEvent.BattleFought(at(6, 7), "boss", GameNumber.of(100), false),
                new GameEvent.PlayerDied(at(6, 6))), lost.events());
        assertTrue(session.player().isDead());
    }

    @Test
    void levelUpIsReportedAfterTheMonsterIsRemoved() {
        GameSession session = start(floor(1).spawn(6, 6).monster("rich", 6, 7));

        List<GameEvent> events = session.move(Direction.DOWN).events();
        assertEquals(new GameEvent.LeveledUp(1, 2, List.of("s-learn")), events.get(events.size() - 1));
        assertInstanceOf(GameEvent.MonsterRemoved.class, events.get(events.size() - 2));
    }

    @Test
    void darkWallAndTrickyWallOpen() {
        GameSession session = start(floor(1).spawn(6, 6).darkWall(5, 6)
                .tricky(9, 9, "guard").monster("guard", 6, 7));

        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.LEFT),
                new GameEvent.TileOpened(at(5, 6), OpenKind.DARK_WALL)), session.move(Direction.LEFT).events());

        // 机关墙在怪物被移除之前开启（与结算顺序一致）
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.DOWN),
                new GameEvent.BattleFought(at(6, 7), "guard", GameNumber.of(10), true),
                new GameEvent.TileOpened(at(9, 9), OpenKind.TRICKY_WALL),
                new GameEvent.MonsterRemoved(at(6, 7), "guard")), session.move(Direction.DOWN).events());
    }

    @Test
    void stairsWithinARegionChangeFloorAndPlaceThePlayer() {
        GameSession session = start(floor(1).spawn(6, 6).stairs(6, 5, 2, 3, 3));

        MoveResult result = session.move(Direction.UP);
        assertEquals(MoveResult.Type.FLOOR_SWITCHED, result.type());
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.UP),
                new GameEvent.FloorChanged(1, 2),
                new GameEvent.PlayerPlaced(2, at(3, 3))), result.events());
        assertEquals(2, session.maps().getCurrentMap().getFloorNumber());
        assertEquals(at(3, 3), session.maps().getPlayerPosition());
    }

    @Test
    void regionGateRejectsWhileCountedMonstersRemain() {
        GameSession blocked = start(floor(1).spawn(6, 6).gate(6, 5).monster("slime", 2, 2));
        MoveResult rejected = blocked.move(Direction.UP);
        assertEquals(MoveResult.Type.REGION_GATE_LOCKED, rejected.type());
        GameEvent.RegionGateRejected event = assertInstanceOf(GameEvent.RegionGateRejected.class, rejected.events().get(1));
        assertEquals(1, event.report().totalMonsters());

        GameSession clear = start(floor(1).spawn(6, 6).gate(6, 5).monster("slime", 2, 2, true));
        assertEquals(List.of(new GameEvent.PlayerTurned(Direction.UP),
                new GameEvent.TileOpened(at(6, 5), OpenKind.REGION_GATE)), clear.move(Direction.UP).events());
    }

    @Test
    void forwardStairsNeedTheGateAndEnteringARegionClearsUndo() {
        GameSession locked = start(floor(1).spawn(6, 6).stairs(6, 5, 3, 6, 6).gate(2, 2));
        assertEquals(MoveResult.Type.REGION_EXIT_LOCKED, locked.move(Direction.UP).type());

        TowerContent tower = TestTower.with(floor(1).spawn(6, 6).stairs(6, 5, 3, 4, 4).item("potion", 7, 6));
        GameSession session = GameSession.newGame(tower);
        session.move(Direction.RIGHT);                 // 拾取：留下一个撤销点
        session.move(Direction.LEFT);
        assertTrue(session.canUndo());

        MoveResult entered = session.move(Direction.UP);
        assertEquals(MoveResult.Type.REGION_ENTERED, entered.type());
        assertEquals("区域二 · 第3层", entered.detail());
        GameEvent.RegionEntered region = assertInstanceOf(GameEvent.RegionEntered.class, entered.events().get(1));
        assertEquals(TestTower.REGION_1, region.from().regionId());
        assertEquals(TestTower.REGION_2, region.to().regionId());
        assertEquals(List.of(new GameEvent.FloorChanged(1, 3), new GameEvent.PlayerPlaced(3, at(4, 4))),
                entered.events().subList(2, 4));
        assertFalse(session.canUndo());

        // 区域单向：回不去
        TowerContent back = TestTower.with(floor(1).spawn(6, 6).stairs(6, 5, 3, 6, 6),
                floor(3).spawn(6, 6).stairs(6, 7, 1, 6, 6));
        GameSession there = GameSession.newGame(back);
        there.move(Direction.UP);
        assertEquals(MoveResult.Type.REGION_BACKWARD_BLOCKED, there.move(Direction.DOWN).type());
    }

    @Test
    void undoRestoresTheStateBeforeTheActionInANewSession() {
        TowerContent tower = TestTower.with(floor(1).spawn(6, 6).door(6, 5, KeyColor.YELLOW));
        GameSession session = GameSession.newGame(tower);
        session.move(Direction.UP);
        assertEquals(1, session.undoHistory().size());

        UndoHistory history = session.undoHistory();
        UndoHistory.Entry entry = history.pop();
        assertEquals("打开黄门", entry.label());
        GameSession restored = GameSession.restore(tower, entry.snapshot(), history);

        assertNotSame(session, restored);
        assertEquals(1, restored.player().getKeyCount(KeyColor.YELLOW));
        assertInstanceOf(DoorTile.class, restored.maps().getCurrentMap().getTileAt(at(6, 5)));
        assertEquals(0, session.player().getKeyCount(KeyColor.YELLOW), "旧会话不受影响");
    }

    @Test
    void turnRotatesInPlace() {
        GameSession session = start(floor(1).spawn(6, 6));
        Direction before = session.player().getCurrentDirection();

        List<GameEvent> events = session.turn();

        assertEquals(List.of(new GameEvent.PlayerTurned(before.getNextDirection())), events);
        assertEquals(at(6, 6), session.maps().getPlayerPosition());
    }
}
