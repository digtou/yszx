package com.yunshu.zhixue.modules.question.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.question.dto.AuditRequest;
import com.yunshu.zhixue.modules.question.dto.BatchIdsRequest;
import com.yunshu.zhixue.modules.question.dto.BatchStatusRequest;
import com.yunshu.zhixue.modules.question.dto.BatchStatusResponse;
import com.yunshu.zhixue.modules.question.dto.PracticeQuestionData;
import com.yunshu.zhixue.modules.question.dto.PortalQuestionDetail;
import com.yunshu.zhixue.modules.question.dto.PortalQuestionListItem;
import com.yunshu.zhixue.modules.question.dto.QuestionDetailResponse;
import com.yunshu.zhixue.modules.question.dto.QuestionRow;
import com.yunshu.zhixue.modules.question.dto.QuestionSaveRequest;
import com.yunshu.zhixue.modules.question.dto.QuestionStatsResponse;
import com.yunshu.zhixue.modules.question.entity.Question;
import com.yunshu.zhixue.modules.question.entity.QuestionOption;
import com.yunshu.zhixue.modules.question.mapper.QuestionMapper;
import com.yunshu.zhixue.modules.question.mapper.QuestionOptionMapper;
import com.yunshu.zhixue.modules.subject.dto.StageDictItem;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.StageService;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 题库服务（04 §5.5 A-Q01~A-Q11）。
 *
 * <p>状态机（附录 D）：新增/导入 → 待审核(3)；审核通过 → 已上架(1)；不通过 → 已驳回(5)；
 * 上架 on：已下架(2) → 待审核(3)（重新进审核队列）；下架 off：已上架(1) → 已下架(2)；
 * 重新提交：已驳回(5) → 待审核(3)。编辑保持原状态（Q2）。
 * 选项按 option_key 差量对齐（03 §4.4，不可先全删再全插）；
 * 答案落库（D4-15）：判断/简答走 answer 通道，单选/多选只落选项 is_correct。
 */
@Service
@RequiredArgsConstructor
public class QuestionService {

    public static final int TYPE_SINGLE = 1;
    public static final int TYPE_MULTI = 2;
    public static final int TYPE_JUDGE = 3;
    public static final int TYPE_SHORT = 4;

    public static final int STATUS_PUBLISHED = 1;
    public static final int STATUS_OFFLINE = 2;
    public static final int STATUS_PENDING = 3;
    public static final int STATUS_REJECTED = 5;

    private final QuestionMapper questionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final SubjectService subjectService;
    private final StageService stageService;

    /** 统计卡 + 阶段字典（A-Q01） */
    public QuestionStatsResponse stats() {
        QuestionMapper.QuestionStatsRow row = questionMapper.stats();
        return new QuestionStatsResponse(
                row.total(), row.published(), row.pending(),
                row.singleCount(), row.multiCount(), row.judgeCount(), row.shortCount(),
                buildStageDict());
    }

    /** 题目列表（A-Q02）：分页，按 id 倒序（最新在前） */
    public PageResult<QuestionRow> list(String keyword, Long subjectId, Long stageId,
                                        Integer type, Integer difficulty, Integer status,
                                        Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        LambdaQueryWrapper<Question> wrapper = Wrappers.<Question>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(Question::getContent, keyword.trim());
        }
        if (stageId != null) {
            wrapper.eq(Question::getStageId, stageId);
        }
        if (type != null) {
            wrapper.eq(Question::getType, type);
        }
        if (difficulty != null) {
            wrapper.eq(Question::getDifficulty, difficulty);
        }
        if (status != null) {
            wrapper.eq(Question::getStatus, status);
        }
        if (subjectId != null) {
            // 学科筛选 = 该学科下全部阶段
            List<Long> stageIds = stageService.listDict().stream()
                    .filter(s -> s.subjectId().equals(subjectId)).map(StageDictItem::id).toList();
            if (stageIds.isEmpty()) {
                return PageResult.of(List.of(), 0, safePage, safeSize);
            }
            wrapper.in(Question::getStageId, stageIds);
        }
        wrapper.orderByDesc(Question::getId);

        Page<Question> result = questionMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }
        Map<Long, String> subjectNames = subjectNames();
        Map<Long, StageDictItem> stages = stageMap();
        List<QuestionRow> rows = result.getRecords().stream()
                .map(q -> toRow(q, stages, subjectNames))
                .toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /** 题目详情（A-Q03）：含选项/答案/解析/答题统计 */
    public QuestionDetailResponse detail(Long id) {
        Question question = requireQuestion(id);
        List<QuestionOption> options = questionOptionMapper.selectAnyByQuestionId(id).stream()
                .filter(o -> o.getDeleteFlag() == null || o.getDeleteFlag() == 0)
                .toList();
        QuestionMapper.PracticeStatsRow stats = questionMapper.practiceStats(id);
        Map<Long, StageDictItem> stages = stageMap();
        Map<Long, String> subjectNames = subjectNames();
        StageDictItem stage = stages.get(question.getStageId());
        int accuracy = stats.doneCount() == 0 ? 0
                : (int) Math.round(stats.correctCount() * 100.0 / stats.doneCount());
        return new QuestionDetailResponse(
                question.getId(), question.getStageId(),
                stage == null ? "" : stage.name(),
                stage == null ? null : stage.subjectId(),
                stage == null ? null : subjectNames.get(stage.subjectId()),
                question.getType(), question.getDifficulty(), question.getContent(),
                options.stream()
                        .map(o -> new QuestionDetailResponse.OptionItem(
                                o.getOptionKey(), o.getOptionText(), o.getIsCorrect() != null && o.getIsCorrect() == 1))
                        .toList(),
                question.getAnswer(), question.getAnalysis(), question.getTags(),
                question.getStatus(), question.getRejectReason(),
                question.getCreatedAt(),
                stats.doneCount(), stats.correctCount(), accuracy);
    }

    /** 新增题目（A-Q04）：初始状态「待审核」 */
    @Transactional
    public void create(QuestionSaveRequest request) {
        validate(request);
        Question question = new Question();
        applyRequest(question, request);
        question.setStatus(STATUS_PENDING);
        questionMapper.insert(question);
        if (isChoice(request.type())) {
            syncOptions(question.getId(), request.options());
        }
    }

    /** 编辑题目（A-Q05）：全量覆盖（含选项差量对齐），保持原状态（Q2） */
    @Transactional
    public void update(Long id, QuestionSaveRequest request) {
        Question question = requireQuestion(id);
        validate(request);
        applyRequest(question, request);
        questionMapper.updateById(question);
        if (isChoice(request.type())) {
            syncOptions(id, request.options());
        } else {
            // 判断/简答无选项行：历史误建的选项行一并逻辑删除
            for (QuestionOption option : questionOptionMapper.selectAnyByQuestionId(id)) {
                if (option.getDeleteFlag() == null || option.getDeleteFlag() == 0) {
                    questionOptionMapper.deleteById(option.getId());
                }
            }
        }
    }

    /** 删除题目（A-Q06）：逻辑删除，不因被错题/练习/面试引用而阻断（评审 A7） */
    @Transactional
    public void delete(Long id) {
        requireQuestion(id);
        questionMapper.deleteById(id);
    }

    /** 批量删除（A-Q11）：语义同 A-Q06 */
    @Transactional
    public void batchDelete(BatchIdsRequest request) {
        for (Long id : request.ids()) {
            requireQuestion(id);
            questionMapper.deleteById(id);
        }
    }

    /** 审核（A-Q07）：通过 → 已上架（清空驳回原因）；不通过 → 已驳回（原因必填） */
    @Transactional
    public void audit(Long id, AuditRequest request) {
        Question question = requireQuestion(id);
        if (question.getStatus() != STATUS_PENDING) {
            throw BizException.of(ErrorCode.STATUS_TRANSITION_DENIED, "仅待审核状态的题目可审核");
        }
        if (Boolean.TRUE.equals(request.pass())) {
            question.setStatus(STATUS_PUBLISHED);
            question.setRejectReason(null);
            // 显式 set 支持清空（updateById 忽略 null 字段）
            questionMapper.update(null, Wrappers.<Question>lambdaUpdate()
                    .eq(Question::getId, id)
                    .set(Question::getStatus, STATUS_PUBLISHED)
                    .set(Question::getRejectReason, null));
            return;
        }
        String reason = request.rejectReason() == null ? "" : request.rejectReason().trim();
        if (reason.isEmpty()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "审核不通过必须填写驳回原因");
        }
        question.setStatus(STATUS_REJECTED);
        question.setRejectReason(reason);
        questionMapper.updateById(question);
    }

    /** 上架/下架（A-Q08）：on=已下架→待审核；off=已上架→已下架；其他 30006 */
    @Transactional
    public void updateStatus(Long id, String action) {
        Question question = requireQuestion(id);
        transition(question, action);
    }

    /** 批量上下架（A-Q10）：仅对可流转行执行，跳过不报错 */
    @Transactional
    public BatchStatusResponse batchStatus(BatchStatusRequest request) {
        int updated = 0;
        int skipped = 0;
        for (Long id : request.ids()) {
            Question question = requireQuestion(id);
            if (canTransition(question, request.action())) {
                transition(question, request.action());
                updated++;
            } else {
                skipped++;
            }
        }
        return new BatchStatusResponse(updated, skipped);
    }

    /** 重新提交（A-Q09）：已驳回 → 待审核（清空驳回原因） */
    @Transactional
    public void resubmit(Long id) {
        Question question = requireQuestion(id);
        if (question.getStatus() != STATUS_REJECTED) {
            throw BizException.of(ErrorCode.STATUS_TRANSITION_DENIED, "仅已驳回的题目可重新提交");
        }
        questionMapper.update(null, Wrappers.<Question>lambdaUpdate()
                .eq(Question::getId, id)
                .set(Question::getStatus, STATUS_PENDING)
                .set(Question::getRejectReason, null));
    }

    // ---------- 练习取数（供 study 模块 P-P01/P-P02，02 §3.2 经 Service + DTO） ----------

    /** 练习候选池（P-P01 组卷）：可见口径同 P-B03，按 id 升序返回全量匹配（调用方负责打乱与截取） */
    public List<PracticeQuestionData> queryPracticePool(Long subjectId, Long stageId,
                                                        Integer type, Integer difficulty) {
        return assemble(questionMapper.selectPracticePool(null, subjectId, stageId, type, difficulty));
    }

    /** 单题可见查询（P-P01 source=question）：不可见返回 null（调用方转 10003） */
    public PracticeQuestionData getVisible(Long questionId) {
        List<PracticeQuestionData> list = listVisibleByIds(List.of(questionId));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按 id 批量取可见题目（P-P02 判分 / 错题重做）：不可见的 id 直接缺失，由调用方判定 10003 */
    public List<PracticeQuestionData> listVisibleByIds(java.util.Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return List.of();
        }
        return assemble(questionMapper.selectPracticePool(new ArrayList<>(questionIds),
                null, null, null, null));
    }

    /** 池行 + 批量选项 → 练习题目数据（选项保持 SQL 的 sort_order 升序，剔除已删除行） */
    private List<PracticeQuestionData> assemble(List<QuestionMapper.PracticePoolRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(QuestionMapper.PracticePoolRow::id).toList();
        Map<Long, List<PracticeQuestionData.OptionData>> optionsByQuestion = new HashMap<>();
        for (QuestionOption option : questionOptionMapper.selectAnyByQuestionIds(ids)) {
            if (option.getDeleteFlag() != null && option.getDeleteFlag() == 1) {
                continue;
            }
            optionsByQuestion.computeIfAbsent(option.getQuestionId(), k -> new ArrayList<>())
                    .add(new PracticeQuestionData.OptionData(
                            option.getOptionKey(), option.getOptionText(),
                            option.getIsCorrect() != null && option.getIsCorrect() == 1));
        }
        return rows.stream()
                .map(row -> new PracticeQuestionData(
                        row.id(), row.stageId(), row.subjectId(), row.stageName(), row.subjectName(),
                        row.type(), row.difficulty(), row.content(), row.answer(), row.analysis(),
                        row.tags(), optionsByQuestion.getOrDefault(row.id(), List.of())))
                .toList();
    }

    // ---------- 题库浏览（04 §4.3 P-B03/P-B04，公开） ----------

    /** P-B03 题目列表：分页 + 四类筛选 + 关键词（题干/标签），不含选项与答案（D4-2） */
    public PageResult<PortalQuestionListItem> portalList(Long subjectId, Long stageId, Integer type,
                                                         Integer difficulty, String keyword,
                                                         Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);
        String safeKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();

        Page<QuestionMapper.PortalQuestionRow> result = questionMapper.selectPortalQuestionPage(
                new Page<>(safePage, safeSize), subjectId, stageId, type, difficulty, safeKeyword);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }

        List<Long> ids = result.getRecords().stream().map(QuestionMapper.PortalQuestionRow::id).toList();
        Map<Long, QuestionMapper.PracticeCountRow> stats = new HashMap<>();
        for (QuestionMapper.PracticeCountRow row : questionMapper.countPracticeByQuestionIds(ids)) {
            stats.put(row.questionId(), row);
        }
        List<PortalQuestionListItem> list = result.getRecords().stream()
                .map(row -> {
                    QuestionMapper.PracticeCountRow stat = stats.getOrDefault(row.id(),
                            new QuestionMapper.PracticeCountRow(row.id(), 0, 0));
                    int accuracy = stat.doneCount() == 0 ? 0
                            : (int) Math.round(stat.correctCount() * 100.0 / stat.doneCount());
                    return new PortalQuestionListItem(
                            row.id(), row.type(), row.difficulty(), row.content(),
                            row.subjectName(), row.stageName(), splitTags(row.tags()),
                            stat.doneCount(), accuracy);
                })
                .toList();
        return PageResult.of(list, result.getTotal(), safePage, safeSize);
    }

    /** P-B04 题目详情：公开可访问；studentId 为 null（匿名）时仅返回题干 + 选项 */
    public PortalQuestionDetail portalDetail(Long id, Long studentId) {
        PracticeQuestionData data = getVisible(id);
        if (data == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "题目不存在或已下架");
        }
        List<PortalQuestionDetail.OptionItem> options = data.options().stream()
                .map(o -> new PortalQuestionDetail.OptionItem(o.key(), o.text()))
                .toList();
        if (studentId == null) {
            return new PortalQuestionDetail(
                    data.id(), data.type(), data.difficulty(), data.content(),
                    data.subjectName(), data.stageName(), splitTags(data.tags()), options,
                    null, null, null);
        }
        return new PortalQuestionDetail(
                data.id(), data.type(), data.difficulty(), data.content(),
                data.subjectName(), data.stageName(), splitTags(data.tags()), options,
                displayAnswer(data), data.analysis(),
                questionMapper.countWrongBook(studentId, id) > 0);
    }

    /**
     * 正确答案展示值（口径同 P-W02 correctAnswer / P-P02 判分展示）：
     * 单选=正确项标识 / 多选=标识集合 / 判断·简答=answer 通道原文。
     * 供题库详情与错题本（study 模块）复用（02 §3.2 经 Service 取数）。
     */
    public String displayAnswer(PracticeQuestionData data) {
        if (data.type() != null && data.type() == TYPE_SINGLE) {
            return data.options().stream()
                    .filter(PracticeQuestionData.OptionData::correct)
                    .map(PracticeQuestionData.OptionData::key)
                    .findFirst()
                    .orElse(null);
        }
        if (data.type() != null && data.type() == TYPE_MULTI) {
            String joined = data.options().stream()
                    .filter(PracticeQuestionData.OptionData::correct)
                    .map(PracticeQuestionData.OptionData::key)
                    .sorted()
                    .collect(java.util.stream.Collectors.joining(","));
            return joined.isEmpty() ? null : joined;
        }
        // 判断/简答走 answer 通道原文
        return data.answer();
    }

    /** 标签原文（逗号分隔）→ 数组（§2.6 tags 多值口径） */
    private static List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(tags.split("[,，、;；]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    // ---------- 内部工具 ----------

    private void transition(Question question, String action) {
        if (!canTransition(question, action)) {
            throw BizException.of(ErrorCode.STATUS_TRANSITION_DENIED,
                    "on".equals(action) ? "仅已下架的题目可重新上架（重新进入审核）" : "仅已上架的题目可下架");
        }
        if ("on".equals(action)) {
            question.setStatus(STATUS_PENDING);
        } else {
            question.setStatus(STATUS_OFFLINE);
        }
        questionMapper.updateById(question);
    }

    private boolean canTransition(Question question, String action) {
        return "on".equals(action) ? question.getStatus() == STATUS_OFFLINE
                : question.getStatus() == STATUS_PUBLISHED;
    }

    /** 入参校验：阶段须未删除；选项按题型口径（单选恰 1 正确、多选 ≥1 正确、2~6 项） */
    private void validate(QuestionSaveRequest request) {
        boolean stageExists = stageService.listDict().stream()
                .anyMatch(s -> s.id().equals(request.stageId()));
        if (!stageExists) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "所选阶段不存在");
        }
        if (!isChoice(request.type())) {
            return;
        }
        List<QuestionSaveRequest.OptionInput> options = request.options();
        if (options == null || options.size() < 2 || options.size() > 6) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "单选/多选题须提供 2~6 个选项");
        }
        long correctCount = options.stream().filter(o -> Boolean.TRUE.equals(o.correct())).count();
        if (request.type() == TYPE_SINGLE && correctCount != 1) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "单选题有且仅有 1 个正确选项");
        }
        if (request.type() == TYPE_MULTI && correctCount < 1) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "多选题至少要有 1 个正确选项");
        }
    }

    private void applyRequest(Question question, QuestionSaveRequest request) {
        question.setStageId(request.stageId());
        question.setType(request.type());
        question.setDifficulty(request.difficulty());
        question.setContent(request.content().trim());
        question.setAnalysis(emptyToNull(request.analysis()));
        question.setTags(normalizeTags(request.tags()));
        // 答案落库（D4-15）：判断/简答写 answer；单选/多选一律 null
        if (request.type() == TYPE_JUDGE || request.type() == TYPE_SHORT) {
            question.setAnswer(emptyToNull(request.answer()));
        } else {
            question.setAnswer(null);
        }
    }

    /**
     * 选项差量对齐（03 §4.4）：按 key 复活命中行 / 新 key 插行 / 多余 key 逻辑删除。
     * 有序数组从 A 起连续落 key，sort_order 递增。
     */
    private void syncOptions(Long questionId, List<QuestionSaveRequest.OptionInput> inputs) {
        List<QuestionSaveRequest.OptionInput> safe = inputs == null ? List.of() : inputs;
        Map<String, QuestionOption> existingByKey = new HashMap<>();
        for (QuestionOption option : questionOptionMapper.selectAnyByQuestionId(questionId)) {
            existingByKey.put(option.getOptionKey(), option);
        }
        List<String> keys = List.of("A", "B", "C", "D", "E", "F");
        List<String> desiredKeys = new ArrayList<>();
        for (int i = 0; i < safe.size(); i++) {
            String key = keys.get(i);
            desiredKeys.add(key);
            QuestionOption existing = existingByKey.get(key);
            QuestionSaveRequest.OptionInput input = safe.get(i);
            int correct = Boolean.TRUE.equals(input.correct()) ? 1 : 0;
            if (existing == null) {
                QuestionOption option = new QuestionOption();
                option.setQuestionId(questionId);
                option.setOptionKey(key);
                option.setOptionText(input.text().trim());
                option.setIsCorrect(correct);
                option.setSortOrder(i + 1);
                questionOptionMapper.insert(option);
            } else {
                questionOptionMapper.reviveAndUpdate(existing.getId(),
                        input.text().trim(), correct, i + 1);
            }
        }
        for (Map.Entry<String, QuestionOption> entry : existingByKey.entrySet()) {
            if (!desiredKeys.contains(entry.getKey())
                    && (entry.getValue().getDeleteFlag() == null || entry.getValue().getDeleteFlag() == 0)) {
                questionOptionMapper.deleteById(entry.getValue().getId());
            }
        }
    }

    /** 阶段字典（D4-14）：仅含至少 1 个未删除阶段的学科 */
    private List<QuestionStatsResponse.StageGroup> buildStageDict() {
        List<SubjectDictItem> subjects = subjectService.listDict();
        Map<Long, String> subjectNames = new LinkedHashMap<>();
        for (SubjectDictItem item : subjects) {
            subjectNames.put(item.id(), item.name());
        }
        Map<Long, List<StageDictItem>> bySubject = new LinkedHashMap<>();
        for (StageDictItem stage : stageService.listDict()) {
            bySubject.computeIfAbsent(stage.subjectId(), k -> new ArrayList<>()).add(stage);
        }
        List<QuestionStatsResponse.StageGroup> groups = new ArrayList<>();
        for (Map.Entry<Long, List<StageDictItem>> entry : bySubject.entrySet()) {
            String subjectName = subjectNames.get(entry.getKey());
            if (subjectName == null) {
                continue;
            }
            groups.add(new QuestionStatsResponse.StageGroup(
                    entry.getKey(), subjectName,
                    entry.getValue().stream()
                            .map(s -> new QuestionStatsResponse.StageItem(s.id(), s.name()))
                            .toList()));
        }
        return groups;
    }

    private QuestionRow toRow(Question question, Map<Long, StageDictItem> stages,
                              Map<Long, String> subjectNames) {
        StageDictItem stage = stages.get(question.getStageId());
        return new QuestionRow(
                question.getId(), question.getContent(),
                question.getStageId(),
                stage == null ? "" : stage.name(),
                stage == null ? null : stage.subjectId(),
                stage == null ? null : subjectNames.get(stage.subjectId()),
                question.getType(), question.getDifficulty(), question.getStatus(),
                question.getRejectReason(), question.getTags(),
                question.getCreatedAt());
    }

    private Map<Long, StageDictItem> stageMap() {
        Map<Long, StageDictItem> map = new HashMap<>();
        for (StageDictItem item : stageService.listDict()) {
            map.put(item.id(), item);
        }
        return map;
    }

    private Map<Long, String> subjectNames() {
        Map<Long, String> map = new HashMap<>();
        for (SubjectDictItem item : subjectService.listDict()) {
            map.put(item.id(), item.name());
        }
        return map;
    }

    private Question requireQuestion(Long id) {
        Question question = questionMapper.selectById(id);
        if (question == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "题目不存在");
        }
        return question;
    }

    private static boolean isChoice(Integer type) {
        return Objects.equals(type, TYPE_SINGLE) || Objects.equals(type, TYPE_MULTI);
    }

    /** 标签归一（导入/新增同一口径）：多分隔符拆分去重，半角逗号存储 */
    static String normalizeTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String part : tags.split("[,，、;；]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !parts.contains(trimmed)) {
                parts.add(trimmed);
            }
        }
        return parts.isEmpty() ? null : String.join(",", parts);
    }

    static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
