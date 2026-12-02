package com.yunshu.zhixue.modules.subject.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.subject.dto.SortRequest;
import com.yunshu.zhixue.modules.subject.dto.StageSaveRequest;
import com.yunshu.zhixue.modules.subject.dto.StageStatusRequest;
import com.yunshu.zhixue.modules.subject.dto.SubjectCardResponse;
import com.yunshu.zhixue.modules.subject.dto.SubjectSaveRequest;
import com.yunshu.zhixue.modules.subject.dto.SubjectStatsResponse;
import com.yunshu.zhixue.modules.subject.service.StageService;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import com.yunshu.zhixue.security.RequirePermission;
import com.yunshu.zhixue.support.log.OperationLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学科/阶段管理接口（04 §5.3 A-S01~A-S11）。
 *
 * <p>权限点 subject:view/add/edit/delete；阶段随学科权限点（D4-5）。
 * 学科卡片 A-S02 全量不分页（小规模字典白名单）。
 */
@RestController
@RequestMapping("/api/admin/v1/subjects")
@RequiredArgsConstructor
public class AdminSubjectController {

    private final SubjectService subjectService;
    private final StageService stageService;

    /** A-S01 统计卡 */
    @GetMapping("/stats")
    @RequirePermission("subject:view")
    public ApiResponse<SubjectStatsResponse> stats() {
        return ApiResponse.ok(subjectService.stats());
    }

    /** A-S02 学科卡片列表（全量，含全部未删除阶段） */
    @GetMapping
    @RequirePermission("subject:view")
    public ApiResponse<List<SubjectCardResponse>> list() {
        return ApiResponse.ok(subjectService.list());
    }

    /** A-S03 新增学科 */
    @PostMapping
    @RequirePermission("subject:add")
    @OperationLog(value = "新增", targetType = "学科", targetName = "#request.name()")
    public ApiResponse<Void> create(@Valid @RequestBody SubjectSaveRequest request) {
        subjectService.create(request);
        return ApiResponse.ok();
    }

    /** A-S04 编辑学科 */
    @PutMapping("/{id}")
    @RequirePermission("subject:edit")
    @OperationLog(value = "修改", targetType = "学科", targetName = "#request.name()")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody SubjectSaveRequest request) {
        subjectService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-S05 学科上移/下移（逐次一格，首/末位空操作） */
    @PutMapping("/sort")
    @RequirePermission("subject:edit")
    @OperationLog(value = "修改", targetType = "学科", targetName = "'学科排序 ' + #request.id()")
    public ApiResponse<Void> sort(@Valid @RequestBody SortRequest request) {
        subjectService.sort(request);
        return ApiResponse.ok();
    }

    /** A-S06 删除学科（有阶段/题目/课程/路线关联 → 30007） */
    @DeleteMapping("/{id}")
    @RequirePermission("subject:delete")
    @OperationLog(value = "删除", targetType = "学科", targetName = "#id")
    public ApiResponse<Void> deleteSubject(@PathVariable Long id) {
        subjectService.delete(id);
        return ApiResponse.ok();
    }

    /** A-S07 新增阶段 */
    @PostMapping("/{subjectId}/stages")
    @RequirePermission("subject:add")
    @OperationLog(value = "新增", targetType = "阶段", targetName = "#request.name()")
    public ApiResponse<Void> createStage(@PathVariable Long subjectId,
                                         @Valid @RequestBody StageSaveRequest request) {
        stageService.create(subjectId, request);
        return ApiResponse.ok();
    }

    /** A-S08 编辑阶段 */
    @PutMapping("/{subjectId}/stages/{id}")
    @RequirePermission("subject:edit")
    @OperationLog(value = "修改", targetType = "阶段", targetName = "#request.name()")
    public ApiResponse<Void> updateStage(@PathVariable Long subjectId,
                                         @PathVariable Long id,
                                         @Valid @RequestBody StageSaveRequest request) {
        stageService.update(subjectId, id, request);
        return ApiResponse.ok();
    }

    /** A-S09 阶段排序（同学科内逐次一格） */
    @PutMapping("/{subjectId}/stages/sort")
    @RequirePermission("subject:edit")
    @OperationLog(value = "修改", targetType = "阶段", targetName = "'阶段排序 ' + #request.id()")
    public ApiResponse<Void> sortStage(@PathVariable Long subjectId,
                                       @Valid @RequestBody SortRequest request) {
        stageService.sort(subjectId, request);
        return ApiResponse.ok();
    }

    /** A-S10 阶段启用/停用（停用后题目不可展示） */
    @PutMapping("/{subjectId}/stages/{id}/status")
    @RequirePermission("subject:edit")
    @OperationLog(value = "禁用启用", targetType = "阶段", targetName = "#id")
    public ApiResponse<Void> updateStageStatus(@PathVariable Long subjectId,
                                               @PathVariable Long id,
                                               @Valid @RequestBody StageStatusRequest request) {
        stageService.updateStatus(subjectId, id, request.status());
        return ApiResponse.ok();
    }

    /** A-S11 删除阶段（下有题目 → 30007） */
    @DeleteMapping("/{subjectId}/stages/{id}")
    @RequirePermission("subject:delete")
    @OperationLog(value = "删除", targetType = "阶段", targetName = "#id")
    public ApiResponse<Void> deleteStage(@PathVariable Long subjectId,
                                         @PathVariable Long id) {
        stageService.delete(subjectId, id);
        return ApiResponse.ok();
    }
}
