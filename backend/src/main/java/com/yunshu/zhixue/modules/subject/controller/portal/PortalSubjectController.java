package com.yunshu.zhixue.modules.subject.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.subject.dto.PortalStageItem;
import com.yunshu.zhixue.modules.subject.dto.PortalSubjectItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学员端题库浏览-学科与阶段（04 §4.3 P-B01/P-B02，公开，PORTAL_PERMIT_ALL 放行）。
 */
@RestController
@RequestMapping("/api/portal/v1")
@RequiredArgsConstructor
public class PortalSubjectController {

    private final SubjectService subjectService;

    /** P-B01 学科列表：全部未删除学科，附启用阶段数 */
    @GetMapping("/subjects")
    public ApiResponse<List<PortalSubjectItem>> subjects() {
        return ApiResponse.ok(subjectService.listPortalSubjects());
    }

    /** P-B02 阶段列表：学科下的启用阶段，附已上架题目数（学科不存在 → 10003） */
    @GetMapping("/subjects/{subjectId}/stages")
    public ApiResponse<List<PortalStageItem>> stages(@PathVariable Long subjectId) {
        return ApiResponse.ok(subjectService.listPortalStages(subjectId));
    }
}
