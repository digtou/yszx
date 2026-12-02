package com.yunshu.zhixue.modules.subject.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.subject.dto.SortRequest;
import com.yunshu.zhixue.modules.subject.dto.StageSaveRequest;
import com.yunshu.zhixue.modules.subject.entity.Stage;
import com.yunshu.zhixue.modules.subject.entity.Subject;
import com.yunshu.zhixue.modules.subject.mapper.StageMapper;
import com.yunshu.zhixue.modules.subject.mapper.SubjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 阶段服务（04 §5.3 A-S07~A-S11）：阶段挂载于学科下（一对多），是题目的挂载层级。
 *
 * <p>阶段名同学科内唯一（含逻辑删除行）；删除阻断式：下有题目即 30007（提示关联题目数）。
 * 阶段权限点随学科权限点（D4-5）。
 */
@Service
@RequiredArgsConstructor
public class StageService {

    private final StageMapper stageMapper;
    private final SubjectMapper subjectMapper;

    /** 阶段字典（id + subjectId + 名称，按学科/排序号升序）：供题库等模块经 Service 接口获取 */
    public List<com.yunshu.zhixue.modules.subject.dto.StageDictItem> listDict() {
        return stageMapper.selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers.<Stage>lambdaQuery()
                        .orderByAsc(Stage::getSubjectId).orderByAsc(Stage::getSortOrder)
                        .orderByAsc(Stage::getId)).stream()
                .map(s -> new com.yunshu.zhixue.modules.subject.dto.StageDictItem(
                        s.getId(), s.getSubjectId(), s.getName()))
                .toList();
    }

    /** 新增阶段（A-S07）：同学科内名称唯一；sortOrder 缺省排到该学科末位 */
    @Transactional
    public void create(Long subjectId, StageSaveRequest request) {
        requireSubject(subjectId);
        ensureNameAvailable(subjectId, request.name(), null);
        Stage stage = new Stage();
        stage.setSubjectId(subjectId);
        applyRequest(stage, request);
        stage.setStatus(1);
        stageMapper.insert(stage);
    }

    /** 编辑阶段（A-S08） */
    @Transactional
    public void update(Long subjectId, Long id, StageSaveRequest request) {
        Stage stage = requireStage(subjectId, id);
        ensureNameAvailable(subjectId, request.name(), id);
        applyRequest(stage, request);
        stageMapper.updateById(stage);
    }

    /** 阶段排序（A-S09）：同学科内逐次一格，首/末位再移动为空操作 */
    @Transactional
    public void sort(Long subjectId, SortRequest request) {
        requireSubject(subjectId);
        List<Stage> ordered = stageMapper.selectList(Wrappers.<Stage>lambdaQuery()
                .eq(Stage::getSubjectId, subjectId)
                .orderByAsc(Stage::getSortOrder).orderByAsc(Stage::getId));
        int index = indexOf(ordered, request.id());
        if (index < 0) {
            throw BizException.of(ErrorCode.NOT_FOUND, "阶段不存在");
        }
        int neighbor = "up".equals(request.move()) ? index - 1 : index + 1;
        if (neighbor < 0 || neighbor >= ordered.size()) {
            return;
        }
        Stage current = ordered.get(index);
        Stage other = ordered.get(neighbor);
        if (Objects.equals(current.getSortOrder(), other.getSortOrder())) {
            // 排序号相同时展示顺序由 id 兜底，仅交换值不生效：先重排去重再交换
            for (int i = 0; i < ordered.size(); i++) {
                ordered.get(i).setSortOrder(i + 1);
                stageMapper.updateById(ordered.get(i));
            }
        }
        Integer tmp = current.getSortOrder();
        current.setSortOrder(other.getSortOrder());
        other.setSortOrder(tmp);
        stageMapper.updateById(current);
        stageMapper.updateById(other);
    }

    /** 启用/停用（A-S10）：停用后题目不可展示（学员端过滤，本接口仅切状态） */
    @Transactional
    public void updateStatus(Long subjectId, Long id, Integer status) {
        Stage stage = requireStage(subjectId, id);
        stage.setStatus(status);
        stageMapper.updateById(stage);
    }

    /** 删除阶段（A-S11）：下有题目即 30007（提示关联题目数） */
    @Transactional
    public void delete(Long subjectId, Long id) {
        Stage stage = requireStage(subjectId, id);
        long questionCount = stageMapper.countQuestionsByStage(stage.getId());
        if (questionCount > 0) {
            throw BizException.of(ErrorCode.REFERENCED_NOT_DELETABLE,
                    "该阶段下仍有 " + questionCount + " 道关联题目，需先处理关联内容");
        }
        stageMapper.deleteById(stage.getId());
    }

    private void applyRequest(Stage stage, StageSaveRequest request) {
        stage.setName(request.name().trim());
        stage.setIcon(request.icon() == null || request.icon().isBlank() ? null : request.icon().trim());
        stage.setSortOrder(request.sortOrder() != null ? request.sortOrder() : nextSortOrder(stage.getSubjectId()));
    }

    /** 阶段名同学科内唯一（含逻辑删除行，03 §6） */
    private void ensureNameAvailable(Long subjectId, String name, Long excludeId) {
        if (stageMapper.countAnyBySubjectAndName(subjectId, name, excludeId) > 0) {
            Long live = stageMapper.selectCount(Wrappers.<Stage>lambdaQuery()
                    .eq(Stage::getSubjectId, subjectId).eq(Stage::getName, name));
            throw BizException.of(ErrorCode.NAME_DUPLICATED, live != null && live > 0
                    ? "该学科下已存在同名阶段"
                    : "该阶段名曾被使用，如需恢复请先联系管理员恢复原记录");
        }
    }

    private void requireSubject(Long subjectId) {
        Subject subject = subjectMapper.selectById(subjectId);
        if (subject == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学科不存在");
        }
    }

    private Stage requireStage(Long subjectId, Long id) {
        Stage stage = stageMapper.selectById(id);
        if (stage == null || !stage.getSubjectId().equals(subjectId)) {
            throw BizException.of(ErrorCode.NOT_FOUND, "阶段不存在");
        }
        return stage;
    }

    /** 该学科下一个可用排序号（缺省排末位） */
    private int nextSortOrder(Long subjectId) {
        Stage latest = stageMapper.selectOne(Wrappers.<Stage>lambdaQuery()
                .eq(Stage::getSubjectId, subjectId)
                .orderByDesc(Stage::getSortOrder).last("LIMIT 1"));
        int max = latest == null || latest.getSortOrder() == null ? 0 : latest.getSortOrder();
        return max + 1;
    }

    private static int indexOf(List<Stage> ordered, Long id) {
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(id)) {
                return i;
            }
        }
        return -1;
    }
}
