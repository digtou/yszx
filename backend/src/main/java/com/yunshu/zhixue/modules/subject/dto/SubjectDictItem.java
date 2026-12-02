package com.yunshu.zhixue.modules.subject.dto;

/**
 * 学科字典项（id + 名称 + 图标）：供其他模块（课程库/学习路线等）经 Service 接口获取。
 */
public record SubjectDictItem(Long id, String name, String icon) {
}
