package com.pay.milipay.identity.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 部门树构造（§3.9、§3.11.2）。
 *
 * <p>与 {@link MenuTreeBuilder} 同口径：父节点缺失或出现环时提升为根，
 * 不因为一条脏数据让整棵树消失；排序按 {@code sort_no} + {@code id} 稳定排序。</p>
 */
public final class OrgTreeBuilder {

    private OrgTreeBuilder() {
    }

    public static List<Map<String, Object>> build(List<Map<String, Object>> rows) {
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        Map<Long, Long> parentOf = new LinkedHashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (row == null) {
                    continue;
                }
                Long id = number(row.get("id"));
                if (id == null || nodes.containsKey(id)) {
                    continue;
                }
                Map<String, Object> node = new LinkedHashMap<>(row);
                node.put("children", new ArrayList<Map<String, Object>>());
                nodes.put(id, node);
                Long parentId = number(row.get("parent_id"));
                if (parentId != null && !parentId.equals(id)) {
                    parentOf.put(id, parentId);
                }
            }
        }

        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map.Entry<Long, Map<String, Object>> entry : nodes.entrySet()) {
            Long parentId = parentOf.get(entry.getKey());
            Map<String, Object> parent = parentId == null ? null : nodes.get(parentId);
            if (parent == null) {
                roots.add(entry.getValue());
            } else {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children =
                        (List<Map<String, Object>>) parent.get("children");
                children.add(entry.getValue());
            }
        }

        // 环检测：不可达节点提升为根，保证每个部门都出现在树里。
        java.util.Set<Long> reachable = new java.util.HashSet<>();
        for (Map<String, Object> root : roots) {
            markReachable(root, reachable);
        }
        for (Long id : nodes.keySet()) {
            if (reachable.contains(id)) {
                continue;
            }
            Map<String, Object> node = nodes.get(id);
            Long parentId = parentOf.get(id);
            Map<String, Object> parent = parentId == null ? null : nodes.get(parentId);
            if (parent != null) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children =
                        (List<Map<String, Object>>) parent.get("children");
                children.remove(node);
            }
            roots.add(node);
            markReachable(node, reachable);
        }

        sortNodes(roots);
        return roots;
    }

    @SuppressWarnings("unchecked")
    private static void markReachable(Map<String, Object> node, java.util.Set<Long> reachable) {
        Long id = number(node.get("id"));
        if (id == null || !reachable.add(id)) {
            return;
        }
        for (Map<String, Object> child : (List<Map<String, Object>>) node.get("children")) {
            markReachable(child, reachable);
        }
    }

    @SuppressWarnings("unchecked")
    private static void sortNodes(List<Map<String, Object>> nodes) {
        nodes.sort(java.util.Comparator
                .comparingInt((Map<String, Object> node) -> {
                    Integer sortNo = numberInt(node.get("sort_no"));
                    return sortNo == null ? 0 : sortNo;
                })
                .thenComparing(node -> {
                    Long id = number(node.get("id"));
                    return id == null ? 0L : id;
                }));
        for (Map<String, Object> node : nodes) {
            sortNodes((List<Map<String, Object>>) node.get("children"));
        }
    }

    private static Long number(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Integer numberInt(Object value) {
        Long parsed = number(value);
        return parsed == null ? null : parsed.intValue();
    }
}
