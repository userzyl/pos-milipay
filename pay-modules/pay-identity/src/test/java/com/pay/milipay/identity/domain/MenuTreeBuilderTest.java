package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 菜单树构造：父子、排序、空分组裁剪、缺失父/环不丢节点（§18.1）。 */
class MenuTreeBuilderTest {

    @Test
    void buildsParentChildTreeInSortOrder() {
        List<Map<String, Object>> tree = MenuTreeBuilder.build(List.of(
                row("op.govern.logs", "op.govern", "日志中心", "/admin/govern/logs", 90, "op"),
                row("op.govern", null, "平台治理", null, 70, "op"),
                row("op.govern.roles", "op.govern", "角色", "/admin/govern", 20, "op")));

        assertThat(tree).hasSize(1);
        Map<String, Object> govern = tree.get(0);
        assertThat(govern.get("menu_code")).isEqualTo("op.govern");
        assertThat(children(govern)).extracting(node -> node.get("menu_code"))
                .containsExactly("op.govern.roles", "op.govern.logs");
    }

    @Test
    void visibleTreeDropsGroupsWithoutPathOrChildrenButKeepsLeaf() {
        List<Map<String, Object>> tree = MenuTreeBuilder.buildVisible(List.of(
                row("op.empty", null, "空分组", null, 10, "op"),
                row("op.workbench", null, "工作台", "/admin/", 20, "op")));

        assertThat(tree).extracting(node -> node.get("menu_code")).containsExactly("op.workbench");
    }

    @Test
    void missingParentIsPromotedToRootInsteadOfDisappearing() {
        List<Map<String, Object>> tree = MenuTreeBuilder.build(List.of(
                row("op.orphan", "op.not-exists", "孤儿菜单", "/admin/orphan", 10, "op")));

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).get("menu_code")).isEqualTo("op.orphan");
    }

    @Test
    void cycleIsPromotedToRootSoMenuDoesNotVanish() {
        List<Map<String, Object>> tree = MenuTreeBuilder.build(List.of(
                row("a", "b", "A", null, 10, "op"),
                row("b", "a", "B", null, 20, "op")));

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).get("children")).isInstanceOf(List.class);
    }

    private static Map<String, Object> row(String code, String parent, String title, String path,
                                           int sortNo, String end) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("menu_code", code);
        row.put("parent_code", parent);
        row.put("title", title);
        row.put("path", path);
        row.put("sort_no", sortNo);
        row.put("end", end);
        row.put("visible", true);
        row.put("status", "ACTIVE");
        return row;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> children(Map<String, Object> node) {
        return (List<Map<String, Object>>) node.get("children");
    }
}
