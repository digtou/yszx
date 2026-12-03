package com.yunshu.zhixue.modules.study.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.study.dto.PracticeStartResponse;
import com.yunshu.zhixue.modules.study.dto.WrongBookItem;
import com.yunshu.zhixue.modules.study.dto.WrongRedoStartRequest;
import com.yunshu.zhixue.modules.study.dto.WrongStatsResponse;
import com.yunshu.zhixue.modules.study.service.WrongBookService;
import com.yunshu.zhixue.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员端错题本接口（04 §4.5 P-W01~P-W05），均需学员登录。
 *
 * <p>P-W01 统计 · P-W02 列表（筛选/排序/分页）· P-W03 错题重做组卷（复用 P-P01 口径）·
 * P-W04 标记已掌握 · P-W05 移除错题。
 */
@RestController
@RequestMapping("/api/portal/v1/wrong-questions")
@RequiredArgsConstructor
public class PortalWrongBookController {

    private final WrongBookService wrongBookService;

    /** P-W01 错题统计：总数/待复习/已掌握/掌握率 + 高频 Top3 */
    @GetMapping("/stats")
    public ApiResponse<WrongStatsResponse> stats() {
        return ApiResponse.ok(wrongBookService.stats(CurrentUser.requireId()));
    }

    /** P-W02 错题列表：status/type/days/sort 筛选排序 + 分页 */
    @GetMapping
    public ApiResponse<PageResult<WrongBookItem>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer days,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(wrongBookService.list(
                CurrentUser.requireId(), status, type, days, sort, page, pageSize));
    }

    /** P-W03 错题重做：按勾选/点入的题目 id 组卷（保持请求顺序） */
    @PostMapping("/redo-start")
    public ApiResponse<PracticeStartResponse> redoStart(
            @Valid @RequestBody WrongRedoStartRequest request) {
        return ApiResponse.ok(
                wrongBookService.redoStart(CurrentUser.requireId(), request.ids()));
    }

    /** P-W04 标记已掌握（仅待复习可标记，重复标记幂等） */
    @PostMapping("/{id}/mastered")
    public ApiResponse<Void> mastered(@PathVariable Long id) {
        wrongBookService.mastered(CurrentUser.requireId(), id);
        return ApiResponse.ok();
    }

    /** P-W05 移除错题（不删除题目本身） */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> remove(@PathVariable Long id) {
        wrongBookService.remove(CurrentUser.requireId(), id);
        return ApiResponse.ok();
    }
}
