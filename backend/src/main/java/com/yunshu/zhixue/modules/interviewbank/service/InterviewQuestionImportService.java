package com.yunshu.zhixue.modules.interviewbank.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.util.ExcelUtil;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewImportConfirmResponse;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewImportLine;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewImportPreviewResponse;
import com.yunshu.zhixue.modules.interviewbank.entity.InterviewQuestion;
import com.yunshu.zhixue.modules.interviewbank.mapper.InterviewQuestionMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.support.log.IpContext;
import com.yunshu.zhixue.support.log.OperationLogEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 面试题批量导入（04 §5.6 A-I07/A-I08/A-I15，两段式同步执行）。
 *
 * <p>Excel 6 列（按表头名识别、列顺序可变）：所属学科、题干、难度、主题、标签、参考答案。
 * 「所属学科」列是学科归属的唯一权威来源，单文件可跨学科混排。
 * 校验口径：任一行无效 → 30005 整份拒绝、一行不写库；警告行（难度留空）照常入库。
 * 确认入库：status=1 已上架、source_type=3 手动导入、不查重。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewQuestionImportService {

    /** 导入列（Excel 表头，兼容常见别名） */
    static final String COL_SUBJECT = "所属学科";
    static final String COL_CONTENT = "题干";
    static final String COL_DIFFICULTY = "难度";
    static final String COL_TOPIC = "主题";
    static final String COL_TAGS = "标签";
    static final String COL_ANSWER = "参考答案";
    static final List<String> REQUIRED_COLUMNS = List.of(COL_SUBJECT, COL_CONTENT);
    static final int MAX_PREVIEW_ROWS = 200;

    private final InterviewQuestionMapper interviewQuestionMapper;
    private final SubjectService subjectService;
    private final StringRedisTemplate redisTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    /** 预览暂存（Redis，TTL 30min） */
    record PreviewPayload(String fileName, List<InterviewImportLine> lines) {
    }

    /**
     * 两段式①（A-I07）：上传解析 → 逐行校验 → 预览 + token。
     * 文件级失败：非 Excel / 超 5MB → 10008；缺必需列 / 无数据行 / 超 500 行 → 10000。
     * 任一行无效 → 30005 + fileErrors，整份拒绝、一行不写库。
     */
    public InterviewImportPreviewResponse preview(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.of(ErrorCode.FILE_INVALID, "请上传 Excel 文件");
        }
        if (file.getSize() > AppConstants.EXCEL_MAX_FILE_SIZE_BYTES) {
            throw BizException.of(ErrorCode.FILE_INVALID, "文件大小不能超过 5MB");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!originalName.toLowerCase().endsWith(".xlsx") && !originalName.toLowerCase().endsWith(".xls")) {
            throw BizException.of(ErrorCode.FILE_INVALID, "仅支持 .xlsx / .xls 格式的 Excel 文件");
        }

        ExcelUtil.SheetData sheet;
        try {
            sheet = ExcelUtil.readFirstSheet(file.getInputStream());
        } catch (IOException e) {
            throw BizException.of(ErrorCode.FILE_INVALID, "文件内容无法解析，请确认为有效的 Excel 文件");
        }
        Map<String, String> columns = resolveColumns(sheet.headers());
        for (String required : REQUIRED_COLUMNS) {
            if (!columns.containsKey(required)) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "缺少必需列「" + required + "」");
            }
        }
        if (sheet.rows().isEmpty()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "文件中没有数据行");
        }
        if (sheet.rows().size() > AppConstants.INTERVIEW_QUESTION_IMPORT_MAX_ROWS) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "单次导入不能超过 " + AppConstants.INTERVIEW_QUESTION_IMPORT_MAX_ROWS + " 行");
        }

        Map<Long, SubjectDictItem> subjects = subjectMap();
        Map<String, Long> subjectIdsByName = new HashMap<>();
        for (SubjectDictItem item : subjects.values()) {
            subjectIdsByName.put(item.name(), item.id());
        }
        List<ApiResponse.FileError> errors = new ArrayList<>();
        List<InterviewImportPreviewResponse.Warning> warnings = new ArrayList<>();
        List<InterviewImportLine> lines = new ArrayList<>();
        List<InterviewImportPreviewResponse.Row> previewRows = new ArrayList<>();
        // 涉及学科计数（保持文件内首次出现顺序，预览页展示「涉及学科」）
        Map<Long, Integer> countBySubject = new LinkedHashMap<>();

        for (ExcelUtil.RowData row : sheet.rows()) {
            String subjectText = text(row, columns, COL_SUBJECT);
            String content = text(row, columns, COL_CONTENT);
            String difficultyText = text(row, columns, COL_DIFFICULTY);
            String topicText = text(row, columns, COL_TOPIC);
            String tagsText = text(row, columns, COL_TAGS);
            String answerText = text(row, columns, COL_ANSWER);

            // ① 所属学科：按 subject.name 唯一命中（仅未删除），不自动创建
            Long subjectId = subjectIdsByName.get(subjectText);
            if (subjectText.isEmpty() || subjectId == null) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_SUBJECT,
                        subjectText.isEmpty() ? "所属学科不能为空"
                                : "所属学科「" + subjectText + "」不存在（不自动创建学科）"));
                continue;
            }
            // ② 题干：去首尾空格后非空且 ≤2000
            if (content.isEmpty()) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_CONTENT, "题干不能为空"));
                continue;
            }
            if (content.length() > 2000) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_CONTENT,
                        "题干长度不能超过 2000 个字符"));
                continue;
            }
            // ③ 难度：简单/中等/困难（含易/中/难）或 1/2/3；留空默认中等（警告行照常入库）
            Integer difficulty;
            if (difficultyText.isEmpty()) {
                difficulty = 2;
                warnings.add(new InterviewImportPreviewResponse.Warning(
                        row.rowNumber(), "难度留空，按「中等」入库"));
            } else {
                difficulty = parseDifficulty(difficultyText);
                if (difficulty == null) {
                    errors.add(new ApiResponse.FileError(row.rowNumber(), COL_DIFFICULTY,
                            "难度仅支持 简单/中等/困难（或 1/2/3）"));
                    continue;
                }
            }
            // ④ 主题：≤50 字符、原样落库，留空即未分类；不比对词表、不因取值拒绝行（D4-21）
            String topic;
            try {
                topic = InterviewQuestionService.normalizeTopic(topicText);
            } catch (BizException e) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_TOPIC,
                        "主题长度不能超过 " + InterviewQuestionService.MAX_TOPIC_LENGTH + " 个字符"));
                continue;
            }
            // ⑤ 标签：拆分去重去空后半角逗号存储；拼接超长该行无效
            String tags = InterviewQuestionService.normalizeTags(tagsText);
            if (tags != null && tags.length() > InterviewQuestionService.MAX_TAGS_LENGTH) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_TAGS,
                        "标签拼接后长度不能超过 " + InterviewQuestionService.MAX_TAGS_LENGTH));
                continue;
            }
            // ⑥ 参考答案：自由文本保留换行，可留空

            int seq = lines.size() + 1;
            lines.add(new InterviewImportLine(row.rowNumber(), seq, subjectId,
                    content, answerText.isEmpty() ? null : answerText, topic, difficulty, tags));
            countBySubject.merge(subjectId, 1, Integer::sum);
            if (previewRows.size() < MAX_PREVIEW_ROWS) {
                previewRows.add(new InterviewImportPreviewResponse.Row(
                        row.rowNumber(), subjects.get(subjectId).name(), content,
                        topic, difficulty, tags == null ? "" : tags));
            }
        }

        if (!errors.isEmpty()) {
            throw BizException.fileErrors(errors);
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        LoginUser user = CurrentUser.require();
        try {
            String json = objectMapper.writeValueAsString(new PreviewPayload(originalName, lines));
            redisTemplate.opsForValue().set(
                    previewKey(user.getId(), token), json, Duration.ofMinutes(30));
        } catch (Exception e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }

        List<InterviewImportPreviewResponse.SubjectSummary> subjectSummary = countBySubject.entrySet().stream()
                .map(e -> new InterviewImportPreviewResponse.SubjectSummary(
                        e.getKey(), subjects.get(e.getKey()).name(), e.getValue()))
                .toList();

        return new InterviewImportPreviewResponse(
                originalName, file.getSize(), lines.size(),
                subjectSummary,
                warnings.size(),
                warnings.size() > MAX_PREVIEW_ROWS ? warnings.subList(0, MAX_PREVIEW_ROWS) : warnings,
                previewRows, token);
    }

    /**
     * 两段式②（A-I08）：消费 token 单事务入库（不查重，status=1 已上架）。
     * 系统字段：source_type=3、source_doc_name=文件名、source_seq=数据行序号（从 1 开始）。
     * 写入后记 1 条汇总操作日志（文件名 + 成功条数）。
     */
    @Transactional
    public InterviewImportConfirmResponse confirm(String previewToken) {
        LoginUser user = CurrentUser.require();
        String key = previewKey(user.getId(), previewToken);
        String json = redisTemplate.opsForValue().get(key);
        if (json == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "预览已过期，请重新上传文件");
        }
        redisTemplate.delete(key);
        PreviewPayload payload;
        try {
            payload = objectMapper.readValue(json, new TypeReference<PreviewPayload>() {
            });
        } catch (Exception e) {
            throw BizException.of(ErrorCode.NOT_FOUND, "预览已过期，请重新上传文件");
        }

        for (InterviewImportLine line : payload.lines()) {
            InterviewQuestion question = new InterviewQuestion();
            question.setSubjectId(line.subjectId());
            question.setContent(line.content());
            question.setReferenceAnswer(line.referenceAnswer());
            question.setTopic(line.topic());
            question.setDifficulty(line.difficulty());
            question.setTags(line.tags());
            question.setSourceType(3);
            question.setSourceDocName(payload.fileName());
            question.setSourceSeq(line.seq());
            question.setStatus(InterviewQuestionService.STATUS_PUBLISHED);
            interviewQuestionMapper.insert(question);
        }

        // 1 条汇总操作日志（文件名 + 成功条数）
        eventPublisher.publishEvent(new OperationLogEvent(
                user.getId(), user.getAccount(), "新增", "面试题",
                "批量导入「" + payload.fileName() + "」：" + payload.lines().size() + " 道面试题",
                IpContext.get()));
        return new InterviewImportConfirmResponse(payload.lines().size());
    }

    /** 导入模板（A-I15）：6 列表头 + 1 行示例 */
    public byte[] buildTemplate() {
        try {
            return ExcelUtil.buildWorkbook("面试题导入",
                    List.of(COL_SUBJECT, COL_CONTENT, COL_DIFFICULTY, COL_TOPIC, COL_TAGS, COL_ANSWER),
                    List.of(List.of("AI应用与智能体开发", "ollama是什么，有什么作用？", "中等",
                            "大模型与本地部署", "Ollama,本地部署",
                            "Ollama 是一个轻量级的本地大模型部署工具，支持在本地或服务器上部署大模型。")));
        } catch (IOException e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }
    }

    // ---------- 内部工具 ----------

    /** 表头别名归一（列顺序可变、按表头名识别）：方向→所属学科、题目→题干、知识点→主题 */
    private Map<String, String> resolveColumns(List<String> headers) {
        Map<String, String> aliasToCanonical = new LinkedHashMap<>();
        for (String header : headers) {
            String canonical = switch (header) {
                case "所属学科", "方向" -> COL_SUBJECT;
                case "题干", "题目" -> COL_CONTENT;
                case "难度" -> COL_DIFFICULTY;
                case "主题", "知识点" -> COL_TOPIC;
                case "标签" -> COL_TAGS;
                case "参考答案", "答案" -> COL_ANSWER;
                default -> null;
            };
            if (canonical != null && !aliasToCanonical.containsKey(canonical)) {
                aliasToCanonical.put(canonical, header);
            }
        }
        return aliasToCanonical;
    }

    private static String text(ExcelUtil.RowData row, Map<String, String> columns, String canonical) {
        String header = columns.get(canonical);
        if (header == null) {
            return "";
        }
        String value = row.cells().get(header);
        return value == null ? "" : value.trim();
    }

    /** 难度解析：简单/中等/困难（含 易/中/难）或 1/2/3 */
    private static Integer parseDifficulty(String text) {
        return switch (text) {
            case "简单", "易", "1" -> 1;
            case "中等", "中", "2" -> 2;
            case "困难", "难", "3" -> 3;
            default -> null;
        };
    }

    private Map<Long, SubjectDictItem> subjectMap() {
        Map<Long, SubjectDictItem> map = new HashMap<>();
        for (SubjectDictItem item : subjectService.listDict()) {
            map.put(item.id(), item);
        }
        return map;
    }

    private static String previewKey(Long adminId, String token) {
        return RedisKeys.IMPORT_PREVIEW + "interview:" + adminId + ":" + token;
    }
}
