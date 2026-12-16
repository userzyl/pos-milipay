package com.pay.milipay.identity.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 菜单树构造（§18.1 四端页面结构）。
 *
 * <p>把扁平的 {@code sys_menu} 行按 {@code parent_code} 组装成树，并按
 * {@code sort_no} + {@code menu_code} 稳定排序。两处硬约束：</p>
 * <ol>
 *   <li>不丢节点：父节点缺失或出现环时提升为根，不能因为脏数据让菜单整块消失；</li>
 *   <li>只读输出：返回新的 Map/List，不修改调用方传入的行。</li>
 * </ol>
 */
public final class MenuTreeBuilder {

    private MenuTreeBuilder() {
    }

    /** 配置树：保留空分组，便于管理员看到并修复。 */
    public static List<Map<String, Object>> build(List<Map<String, Object>> rows) {
        return build(rows, false);
    }

    /**
     * 人员有效菜单树：裁掉既无路径也无子节点的空分组。
     *
     * <p>为什么必须裁：权限码在令牌外的子菜单已被 SQL 过滤，如果父分组还留着，
     * 用户会看到一个点了没有任何内容的入口，违反 §18.2「不可用即不显示」。</p>
     */
    public static List<Map<String, Object>> buildVisible(List<Map<String, Object>> rows) {
        return build(rows, true);
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> build(List<Map<String, Object>> rows, boolean pruneEmptyGroups) {
        Map<String, Map<String, Object>> nodes = new LinkedHashMap<>();
        Map<String, String> parentOf = new LinkedHashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (row == null) {
                    continue;
                }
                String code = text(row.get("menu_code"));
                if (code.isBlank() || nodes.containsKey(code)) {
                    continue;
                }
                Map<String, Object> node = new LinkedHashMap<>(row);
                node.put("children", new ArrayList<Map<String, Object>>());
                nodes.put(code, node);
                String parent = text(row.get("parent_code"));
                if (!parent.isBlank() && !parent.equals(code)) {
                    parentOf.put(code, parent);
                }
            }
        }

        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> entry : nodes.entrySet()) {
            String code = entry.getKey();
            String parent = parentOf.get(code);
            Map<String, Object> parentNode = parent == null ? null : nodes.get(parent);
            if (parentNode == null) {
                roots.add(entry.getValue());
            } else {
                ((List<Map<String, Object>>) parentNode.get("children")).add(entry.getValue());
            }
        }

        // 环检测：从根出发不可达的节点提升为根，避免整块菜单消失。
        Set<String> reachable = new HashSet<>();
        for (Map<String, Object> root : roots) {
            markReachable(root, reachable);
        }
        for (String code : nodes.keySet()) {
            if (reachable.contains(code)) {
                continue;
            }
            Map<String, Object> node = nodes.get(code);
            detachFromParent(nodes, parentOf.get(code), node);
            roots.add(node);
            markReachable(node, reachable);
        }

        sortNodes(roots);
        if (pruneEmptyGroups) {
            prune(roots);
        }
        return roots;
    }

    @SuppressWarnings("unchecked")
    private static void markReachable(Map<String, Object> node, Set<String> reachable) {
        String code = text(node.get("menu_code"));
        if (!reachable.add(code)) {
            return;
        }
        for (Map<String, Object> child : (List<Map<String, Object>>) node.get("children")) {
            markReachable(child, reachable);
        }
    }

    @SuppressWarnings("unchecked")
    private static void detachFromParent(Map<String, Map<String, Object>> nodes, String parentCode,
                                         Map<String, Object> node) {
        Map<String, Object> parent = parentCode == null ? null : nodes.get(parentCode);
        if (parent != null) {
            ((List<Map<String, Object>>) parent.get("children")).remove(node);
        }
    }

    @SuppressWarnings("unchecked")
    private static void sortNodes(List<Map<String, Object>> nodes) {
        nodes.sort(Comparator
                .comparingInt((Map<String, Object> node) -> number(node.get("sort_no")))
                .thenComparing(node -> text(node.get("menu_code"))));
        for (Map<String, Object> node : nodes) {
            sortNodes((List<Map<String, Object>>) node.get("children"));
        }
    }

    @SuppressWarnings("unchecked")
    private static void prune(List<Map<String, Object>> nodes) {
        for (Map<String, Object> node : nodes) {
            prune((List<Map<String, Object>>) node.get("children"));
        }
        nodes.removeIf(node -> {
            List<Map<String, Object>> items = (List<Map<String, Object>>) node.get("children");
            return items.isEmpty() && text(node.get("path")).isBlank();
        });
    }

    private static int number(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
