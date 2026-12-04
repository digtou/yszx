package com.yunshu.zhixue.modules.study.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.ai.dto.GradeResult;
import com.yunshu.zhixue.modules.ai.service.ShortAnswerGrader;
import com.yunshu.zhixue.modules.question.dto.PracticeQuestionData;
import com.yunshu.zhixue.modules.question.service.QuestionService;
import com.yunshu.zhixue.modules.study.dto.PracticeStartRequest;
import com.yunshu.zhixue.modules.study.dto.PracticeStartResponse;
import com.yunshu.zhixue.modules.study.dto.PracticeSubmitRequest;
import com.yunshu.zhixue.modules.study.dto.PracticeSubmitResponse;
import com.yunshu.zhixue.modules.study.entity.PracticeRecord;
import com.yunshu.zhixue.modules.study.entity.WrongQuestion;
import com.yunshu.zhixue.modules.study.mapper.PracticeRecordMapper;
import com.yunshu.zhixue.modules.study.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * 刷题练习服务（04 §4.4 P-P01/P-P02）。
 *
 * <p>P-P01 组卷：按 source（题目卡直接练 / 学科阶段组卷 / 错题重做）抽取已上架题目，
 * 题目卡不下发答案与解析；P-P02 判分：客观题服务端重判分（防伪造）、简答同步 AI 批改
 * （未配置/失败降级关键词判分），逐题写 practice_record 并 upsert 错题本。
 * practiceId 为前端会话标识，服务端不生成、不校验、不持久化（A6）。
 * 跨模块取数只经 QuestionService 与 DTO（02 §3.2）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PracticeService {

    /** 题量上限（P-P01：不传按上限） */
    private static final int MAX_COUNT = 50;

    /** 简答通过线（P-P02：score >= 6 判通过） */
    private static final int SHORT_PASS_SCORE = 6;

    /** 答对进入/保持已掌握的纠正次数阈值 */
    private static final int MASTER_THRESHOLD = 3;

    private static final String SOURCE_QUESTION = "question";
    private static final String SOURCE_SUBJECT = "subject";
    private static final String SOURCE_WRONG_REDO = "wrong_redo";

    private final QuestionService questionService;
    private final PracticeRecordMapper practiceRecordMapper;
    private final WrongQuestionMapper wrongQuestionMapper;
    private final ShortAnswerGrader shortAnswerGrader;
    /** P-P02 落库短事务（判分在事务外，落库+死锁重试） */
    private final PlatformTransactionManager transactionManager;

    /** P-P01 开始练习：组卷并返回题目卡（无服务端状态，practiceId 原样回传） */
    public PracticeStartResponse start(Long studentId, PracticeStartRequest request) {
        String source = request.source() == null ? "" : request.source().trim();
        if (!SOURCE_QUESTION.equals(source) && !SOURCE_SUBJECT.equals(source)
                && !SOURCE_WRONG_REDO.equals(source)) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "source 不合法");
        }
        int mode = normalizeMode(request.mode());
        int count = normalizeCount(request.count());
        Integer type = normalizeType(request.type());
        Integer difficulty = normalizeDifficulty(request.difficulty());

        List<PracticeQuestionData> selected;
        String title;
        switch (source) {
            case SOURCE_QUESTION -> {
                if (request.questionId() == null) {
                    throw BizException.of(ErrorCode.PARAM_INVALID, "source=question 时 questionId 不能为空");
                }
                PracticeQuestionData data = questionService.getVisible(request.questionId());
                if (data == null) {
                    throw BizException.of(ErrorCode.NOT_FOUND, "题目不存在或已下架");
                }
                selected = List.of(data);
                title = data.stageName();
            }
            case SOURCE_WRONG_REDO -> {
                selected = pickWrongRedo(studentId, count, mode);
                if (selected.isEmpty()) {
                    throw BizException.of(ErrorCode.QUESTION_POOL_INSUFFICIENT, "无待复习的错题");
                }
                title = "错题重做";
            }
            default -> {
                List<PracticeQuestionData> pool = questionService.queryPracticePool(
                        request.subjectId(), request.stageId(), type, difficulty);
                if (pool.isEmpty()) {
                    throw BizException.of(ErrorCode.QUESTION_POOL_INSUFFICIENT, "没有符合条件的题目");
                }
                selected = takeSample(pool, count, mode);
                title = resolveScopedTitle(pool.get(0), request);
            }
        }

        List<PracticeStartResponse.QuestionCard> cards = selected.stream()
                .map(this::toCard)
                .toList();
        return new PracticeStartResponse(request.practiceId(), title, cards);
    }

    /**
     * P-P02 提交作答：客观题代码判分 + 简答 AI 批改，逐题落库并维护错题本。
     *
     * <p>两阶段（2026-12-04 交卷死锁修复）：判分（含简答 AI 批改，耗时可达数十秒）在
     * **事务外**完成，不持有任何数据库锁；落库走短事务，遇死锁自动重试一次——
     * 原实现把 AI 批改包在 @Transactional 内，批量交卷时长事务持锁与并发写
     * wrong_question 互锁，导致 500「Deadlock found」。
     */
    public PracticeSubmitResponse submit(Long studentId, PracticeSubmitRequest request) {
        int mode = normalizeMode(request.mode());
        List<PracticeSubmitRequest.AnswerItem> answers = request.answers();
        for (PracticeSubmitRequest.AnswerItem item : answers) {
            if (item.questionId() == null) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "questionId 不能为空");
            }
            if (item.answer() == null || item.answer().isBlank()) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "作答不能为空");
            }
        }

        List<Long> ids = answers.stream()
                .map(PracticeSubmitRequest.AnswerItem::questionId)
                .distinct()
                .toList();
        Map<Long, PracticeQuestionData> dataById = new HashMap<>();
        for (PracticeQuestionData data : questionService.listVisibleByIds(ids)) {
            dataById.put(data.id(), data);
        }
        for (Long id : ids) {
            if (!dataById.containsKey(id)) {
                throw BizException.of(ErrorCode.NOT_FOUND, "题目不存在或已下架，需重新开始练习");
            }
        }
        // 简答批改前置校验：缺参考答案确实无法批改 → 20010（先于任何写库，无副作用）
        for (PracticeSubmitRequest.AnswerItem item : answers) {
            PracticeQuestionData data = dataById.get(item.questionId());
            if (isShort(data) && isBlank(data.answer())) {
                throw BizException.of(ErrorCode.AI_SERVICE_UNAVAILABLE,
                        "该题缺少参考答案，暂无法批改，请联系管理员补充");
            }
        }

        // 阶段1：判分（事务外，AI 批改不持锁）
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<GradedAnswer> graded = new ArrayList<>(answers.size());
        for (PracticeSubmitRequest.AnswerItem item : answers) {
            PracticeQuestionData data = dataById.get(item.questionId());
            graded.add(new GradedAnswer(data, item, judge(data, item.answer())));
        }

        // 阶段2：短事务落库，死锁自动重试一次
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        for (int attempt = 0; ; attempt++) {
            try {
                return tx.execute(status -> persistSubmission(studentId, mode, graded, now));
            } catch (RuntimeException e) {
                if (attempt == 0 && isDeadlock(e)) {
                    log.warn("P-P02 落库死锁，自动重试一次：{}", e.getMessage());
                    continue;
                }
                throw e;
            }
        }
    }

    /** 落库（须在事务内调用）：practice_record 逐题插入 + 错题本维护 */
    private PracticeSubmitResponse persistSubmission(Long studentId, int mode,
                                                     List<GradedAnswer> graded, LocalDateTime now) {
        List<PracticeSubmitResponse.ResultItem> results = new ArrayList<>(graded.size());
        for (GradedAnswer g : graded) {
            PracticeRecord record = new PracticeRecord();
            record.setStudentId(studentId);
            record.setQuestionId(g.data().id());
            record.setMode(mode);
            record.setIsCorrect(g.judgement().isCorrect() ? 1 : 0);
            record.setDurationSeconds(g.item().durationSeconds());
            record.setPracticedAt(now);
            practiceRecordMapper.insert(record);

            upsertWrongQuestion(studentId, g.data().id(), g.item().answer(),
                    g.judgement().isCorrect(), now);

            results.add(new PracticeSubmitResponse.ResultItem(
                    g.data().id(), g.data().type(), g.judgement().isCorrect(), g.judgement().score(),
                    g.judgement().displayAnswer(), g.data().analysis(),
                    g.judgement().aiFeedback(), g.judgement().degraded()));
        }
        return new PracticeSubmitResponse(results);
    }

    /** 判分阶段中间结果 */
    private record GradedAnswer(PracticeQuestionData data,
                                PracticeSubmitRequest.AnswerItem item,
                                Judgement judgement) {
    }

    /** MySQL 死锁识别（供短事务重试） */
    private boolean isDeadlock(Throwable e) {
        for (Throwable t = e; t != null; t = (t.getCause() == t ? null : t.getCause())) {
            String msg = t.getMessage();
            if (msg != null && msg.contains("Deadlock found")) {
                return true;
            }
        }
        return false;
    }

    // ---------- 组卷 ----------

    /** 错题重做池：待复习错题按最近答错倒序，过滤不可见题目，随机模式打乱后截取 */
    private List<PracticeQuestionData> pickWrongRedo(Long studentId, int count, int mode) {
        List<WrongQuestion> wrongs = wrongQuestionMapper.selectList(
                Wrappers.<WrongQuestion>lambdaQuery()
                        .eq(WrongQuestion::getStudentId, studentId)
                        .eq(WrongQuestion::getStatus, 1)
                        .orderByDesc(WrongQuestion::getLastWrongAt)
                        .orderByDesc(WrongQuestion::getId));
        if (wrongs.isEmpty()) {
            return List.of();
        }
        List<Long> wrongIds = wrongs.stream().map(WrongQuestion::getQuestionId).toList();
        Map<Long, PracticeQuestionData> visible = new HashMap<>();
        for (PracticeQuestionData data : questionService.listVisibleByIds(wrongIds)) {
            visible.put(data.id(), data);
        }
        List<PracticeQuestionData> ordered = wrongIds.stream()
                .map(visible::get)
                .filter(Objects::nonNull)
                .toList();
        return takeSample(ordered, count, mode);
    }

    /** 顺序取前 count；随机/考试模式先打乱全池再截取（mode 由 P-P01 下发即服务端决定题序） */
    private List<PracticeQuestionData> takeSample(List<PracticeQuestionData> pool, int count, int mode) {
        List<PracticeQuestionData> copy = new ArrayList<>(pool);
        if (mode != 1) {
            Collections.shuffle(copy);
        }
        return copy.size() <= count ? copy : new ArrayList<>(copy.subList(0, count));
    }

    /** 练习标题：限定阶段取阶段名、限定学科取学科名、两者都不限定取「综合练习」 */
    private String resolveScopedTitle(PracticeQuestionData sample, PracticeStartRequest request) {
        if (request.stageId() != null) {
            return sample.stageName();
        }
        if (request.subjectId() != null) {
            return sample.subjectName();
        }
        return "综合练习";
    }

    /**
     * 组卷响应组装（P-P01 与 P-W03 错题重做共用口径）：
     * 题目卡裁掉答案/解析/正误，practiceId 缺省回传 null（错题重做由前端自行持有会话标识）。
     */
    public PracticeStartResponse buildStartResponse(String practiceId, String title,
                                                    List<PracticeQuestionData> questions) {
        return new PracticeStartResponse(practiceId, title,
                questions.stream().map(this::toCard).toList());
    }

    /** 题目卡：裁掉答案/解析/正误；判断题 options 固定为空数组（前端按正确/错误渲染） */
    private PracticeStartResponse.QuestionCard toCard(PracticeQuestionData data) {
        List<PracticeStartResponse.OptionItem> options = isJudge(data)
                ? List.of()
                : data.options().stream()
                        .map(o -> new PracticeStartResponse.OptionItem(o.key(), o.text()))
                        .toList();
        return new PracticeStartResponse.QuestionCard(
                data.id(), data.type(), data.difficulty(), data.content(), options);
    }

    // ---------- 判分 ----------

    /** 单题判分：客观题代码判定，简答走 AI（降级关键词），配置异常 → 10006 */
    private Judgement judge(PracticeQuestionData data, String rawAnswer) {
        return switch (data.type() == null ? -1 : data.type()) {
            case QuestionService.TYPE_SINGLE -> judgeSingle(data, rawAnswer);
            case QuestionService.TYPE_MULTI -> judgeMulti(data, rawAnswer);
            case QuestionService.TYPE_JUDGE -> judgeJudge(data, rawAnswer);
            case QuestionService.TYPE_SHORT -> judgeShort(data, rawAnswer);
            default -> throw BizException.of(ErrorCode.INTERNAL_ERROR, "题型配置异常，无法判分");
        };
    }

    private Judgement judgeSingle(PracticeQuestionData data, String rawAnswer) {
        String correctKey = data.options().stream()
                .filter(PracticeQuestionData.OptionData::correct)
                .map(PracticeQuestionData.OptionData::key)
                .findFirst()
                .orElseThrow(() -> BizException.of(ErrorCode.INTERNAL_ERROR,
                        "题目未配置正确选项，无法判分"));
        String student = rawAnswer.trim().toUpperCase(Locale.ROOT);
        boolean isCorrect = student.equals(correctKey.trim().toUpperCase(Locale.ROOT));
        return new Judgement(isCorrect, isCorrect ? 10 : 0,
                correctKey.toUpperCase(Locale.ROOT), null, null);
    }

    private Judgement judgeMulti(PracticeQuestionData data, String rawAnswer) {
        Set<String> correctKeys = new TreeSet<>();
        for (PracticeQuestionData.OptionData option : data.options()) {
            if (option.correct()) {
                correctKeys.add(option.key().trim().toUpperCase(Locale.ROOT));
            }
        }
        if (correctKeys.isEmpty()) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR, "题目未配置正确选项，无法判分");
        }
        Set<String> studentKeys = parseMultiAnswer(rawAnswer);
        boolean isCorrect = studentKeys.equals(correctKeys);
        String display = String.join(",", correctKeys);
        return new Judgement(isCorrect, isCorrect ? 10 : 0, display, null, null);
    }

    private Judgement judgeJudge(PracticeQuestionData data, String rawAnswer) {
        String correct = data.answer() == null ? "" : data.answer().trim();
        if (!"正确".equals(correct) && !"错误".equals(correct)) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR, "判断题答案配置异常，无法判分");
        }
        String student = normalizeJudgeAnswer(rawAnswer);
        boolean isCorrect = student.equals(correct);
        return new Judgement(isCorrect, isCorrect ? 10 : 0, correct, null, null);
    }

    private Judgement judgeShort(PracticeQuestionData data, String rawAnswer) {
        String reference = data.answer().trim();
        GradeResult grade = shortAnswerGrader.grade(data.content(), reference, rawAnswer.trim());
        boolean isCorrect = grade.score() >= SHORT_PASS_SCORE;
        PracticeSubmitResponse.AiFeedback feedback = new PracticeSubmitResponse.AiFeedback(
                grade.score(), grade.feedback(), grade.keyPoints(), reference);
        return new Judgement(isCorrect, grade.score(), reference, feedback,
                grade.degraded() ? Boolean.TRUE : null);
    }

    /** 多选作答解析："A,C" / "A，C" / "A C" 均可，统一为大写集合 */
    private Set<String> parseMultiAnswer(String rawAnswer) {
        Set<String> keys = new TreeSet<>();
        for (String token : rawAnswer.split("[,，、\\s]+")) {
            String key = token.trim().toUpperCase(Locale.ROOT);
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return keys;
    }

    /** 判断作答归一：对/true → 正确，错/false → 错误，其余原样（比对不中即判错） */
    private String normalizeJudgeAnswer(String rawAnswer) {
        String value = rawAnswer.trim();
        if ("对".equalsIgnoreCase(value) || "true".equalsIgnoreCase(value)) {
            return "正确";
        }
        if ("错".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return "错误";
        }
        return value;
    }

    // ---------- 错题本 upsert（P-P02 规则④⑤ / Q1） ----------

    private void upsertWrongQuestion(Long studentId, Long questionId, String answer,
                                     boolean isCorrect, LocalDateTime now) {
        WrongQuestion existing = wrongQuestionMapper.selectOne(
                Wrappers.<WrongQuestion>lambdaQuery()
                        .eq(WrongQuestion::getStudentId, studentId)
                        .eq(WrongQuestion::getQuestionId, questionId)
                        .last("LIMIT 1"));
        try {
            if (!isCorrect) {
                if (existing == null) {
                    WrongQuestion row = new WrongQuestion();
                    row.setStudentId(studentId);
                    row.setQuestionId(questionId);
                    row.setErrorCount(1);
                    row.setCorrectedCount(0);
                    row.setStatus(1);
                    row.setLastWrongAt(now);
                    row.setLastAnswer(answer);
                    wrongQuestionMapper.insert(row);
                } else {
                    existing.setErrorCount(nvl(existing.getErrorCount()) + 1);
                    existing.setLastWrongAt(now);
                    existing.setLastAnswer(answer);
                    // 答错中断纠正连对：归零；已掌握回退待复习（Q1）
                    existing.setCorrectedCount(0);
                    if (existing.getStatus() != null && existing.getStatus() == 2) {
                        existing.setStatus(1);
                    }
                    wrongQuestionMapper.updateById(existing);
                }
            } else if (existing != null) {
                int corrected = nvl(existing.getCorrectedCount()) + 1;
                existing.setCorrectedCount(corrected);
                if (corrected >= MASTER_THRESHOLD) {
                    existing.setStatus(2);
                }
                wrongQuestionMapper.updateById(existing);
            }
        } catch (DataIntegrityViolationException e) {
            // 并发首次答错撞唯一键：按已存在行重试一次更新路径
            log.warn("错题 upsert 并发冲突，questionId={}", questionId);
            if (!isCorrect) {
                WrongQuestion row = wrongQuestionMapper.selectOne(
                        Wrappers.<WrongQuestion>lambdaQuery()
                                .eq(WrongQuestion::getStudentId, studentId)
                                .eq(WrongQuestion::getQuestionId, questionId)
                                .last("LIMIT 1"));
                if (row != null) {
                    row.setErrorCount(nvl(row.getErrorCount()) + 1);
                    row.setLastWrongAt(now);
                    row.setLastAnswer(answer);
                    row.setCorrectedCount(0);
                    if (row.getStatus() != null && row.getStatus() == 2) {
                        row.setStatus(1);
                    }
                    wrongQuestionMapper.updateById(row);
                }
            }
        }
    }

    // ---------- 校验与工具 ----------

    private int normalizeMode(Integer mode) {
        if (mode == null) {
            return 1;
        }
        if (mode != 1 && mode != 2 && mode != 3) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "mode 取值为 1、2 或 3");
        }
        return mode;
    }

    private int normalizeCount(Integer count) {
        if (count == null) {
            return MAX_COUNT;
        }
        if (count < 1 || count > MAX_COUNT) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "count 取值范围 1~50");
        }
        return count;
    }

    private Integer normalizeType(Integer type) {
        if (type == null) {
            return null;
        }
        if (type < QuestionService.TYPE_SINGLE || type > QuestionService.TYPE_SHORT) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "type 取值为 1~4");
        }
        return type;
    }

    private Integer normalizeDifficulty(Integer difficulty) {
        if (difficulty == null) {
            return null;
        }
        if (difficulty < 1 || difficulty > 3) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "difficulty 取值为 1~3");
        }
        return difficulty;
    }

    private static boolean isShort(PracticeQuestionData data) {
        return data.type() != null && data.type() == QuestionService.TYPE_SHORT;
    }

    private static boolean isJudge(PracticeQuestionData data) {
        return data.type() != null && data.type() == QuestionService.TYPE_JUDGE;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    /** 单题判分结果（内部） */
    private record Judgement(boolean isCorrect, int score, String displayAnswer,
                             PracticeSubmitResponse.AiFeedback aiFeedback, Boolean degraded) {
    }
}
