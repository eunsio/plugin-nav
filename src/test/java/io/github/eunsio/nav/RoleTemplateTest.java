package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * 校验角色模板与 Halo 的实际鉴权规则一致：
 * Halo 的 RequestInfoFactory 会把「无资源名的 GET」解析为 list 动词，
 * 而本插件的 Console 接口路径都没有 {name} 段，模板必须授予 list（读取）与 update（保存）。
 */
class RoleTemplateTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> loadTemplate() {
        ClassLoader cl = RoleTemplateTest.class.getClassLoader();
        try (InputStream in = cl.getResourceAsStream("extensions/role-template.yaml")) {
            assertTrue(in != null, "缺少 extensions/role-template.yaml");
            String yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return (Map<String, Object>) new Yaml().load(yaml);
        } catch (Exception e) {
            throw new IllegalStateException("读取角色模板失败", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> rulesByGroup(Map<String, Object> role) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (Map<String, Object> rule : (java.util.List<Map<String, Object>>) role.get("rules")) {
            for (String group : (java.util.List<String>) rule.get("apiGroups")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> entry = out.computeIfAbsent(group, k -> new LinkedHashMap<>());
                for (String resource : (java.util.List<String>) rule.get("resources")) {
                    Object verbs = entry.computeIfAbsent(resource, k -> new java.util.LinkedHashSet<String>());
                    ((java.util.Set<String>) verbs).addAll((java.util.List<String>) rule.get("verbs"));
                }
            }
        }
        return out;
    }

    @Test
    void roleTemplateGrantsListForNamedlessGetEndpoints() {
        Map<String, Object> role = loadTemplate();
        assertEquals("Role", role.get("kind"));
        Map<String, Object> metadata = (Map<String, Object>) role.get("metadata");
        assertEquals("plugin-nav-role-manage", metadata.get("name"));
        Map<String, Object> labels = (Map<String, Object>) metadata.get("labels");
        assertEquals("true", labels.get("halo.run/role-template"));

        Map<String, Map<String, Object>> rules = rulesByGroup(role);
        Map<String, Object> console = rules.get(NavConsoleEndpoint.GROUP);
        assertTrue(console != null, "角色模板需包含 Console API 组 " + NavConsoleEndpoint.GROUP);

        for (String readOnly : new String[] {"session", "export", "html"}) {
            @SuppressWarnings("unchecked")
            java.util.Set<String> verbs = (java.util.Set<String>) console.get(readOnly);
            assertTrue(verbs != null && verbs.contains("list"), readOnly + " 需要 list 动词");
            assertFalse(verbs.contains("*"), "不应授予通配符权限");
        }

        @SuppressWarnings("unchecked")
        java.util.Set<String> stateVerbs = (java.util.Set<String>) console.get("state");
        assertTrue(stateVerbs != null, "缺少 state 资源权限");
        assertTrue(stateVerbs.contains("list"), "state 读取是无资源名 GET，需要 list 动词");
        assertTrue(stateVerbs.contains("update"), "保存配置是 PUT，需要 update 动词");
        assertFalse(stateVerbs.contains("create") || stateVerbs.contains("delete") || stateVerbs.contains("patch"),
            "不应授予未使用的动词");

        @SuppressWarnings("unchecked")
        java.util.Set<String> aiVerbs = (java.util.Set<String>) console.get("ai");
        assertTrue(aiVerbs != null, "缺少 ai 资源权限");
        assertTrue(aiVerbs.contains("list"), "GET /ai 读取可用性是无资源名 GET，需要 list 动词");
        assertTrue(aiVerbs.contains("create"), "POST /ai 生成草稿是集合 POST，需要 create 动词");
        assertFalse(aiVerbs.contains("update") || aiVerbs.contains("delete") || aiVerbs.contains("patch")
                || aiVerbs.contains("*"),
            "ai 资源不应授予未使用的动词或通配符");

        @SuppressWarnings("unchecked")
        java.util.Set<String> aiThemeVerbs = (java.util.Set<String>) console.get("ai-theme");
        assertTrue(aiThemeVerbs != null, "缺少 ai-theme 资源权限");
        assertTrue(aiThemeVerbs.contains("create"), "POST /ai-theme 生成主题是集合 POST，需要 create 动词");
        assertFalse(aiThemeVerbs.contains("list") || aiThemeVerbs.contains("update")
                || aiThemeVerbs.contains("delete") || aiThemeVerbs.contains("patch")
                || aiThemeVerbs.contains("*"),
            "ai-theme 资源只用于 POST 生成，不应授予其它动词或通配符");
    }

    @Test
    void roleTemplateUsesOwnedNonReservedApiGroup() {
        Map<String, Object> role = loadTemplate();
        Map<String, Map<String, Object>> rules = rulesByGroup(role);
        for (String group : rules.keySet()) {
            assertFalse(group.startsWith("run.halo"), "不能使用 Halo 平台命名空间: " + group);
            assertFalse(group.endsWith(".halo.run"), "API group 不能以 .halo.run 结尾: " + group);
            assertTrue(group.startsWith("console.api."), "Console API 组需以 console.api. 开头: " + group);
        }
    }
}
