package com.yunshu.zhixue.modules.interviewbank.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionBrief;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionCandidate;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionDetailResponse;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionRow;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionSaveRequest;
import com.yunshu.zhixue.modules.interviewbank.entity.InterviewQuestion;
import com.yunshu.zhixue.modules.interviewbank.mapper.InterviewQuestionMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 面试题库服务（04 §5.6 A-I01~A-I05）。
 *
 * <p>主题为自由文本（D4-20）：录入/编辑不比对词表、不写词表，筛选按文本模糊匹配（D4-21）。
 * 来源三字段（source_type/source_doc_name/source_seq）只讲出处、不随编辑变化（D4-19）。
 * status 恒为 1 已上架（无上架/下架入口，D3-2）；编辑为全量覆盖语义（A-I04）。
 */
@Service
@RequiredArgsConstructor
public class InterviewQuestionService {

    /** 来源：2 手工录入 / 3 手动导入（Excel）；1 知识库文档解析为历史值不再产生（D4-17） */
    public static final int SOURCE_MANUAL = 2;

    /** 状态：1 已上架（默认，无上架/下架入口） */
    public static final int STATUS_PUBLISHED = 1;

    /** 主题长度上限（interview_question.topic VARCHAR(50)） */
    public static final int MAX_TOPIC_LENGTH = 50;

    /** 标签存储上限（interview_question.tags VARCHAR(255)） */
    public static final int MAX_TAGS_LENGTH = 255;

    private final InterviewQuestionMapper interviewQuestionMapper;
    private final SubjectService subjectService;

    /** 面试题列表（A-I01）：题干关键词 + 学科 + 主题模糊 / 只看未分类 + 难度筛选 */
    public PageResult<InterviewQuestionRow> list(String keyword, Long subjectId, String topic,
                                                 Integer difficulty, Boolean unclassified,
                                                 Long page, Long pageSize) {
        String topicText = topic == null ? "" : topic.trim();
        boolean onlyUntagged = Boolean.TRUE.equals(unclassified);
        if (!topicText.isEmpty() && onlyUntagged) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "主题筛选与「只看未分类」不能同时使用");
        }
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        LambdaQueryWrapper<InterviewQuestion> wrapper = Wrappers.<InterviewQuestion>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(InterviewQuestion::getContent, keyword.trim());
        }
        if (subjectId != null) {
            wrapper.eq(InterviewQuestion::getSubjectId, subjectId);
        }
        if (onlyUntagged) {
            // 未分类 = 主题为空
            wrapper.and(w -> w.isNull(InterviewQuestion::getTopic).or().eq(InterviewQuestion::getTopic, ""));
        } else if (!topicText.isEmpty()) {
            wrapper.like(InterviewQuestion::getTopic, topicText);
        }
        if (difficulty != null) {
            wrapper.eq(InterviewQuestion::getDifficulty, difficulty);
        }
        wrapper.orderByDesc(InterviewQuestion::getId);

        Page<InterviewQuestion> result =
                interviewQuestionMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }
        Map<Long, String> subjectNames = subjectNames();
        List<InterviewQuestionRow> rows = result.getRecords().stream()
                .map(q -> new InterviewQuestionRow(
                        q.getId(), q.getContent(), q.getTopic(), q.getDifficulty(),
                        splitTags(q.getTags()),
                        q.getSubjectId(), subjectNames.getOrDefault(q.getSubjectId(), ""),
                        q.getSourceType(), q.getSourceDocName(), q.getSourceSeq(),
                        q.getCreatedAt()))
                .toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /**
     * AI 面试出题抽取（04 §4.7 P-I02 规则②：已上架题按学科 + 难度随机抽取，经 Service 跨模块取数）。
     *
     * @param limit 最多返回条数（不足由调用方 AI 补生成）
     */
    public List<InterviewQuestionBrief> drawPublished(Long subjectId, Integer difficulty, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        LambdaQueryWrapper<InterviewQuestion> wrapper = Wrappers.<InterviewQuestion>lambdaQuery()
                .eq(InterviewQuestion::getSubjectId, subjectId)
                .eq(InterviewQuestion::getDifficulty, difficulty)
                .eq(InterviewQuestion::getStatus, STATUS_PUBLISHED)
                .last("ORDER BY RAND() LIMIT " + limit);
        return interviewQuestionMapper.selectList(wrapper).stream()
                .map(q -> new InterviewQuestionBrief(q.getId(), q.getSubjectId(), q.getDifficulty(),
                        q.getContent(), q.getReferenceAnswer()))
                .toList();
    }

    /**
     * 动态抽题候选清单（04 §4.7 P-I03 修订：按学科 + 难度返回全部已上架题 id + 题干，
     * 供 AI 结合作答上下文选题；参考答案在选中后经 {@link #getPublished} 单独取）。
     */
    public List<InterviewQuestionCandidate> listCandidates(Long subjectId, Integer difficulty) {
        LambdaQueryWrapper<InterviewQuestion> wrapper = Wrappers.<InterviewQuestion>lambdaQuery()
                .select(InterviewQuestion::getId, InterviewQuestion::getContent)
                .eq(InterviewQuestion::getSubjectId, subjectId)
                .eq(InterviewQuestion::getDifficulty, difficulty)
                .eq(InterviewQuestion::getStatus, STATUS_PUBLISHED)
                .orderByAsc(InterviewQuestion::getId);
        return interviewQuestionMapper.selectList(wrapper).stream()
                .map(q -> new InterviewQuestionCandidate(q.getId(), q.getContent()))
                .toList();
    }

    /** 取单道已上架题的完整信息（选题后取参考答案；不存在/不可见返回 empty） */
    public java.util.Optional<InterviewQuestionBrief> getPublished(Long id) {
        InterviewQuestion question = interviewQuestionMapper.selectById(id);
        if (question == null || question.getStatus() != STATUS_PUBLISHED) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new InterviewQuestionBrief(
                question.getId(), question.getSubjectId(), question.getDifficulty(),
                question.getContent(), question.getReferenceAnswer()));
    }

    /** 面试题详情（A-I02） */
    public InterviewQuestionDetailResponse detail(Long id) {
        InterviewQuestion question = requireQuestion(id);
        Map<Long, String> subjectNames = subjectNames();
        return new InterviewQuestionDetailResponse(
                question.getId(),
                question.getSubjectId(),
                subjectNames.getOrDefault(question.getSubjectId(), ""),
                question.getContent(),
                question.getReferenceAnswer(),
                question.getTopic(),
                question.getDifficulty(),
                splitTags(question.getTags()),
                question.getSourceType(),
                question.getSourceDocName(),
                question.getSourceSeq(),
                question.getStatus(),
                question.getCreatedAt(),
                question.getUpdatedAt());
    }

    /** 手工录入题目（A-I03）：source_type=2 手工录入，status=1 已上架 */
    @Transactional
    public void create(InterviewQuestionSaveRequest request) {
        Long subjectId = validateSubject(request.subjectId());
        InterviewQuestion question = new InterviewQuestion();
        question.setSubjectId(subjectId);
        question.setStatus(STATUS_PUBLISHED);
        question.setSourceType(SOURCE_MANUAL);
        applyRequest(question, request);
        interviewQuestionMapper.insert(question);
    }

    /**
     * 编辑题目（A-I04）：全字段覆盖（未填即清空，同 A-Q05）。
     * 来源三字段不因编辑而变（D4-19）。
     */
    @Transactional
    public void update(Long id, InterviewQuestionSaveRequest request) {
        InterviewQuestion question = requireQuestion(id);
        Long subjectId = validateSubject(request.subjectId());
        // 全量覆盖含 NULL 清空（topic/referenceAnswer/tags 可清），updateById 忽略 NULL，须显式 set
        String topic = normalizeTopic(request.topic());
        String tags = normalizeTags(request.tags());
        if (tags != null && tags.length() > MAX_TAGS_LENGTH) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "标签拼接后长度不能超过 " + MAX_TAGS_LENGTH);
        }
        interviewQuestionMapper.update(null, Wrappers.<InterviewQuestion>lambdaUpdate()
                .eq(InterviewQuestion::getId, question.getId())
                .set(InterviewQuestion::getSubjectId, subjectId)
                .set(InterviewQuestion::getContent, request.content().trim())
                .set(InterviewQuestion::getReferenceAnswer, emptyToNull(request.referenceAnswer()))
                .set(InterviewQuestion::getTopic, topic)
                .set(InterviewQuestion::getDifficulty,
                        request.difficulty() == null ? 2 : request.difficulty())
                .set(InterviewQuestion::getTags, tags));
    }

    /** 删除题目（A-I05，逻辑删除；删除提示按来源区分在前端） */
    @Transactional
    public void delete(Long id) {
        requireQuestion(id);
        interviewQuestionMapper.deleteById(id);
    }

    // ---------- 内部工具 ----------

    private InterviewQuestion requireQuestion(Long id) {
        InterviewQuestion question = interviewQuestionMapper.selectById(id);
        if (question == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "面试题不存在或已删除");
        }
        return question;
    }

    /** 校验所属学科存在（未删除），返回学科 id */
    private Long validateSubject(Long subjectId) {
        boolean exists = subjectService.listDict().stream()
                .anyMatch(s -> Objects.equals(s.id(), subjectId));
        if (!exists) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "所属学科不存在，请重新选择");
        }
        return subjectId;
    }

    /** 录入/编辑共用字段映射（校验口径同 A-I03） */
    private void applyRequest(InterviewQuestion question, InterviewQuestionSaveRequest request) {
        String content = request.content().trim();
        String topic = normalizeTopic(request.topic());
        String tags = normalizeTags(request.tags());
        if (tags != null && tags.length() > MAX_TAGS_LENGTH) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "标签拼接后长度不能超过 " + MAX_TAGS_LENGTH);
        }
        question.setContent(content);
        question.setReferenceAnswer(emptyToNull(request.referenceAnswer()));
        question.setTopic(topic);
        question.setDifficulty(request.difficulty() == null ? 2 : request.difficulty());
        question.setTags(tags);
    }

    /** 主题归一：去首尾空格后 ≤50 字符，空 → NULL（未分类）；不校验词表（D4-20） */
    static String normalizeTopic(String topic) {
        if (topic == null) {
            return null;
        }
        String trimmed = topic.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_TOPIC_LENGTH) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "主题长度不能超过 " + MAX_TOPIC_LENGTH + " 个字符");
        }
        return trimmed;
    }

    /** 标签归一：按中英文逗号/顿号/分号拆分去重去空，统一半角逗号存储（04 §2 多值字段） */
    static String normalizeTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return null;
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String part : tags.split("[,，、;；]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return set.isEmpty() ? null : String.join(",", set);
    }

    /** 响应侧 tags 拆分为数组（04 §2：响应统一返回字符串数组） */
    static List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String emptyToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    private Map<Long, String> subjectNames() {
        return subjectService.listDict().stream()
                .collect(Collectors.toMap(SubjectDictItem::id, SubjectDictItem::name, (a, b) -> a));
    }
}
