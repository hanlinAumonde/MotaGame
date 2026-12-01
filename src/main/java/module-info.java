/**
 * open module：FXGL 按名字加载 assets/ 下的资源、给服务 / 组件注入依赖、调用 @Spawns 方法都要反射访问本模块，
 * Jackson 绑定配置与存档也一样——整个模块开放，不再逐包 opens（FXGL 迁移指南的写法）。
 */
open module com.demo.mota {
    requires javafx.controls;
    requires com.almasb.fxgl.all;

    requires com.fasterxml.jackson.databind;

    exports com.demo.mota;
    exports com.demo.mota.content;
    exports com.demo.mota.content.provider;
    exports com.demo.mota.engine;
    exports com.demo.mota.engine.action;
    exports com.demo.mota.engine.battle;
    exports com.demo.mota.engine.catalog;
    exports com.demo.mota.engine.item;
    exports com.demo.mota.engine.item.generic;
    exports com.demo.mota.engine.map;
    exports com.demo.mota.engine.map.floor;
    exports com.demo.mota.engine.map.region;
    exports com.demo.mota.engine.map.tile;
    exports com.demo.mota.engine.rules;
    exports com.demo.mota.engine.save;
    exports com.demo.mota.engine.session;
    exports com.demo.mota.engine.skill;
    exports com.demo.mota.engine.skill.book;
    exports com.demo.mota.engine.skill.cost;
    exports com.demo.mota.engine.skill.effect;
    exports com.demo.mota.engine.skill.effect.builtin;
    exports com.demo.mota.engine.skill.preset;
    exports com.demo.mota.engine.snapshot;
    exports com.demo.mota.engine.state;
    exports com.demo.mota.engine.state.equipset;
    exports com.demo.mota.engine.state.level;
    exports com.demo.mota.engine.state.monster;
    exports com.demo.mota.service;
    exports com.demo.mota.service.asset;
    exports com.demo.mota.service.event;
    exports com.demo.mota.ui;
    exports com.demo.mota.ui.dialog;
    exports com.demo.mota.ui.input;
    exports com.demo.mota.ui.kit;
    exports com.demo.mota.ui.menu;
    exports com.demo.mota.ui.nav;
    exports com.demo.mota.ui.play;
    exports com.demo.mota.ui.play.hud;
    exports com.demo.mota.ui.play.hud.side;
    exports com.demo.mota.ui.play.map;
    exports com.demo.mota.ui.play.map.component;
    exports com.demo.mota.ui.play.map.fx;
    exports com.demo.mota.ui.scene.equipment;
    exports com.demo.mota.ui.scene.equipset;
    exports com.demo.mota.ui.scene.gamemenu;
    exports com.demo.mota.ui.scene.gamemenu.option;
    exports com.demo.mota.ui.scene.gameover;
    exports com.demo.mota.ui.scene.inventory;
    exports com.demo.mota.ui.scene.saveload;
    exports com.demo.mota.ui.scene.skill;
    exports com.demo.mota.ui.scene.startup;
    exports com.demo.mota.ui.scene.title;
}
