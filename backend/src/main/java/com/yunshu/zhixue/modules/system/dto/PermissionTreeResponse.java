package com.yunshu.zhixue.modules.system.dto;

import java.util.List;

/**
 * 权限树（04 A-L04）：9 组节点 + 33 叶子；只校验叶子，组节点勾选态由前端推导。
 */
public record PermissionTreeResponse(List<GroupNode> groups) {

    /** 组节点（permission.type = 1） */
    public record GroupNode(Long id, String name, String code, List<LeafNode> permissions) {
    }

    /** 操作点（permission.type = 2） */
    public record LeafNode(Long id, String name, String code, boolean checked) {
    }
}
