package com.yunshu.zhixue.modules.subject.dto;

/**
 * 阶段字典项：供题库模块经 Service 接口取数（02 §3.2 不跨模块直连 Mapper）。
 */
public record StageDictItem(Long id, Long subjectId, String name) {
}
