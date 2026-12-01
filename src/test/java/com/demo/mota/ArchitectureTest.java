package com.demo.mota;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 架构守卫：按源码的 import 行检查各层的依赖方向（规则见 {@code 设计文档/project_constraint.md}）。
 *
 * <p>只看 import，所以另有一条规则禁止在代码里用全限定名引用本项目的类，免得绕过检查。
 */
class ArchitectureTest {

    private static final String BASE = "com.demo.mota";
    private static final Path SOURCE_ROOT = Path.of("src", "main", "java", "com", "demo", "mota");
    private static final Set<String> LAYERS = Set.of("engine", "content", "service", "ui");

    /** 登记过的例外：文件（相对 {@link #SOURCE_ROOT}）→ 允许引用的类。消除后要从这里删掉。 */
    private static final List<Allowed> WHITELIST = List.of(
            // W+数字换套装后的状态栏提示借用了套装界面的文案方法；消除它要挪方法，超出「只搬家」的范围
            new Allowed("ui/play/PlayScreen.java", BASE + ".ui.scene.equipset.EquipmentSetState"));

    private record Allowed(String file, String target) {
    }

    private record Source(String file, String pkg, String text, List<String> imports) {

        String layer() {
            if (pkg.equals(BASE)) {
                return "";
            }
            String rest = pkg.substring(BASE.length() + 1);
            int dot = rest.indexOf('.');
            return dot < 0 ? rest : rest.substring(0, dot);
        }

        boolean in(String pkgPrefix) {
            return refersTo(pkg, BASE + "." + pkgPrefix);
        }
    }

    private static final Pattern PACKAGE = Pattern.compile("^package\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);
    private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+)(?:\\.\\*)?\\s*;", Pattern.MULTILINE);

    private static List<Source> sources;

    @BeforeAll
    static void scan() throws IOException {
        sources = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCE_ROOT)) {
            for (Path path : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String text = Files.readString(path, StandardCharsets.UTF_8);
                Matcher pkg = PACKAGE.matcher(text);
                String pkgName = pkg.find() ? pkg.group(1) : "";
                List<String> imports = new ArrayList<>();
                Matcher imp = IMPORT.matcher(text);
                while (imp.find()) {
                    imports.add(imp.group(1));
                }
                String file = SOURCE_ROOT.relativize(path).toString().replace('\\', '/');
                sources.add(new Source(file, pkgName, text, imports));
            }
        }
    }

    // ---- B1 / B2：扫描有效、顶层结构 ----

    @Test
    void scanFindsSourcesInEveryLayer() {
        // Given 主源码目录  When 扫描  Then 文件数 > 0，且四个层的包下都至少有一个文件
        assertTrue(!sources.isEmpty(), "没有扫描到任何源文件，检查工作目录：" + SOURCE_ROOT.toAbsolutePath());
        Set<String> found = new TreeSet<>();
        sources.forEach(s -> found.add(s.layer()));
        for (String layer : LAYERS) {
            assertTrue(found.contains(layer), "没有扫描到 " + layer + " 下的源文件，已扫描到：" + found);
        }
    }

    @Test
    void rootPackageHoldsOnlyTheEntryPoint() {
        // Given 扫描结果  When 找出包名正好是 com.demo.mota 的文件  Then 只有 MotaApplication
        List<String> rootFiles = sources.stream().filter(s -> s.pkg().equals(BASE)).map(Source::file).toList();
        assertEquals(List.of("MotaApplication.java"), rootFiles);
    }

    @Test
    void topLevelPackagesAreTheFourLayers() {
        // Given 扫描结果  When 收集 com.demo.mota 下的一级包名  Then 正好是四个层
        Set<String> topLevel = new TreeSet<>();
        sources.stream().map(Source::layer).filter(l -> !l.isEmpty()).forEach(topLevel::add);
        assertEquals(new TreeSet<>(LAYERS), topLevel);
    }

    // ---- B3 ~ B6：层与层之间 ----

    @Test
    void engineDependsOnNoOtherLayerNorJavaFxOrFxgl() {
        // Given engine 下的文件  When 检查 import  Then 不引用其他层、入口、JavaFX、FXGL
        assertNoImports("引擎层只依赖 JDK 与 Jackson",
                s -> s.in("engine"),
                imp -> refersToAny(imp, BASE + ".content", BASE + ".service", BASE + ".ui",
                        BASE + ".MotaApplication", "javafx", "com.almasb"));
    }

    @Test
    void contentDependsOnlyOnEngineAmongProjectPackages() {
        // Given content 下的文件  When 检查 import  Then 本项目内只引用 content 与 engine，不引用 JavaFX / FXGL
        assertNoImports("内容层在本项目内只依赖引擎层",
                s -> s.in("content"),
                imp -> (refersTo(imp, BASE) && !refersToAny(imp, BASE + ".content", BASE + ".engine"))
                        || refersToAny(imp, "javafx", "com.almasb"));
    }

    @Test
    void serviceDoesNotDependOnUi() {
        // Given service 下的文件  When 检查 import  Then 不引用界面层与入口
        assertNoImports("服务层不依赖界面层",
                s -> s.in("service"),
                imp -> refersToAny(imp, BASE + ".ui", BASE + ".MotaApplication"));
    }

    @Test
    void onlyEntryPointReachesUiFromOutside() {
        // Given ui 以外的文件  When 检查 import  Then 引用界面层的只有 MotaApplication
        assertNoImports("界面层之外只有入口能引用界面层",
                s -> !s.in("ui") && !s.file().equals("MotaApplication.java"),
                imp -> refersTo(imp, BASE + ".ui"));
    }

    // ---- B7 / B8：界面层内部 ----

    @Test
    void sharedUiPartsDoNotDependOnPlayOrScenes() {
        // Given ui.kit / dialog / input / nav / menu 下的文件  When 检查 import  Then 不引用 ui.play、ui.scene
        assertNoImports("界面层的共用部分不依赖对局画面与具体界面",
                s -> s.in("ui.kit") || s.in("ui.dialog") || s.in("ui.input") || s.in("ui.nav") || s.in("ui.menu"),
                imp -> refersToAny(imp, BASE + ".ui.play", BASE + ".ui.scene"));
    }

    @Test
    void playDoesNotDependOnScenesExceptWhitelisted() {
        // Given ui.play 下的文件  When 检查 import（去掉白名单条目）  Then 不引用 ui.scene
        assertNoImports("对局画面不依赖具体界面（跳转经组装入口）",
                s -> s.in("ui.play"),
                imp -> refersTo(imp, BASE + ".ui.scene"));
    }

    @Test
    void everyWhitelistedExceptionStillExists() {
        // Given 白名单  When 逐条在对应文件的 import 里查找  Then 每一条都还存在
        List<String> stale = new ArrayList<>();
        for (Allowed e : WHITELIST) {
            boolean present = sources.stream()
                    .anyMatch(s -> s.file().equals(e.file()) && s.imports().contains(e.target()));
            if (!present) {
                stale.add(e.file() + " → " + e.target());
            }
        }
        if (!stale.isEmpty()) {
            fail("白名单里的例外已不存在，请从 ArchitectureTest.WHITELIST 删掉：\n  " + String.join("\n  ", stale));
        }
    }

    // ---- B10：不用全限定名绕过 import 检查 ----

    @Test
    void codeNeverNamesProjectClassesByFullyQualifiedName() {
        // Given 所有文件  When 去掉 package / import 行与注释后查找 com.demo.mota.  Then 一处都没有
        List<String> violations = new ArrayList<>();
        for (Source s : sources) {
            String[] lines = stripComments(s.text()).split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].strip();
                if (line.startsWith("package ") || line.startsWith("import ")) {
                    continue;
                }
                if (line.contains(BASE + ".")) {
                    violations.add(s.file() + ":" + (i + 1) + " → " + line);
                }
            }
        }
        if (!violations.isEmpty()) {
            fail("代码里不得用全限定名引用本项目的类（改用 import）：\n  " + String.join("\n  ", violations));
        }
    }

    // ---- 工具 ----

    private static void assertNoImports(String rule, Predicate<Source> scope, Predicate<String> forbidden) {
        List<String> violations = new ArrayList<>();
        for (Source s : sources) {
            if (!scope.test(s)) {
                continue;
            }
            for (String imp : s.imports()) {
                if (forbidden.test(imp) && !whitelisted(s, imp)) {
                    violations.add(s.file() + " → " + imp);
                }
            }
        }
        if (!violations.isEmpty()) {
            fail(rule + "：\n  " + String.join("\n  ", violations));
        }
    }

    private static boolean whitelisted(Source s, String imp) {
        return WHITELIST.stream().anyMatch(e -> e.file().equals(s.file()) && e.target().equals(imp));
    }

    private static boolean refersTo(String name, String prefix) {
        return name.equals(prefix) || name.startsWith(prefix + ".");
    }

    private static boolean refersToAny(String name, String... prefixes) {
        for (String prefix : prefixes) {
            if (refersTo(name, prefix)) {
                return true;
            }
        }
        return false;
    }

    /** 去掉块注释与行注释，保留换行（行号不变）。不处理字符串里的注释符号——本项目源码里没有。 */
    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                end = end < 0 ? text.length() : end + 2;
                text.substring(i, end).chars().filter(c -> c == '\n').forEach(c -> out.append('\n'));
                i = end;
            } else if (text.startsWith("//", i)) {
                int end = text.indexOf('\n', i);
                i = end < 0 ? text.length() : end;
            } else {
                out.append(text.charAt(i));
                i++;
            }
        }
        return out.toString();
    }
}
