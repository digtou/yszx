package com.yunshu.zhixue.modules.question.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.util.ExcelUtil;
import com.yunshu.zhixue.modules.question.dto.ImportConfirmResponse;
import com.yunshu.zhixue.modules.question.dto.ImportLine;
import com.yunshu.zhixue.modules.question.dto.ImportPreviewResponse;
import com.yunshu.zhixue.modules.question.entity.Question;
import com.yunshu.zhixue.modules.question.entity.QuestionOption;
import com.yunshu.zhixue.modules.question.mapper.QuestionMapper;
import com.yunshu.zhixue.modules.question.mapper.QuestionOptionMapper;
import com.yunshu.zhixue.modules.subject.dto.StageDictItem;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.StageService;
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
 * 题库批量导入/导出（04 §5.5 A-Q12~A-Q15，两段式）。
 *
 * <p>Excel 列（按表头名识别、列顺序可变；与用户确认的导入格式一致，无学科列）：
 * 题干、阶段、题型、难度、选项A~F、正确答案、解析、标签。
 * 阶段定位：先按阶段名全局唯一命中；重名时支持「学科名-阶段名」复合写法消歧；
 * 查不到或歧义 → 该行无效（不自动创建学科/阶段）。
 * 校验口径：任一行无效 → 30005 整份拒绝；警告行（判断/简答填了选项列）照常写入。
 * 确认入库：status=3 待审核，不查重；单选/多选按非空选项列顺序落 A~F。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionImportService {

    /** 导入列（Excel 表头，兼容常见别名） */
    static final String COL_CONTENT = "题干";
    static final String COL_STAGE = "阶段";
    static final String COL_TYPE = "题型";
    static final String COL_DIFFICULTY = "难度";
    static final String COL_ANSWER = "正确答案";
    static final String COL_ANALYSIS = "解析";
    static final String COL_TAGS = "标签";
    static final List<String> OPTION_HEADERS = List.of("选项A", "选项B", "选项C", "选项D", "选项E", "选项F");
    static final List<String> REQUIRED_COLUMNS = List.of(COL_CONTENT, COL_STAGE, COL_TYPE, COL_DIFFICULTY);
    static final int MAX_ROWS = 500;
    static final int MAX_PREVIEW_ROWS = 200;
    static final int MAX_EXPORT_ROWS = 10000;
    /** 标签存储上限（question.tags VARCHAR(255)） */
    static final int MAX_TAGS_LENGTH = 255;

    private final QuestionMapper questionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final SubjectService subjectService;
    private final StageService stageService;
    private final StringRedisTemplate redisTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    /** 预览暂存（Redis，TTL 30min） */
    record PreviewPayload(String fileName, List<ImportLine> lines) {
    }

    /**
     * 两段式①（A-Q12）：上传解析 → 逐行校验 → 预览 + token。
     * 文件级失败：非 Excel → 10008；缺必需列 / 无数据行 / 超 500 行 → 10000。
     * 任一行无效 → 30005 + fileErrors，整份拒绝、一行不写库。
     */
    public ImportPreviewResponse preview(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.of(ErrorCode.FILE_INVALID, "请上传 Excel 文件");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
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
        if (sheet.rows().size() > MAX_ROWS) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "单次导入不能超过 " + MAX_ROWS + " 行");
        }

        List<StageDictItem> stages = stageService.listDict();
        Map<Long, String> subjectNames = subjectNames();
        List<ApiResponse.FileError> errors = new ArrayList<>();
        List<ImportPreviewResponse.Warning> warnings = new ArrayList<>();
        List<ImportLine> lines = new ArrayList<>();
        List<ImportPreviewResponse.Row> previewRows = new ArrayList<>();

        for (ExcelUtil.RowData row : sheet.rows()) {
            String content = text(row, columns, COL_CONTENT);
            String stageText = text(row, columns, COL_STAGE);
            String typeText = text(row, columns, COL_TYPE);
            String difficultyText = text(row, columns, COL_DIFFICULTY);
            String answerText = text(row, columns, COL_ANSWER);
            String analysis = text(row, columns, COL_ANALYSIS);
            String tagsText = text(row, columns, COL_TAGS);

            if (content.isEmpty()) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_CONTENT, "题干不能为空"));
                continue;
            }
            StageDictItem stage = resolveStage(stageText, stages);
            if (stage == null) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_STAGE,
                        "阶段「" + stageText + "」不存在或有歧义（可使用「学科名-阶段名」格式消歧）"));
                continue;
            }
            Integer type = parseType(typeText);
            if (type == null) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_TYPE,
                        "题型仅支持 单选/多选/判断/简答"));
                continue;
            }
            Integer difficulty = parseDifficulty(difficultyText);
            if (difficulty == null) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_DIFFICULTY,
                        "难度仅支持 简单/中等/困难（或 1/2/3）"));
                continue;
            }

            // 选项列：单选/多选必填 2~6 项；判断/简答填了则警告并忽略
            List<String> optionTexts = new ArrayList<>();
            for (String optionHeader : OPTION_HEADERS) {
                String value = text(row, columns, optionHeader);
                if (!value.isEmpty()) {
                    optionTexts.add(value);
                }
            }
            List<ImportLine.OptionItem> options = new ArrayList<>();
            String answer = null;
            if (type == QuestionService.TYPE_SINGLE || type == QuestionService.TYPE_MULTI) {
                if (optionTexts.size() < 2 || optionTexts.size() > 6) {
                    errors.add(new ApiResponse.FileError(row.rowNumber(), "选项",
                            "单选/多选题须填写 2~6 个非空选项"));
                    continue;
                }
                // 正确答案：字母命中已填选项列；分隔符容错、大小写不敏感、去重按 A~F
                List<Integer> correctIndexes = parseAnswerLetters(answerText, optionTexts.size(), row.rowNumber(), errors);
                if (correctIndexes == null) {
                    continue;
                }
                if (type == QuestionService.TYPE_SINGLE && correctIndexes.size() != 1) {
                    errors.add(new ApiResponse.FileError(row.rowNumber(), COL_ANSWER,
                            "单选题正确答案须恰为 1 个选项字母"));
                    continue;
                }
                if (type == QuestionService.TYPE_MULTI && correctIndexes.isEmpty()) {
                    errors.add(new ApiResponse.FileError(row.rowNumber(), COL_ANSWER,
                            "多选题正确答案至少 1 个选项字母"));
                    continue;
                }
                for (int i = 0; i < optionTexts.size(); i++) {
                    options.add(new ImportLine.OptionItem(optionTexts.get(i), correctIndexes.contains(i)));
                }
            } else {
                if (!optionTexts.isEmpty()) {
                    warnings.add(new ImportPreviewResponse.Warning(
                            row.rowNumber(), "判断/简答题不使用选项列，已忽略填写的选项"));
                }
                if (type == QuestionService.TYPE_JUDGE) {
                    String normalized = parseJudgeAnswer(answerText);
                    if (normalized == null) {
                        errors.add(new ApiResponse.FileError(row.rowNumber(), COL_ANSWER,
                                "判断题正确答案仅支持 正确/错误（对/错、是/否、√/×、T/F）"));
                        continue;
                    }
                    answer = normalized;
                } else {
                    // 简答：参考答案原文（保留换行、可留空）
                    answer = answerText.isEmpty() ? null : answerText;
                }
            }

            String tags = QuestionService.normalizeTags(tagsText);
            if (tags != null && tags.length() > MAX_TAGS_LENGTH) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_TAGS,
                        "标签拼接后长度不能超过 " + MAX_TAGS_LENGTH));
                continue;
            }

            lines.add(new ImportLine(row.rowNumber(), stage.id(), type, difficulty,
                    content, options, answer, analysis.isEmpty() ? null : analysis, tags));
            if (previewRows.size() < MAX_PREVIEW_ROWS) {
                previewRows.add(new ImportPreviewResponse.Row(
                        row.rowNumber(), content,
                        typeLabel(type), difficultyLabel(difficulty),
                        stage.name(), subjectNames.getOrDefault(stage.subjectId(), ""),
                        options.size(),
                        answerSummary(type, options, answer)));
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

        return new ImportPreviewResponse(
                originalName, file.getSize(), lines.size(),
                warnings.size(), previewRows,
                warnings.size() > MAX_PREVIEW_ROWS ? warnings.subList(0, MAX_PREVIEW_ROWS) : warnings,
                token);
    }

    /**
     * 两段式②（A-Q13）：消费 token 单事务入库（不查重，status=3 待审核）。
     * 写入后记 1 条汇总操作日志（文件名 + 成功条数）。
     */
    @Transactional
    public ImportConfirmResponse confirm(String previewToken) {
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

        List<String> keys = List.of("A", "B", "C", "D", "E", "F");
        for (ImportLine line : payload.lines()) {
            Question question = new Question();
            question.setStageId(line.stageId());
            question.setType(line.type());
            question.setDifficulty(line.difficulty());
            question.setContent(line.content());
            question.setAnswer(line.answer());
            question.setAnalysis(line.analysis());
            question.setTags(line.tags());
            question.setStatus(QuestionService.STATUS_PENDING);
            questionMapper.insert(question);
            for (int i = 0; i < line.options().size(); i++) {
                QuestionOption option = new QuestionOption();
                option.setQuestionId(question.getId());
                option.setOptionKey(keys.get(i));
                option.setOptionText(line.options().get(i).text());
                option.setIsCorrect(line.options().get(i).correct() ? 1 : 0);
                option.setSortOrder(i + 1);
                questionOptionMapper.insert(option);
            }
        }

        // 1 条汇总操作日志（文件名 + 成功条数）
        eventPublisher.publishEvent(new OperationLogEvent(
                user.getId(), user.getAccount(), "新增", "题目",
                "批量导入「" + payload.fileName() + "」：" + payload.lines().size() + " 道题目",
                IpContext.get()));
        return new ImportConfirmResponse(payload.lines().size());
    }

    /** 导入模板（A-Q14）：13 列表头 + 单选/多选/判断/简答各 1 行示例 */
    public byte[] buildTemplate() {
        try {
            List<String> headers = new ArrayList<>(List.of(
                    COL_CONTENT, COL_STAGE, COL_TYPE, COL_DIFFICULTY));
            headers.addAll(OPTION_HEADERS);
            headers.addAll(List.of(COL_ANSWER, COL_ANALYSIS, COL_TAGS));
            return ExcelUtil.buildWorkbook("题库导入", headers, List.of(
                    List.of("下列哪种类型不是作为Collection类型的集合（）", "基础阶段", "单选", "简单",
                            "List", "Set", "Map", "Queue", "", "", "C",
                            "Map接口是Java集合框架中与Collection接口并列的顶级接口", "JavaSE基础"),
                    List.of("下列说法正确的有（）", "基础阶段", "多选", "简单",
                            "选项一", "选项二", "选项三", "选项四", "", "", "A,B",
                            "多选示例", "JavaSE基础"),
                    List.of("Java是静态类型语言。", "基础阶段", "判断", "简单",
                            "", "", "", "", "", "", "正确",
                            "判断题示例", "JavaSE基础"),
                    List.of("请简述方法的概念和优势。", "基础阶段", "简答题", "中等",
                            "", "", "", "", "", "", "参考答案原文（可留空）",
                            "简答题示例", "JavaSE基础")));
        } catch (IOException e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }
    }

    /**
     * 导出（A-Q15）：按筛选同步生成 .xlsx（列结构与导入一致、可回灌）。
     * 单选/多选选项从「选项A」起连续压缩；正确答案按压缩后列位置重算。
     */
    public byte[] export(String keyword, Long subjectId, Long stageId,
                         Integer type, Integer difficulty, Integer status) {
        // 复用列表筛选口径取全量（上限 1 万行）
        List<Question> questions = questionMapper.selectList(
                buildFilter(keyword, subjectId, stageId, type, difficulty, status));
        if (questions.size() > MAX_EXPORT_ROWS) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "单次导出不能超过 " + MAX_EXPORT_ROWS + " 行，请缩小筛选范围");
        }
        Map<Long, StageDictItem> stages = new HashMap<>();
        for (StageDictItem item : stageService.listDict()) {
            stages.put(item.id(), item);
        }
        Map<Long, String> subjectNames = subjectNames();
        // 阶段名歧义时用「学科名-阶段名」写入，保证导出文件可回灌
        Map<String, Integer> stageNameCount = new HashMap<>();
        for (StageDictItem item : stageService.listDict()) {
            stageNameCount.merge(item.name(), 1, Integer::sum);
        }
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();
        if (!questions.isEmpty()) {
            for (QuestionOption option : questionOptionMapper.selectAnyByQuestionIds(
                    questions.stream().map(Question::getId).toList())) {
                if (option.getDeleteFlag() != null && option.getDeleteFlag() == 1) {
                    continue;
                }
                optionsByQuestion.computeIfAbsent(option.getQuestionId(), k -> new ArrayList<>()).add(option);
            }
        }

        List<List<String>> rows = new ArrayList<>();
        for (Question question : questions) {
            List<String> row = new ArrayList<>();
            row.add(question.getContent());
            StageDictItem stage = stages.get(question.getStageId());
            String stageText = "";
            if (stage != null) {
                stageText = stageNameCount.getOrDefault(stage.name(), 0) > 1
                        ? subjectNames.getOrDefault(stage.subjectId(), "") + "-" + stage.name()
                        : stage.name();
            }
            row.add(stageText);
            row.add(typeLabel(question.getType()));
            row.add(difficultyLabel(question.getDifficulty()));

            List<QuestionOption> options = optionsByQuestion
                    .getOrDefault(question.getId(), List.of()).stream()
                    .sorted((a, b) -> Integer.compare(
                            a.getSortOrder() == null ? 0 : a.getSortOrder(),
                            b.getSortOrder() == null ? 0 : b.getSortOrder()))
                    .toList();
            List<String> correctLetters = new ArrayList<>();
            String[] letters = {"A", "B", "C", "D", "E", "F"};
            for (int i = 0; i < 6; i++) {
                if (i < options.size()) {
                    row.add(options.get(i).getOptionText());
                    if (options.get(i).getIsCorrect() != null && options.get(i).getIsCorrect() == 1) {
                        correctLetters.add(letters[i]);
                    }
                } else {
                    row.add("");
                }
            }
            // 单选/多选写压缩后字母；判断写「正确/错误」；简答写参考答案原文
            row.add(question.getType() == QuestionService.TYPE_SINGLE
                    || question.getType() == QuestionService.TYPE_MULTI
                    ? String.join(",", correctLetters)
                    : (question.getAnswer() == null ? "" : question.getAnswer()));
            row.add(question.getAnalysis() == null ? "" : question.getAnalysis());
            row.add(question.getTags() == null ? "" : question.getTags());
            rows.add(row);
        }

        List<String> headers = new ArrayList<>(List.of(
                COL_CONTENT, COL_STAGE, COL_TYPE, COL_DIFFICULTY));
        headers.addAll(OPTION_HEADERS);
        headers.addAll(List.of(COL_ANSWER, COL_ANALYSIS, COL_TAGS));
        try {
            return ExcelUtil.buildWorkbook("题库导出", headers, rows);
        } catch (IOException e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }
    }

    // ---------- 内部工具 ----------

    /** 列表/导出共用筛选（A-Q02/A-Q15） */
    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Question> buildFilter(
            String keyword, Long subjectId, Long stageId, Integer type, Integer difficulty, Integer status) {
        var wrapper = com.baomidou.mybatisplus.core.toolkit.Wrappers.<Question>lambdaQuery();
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
            List<Long> stageIds = stageService.listDict().stream()
                    .filter(s -> s.subjectId().equals(subjectId)).map(StageDictItem::id).toList();
            if (stageIds.isEmpty()) {
                wrapper.eq(Question::getId, -1L);
            } else {
                wrapper.in(Question::getStageId, stageIds);
            }
        }
        wrapper.orderByDesc(Question::getId);
        return wrapper;
    }

    /**
     * 阶段定位（三级递进，不自动创建阶段）：
     * ① 阶段名全局精确唯一命中（未删除）；
     * ② 「学科名-阶段名」复合写法消歧（重名阶段场景）；
     * ③ 标点宽容命中——全角/半角冒号、连字符、括号、空格等差异忽略后唯一命中
     * （用户文件常见「AI工程化-基础与项目实战」而库中为「AI工程化:基础与项目实战」）。
     * 仍不唯一 → null（该行无效）。
     */
    private StageDictItem resolveStage(String stageText, List<StageDictItem> stages) {
        if (stageText.isEmpty()) {
            return null;
        }
        List<StageDictItem> exact = stages.stream()
                .filter(s -> s.name().equals(stageText)).toList();
        if (exact.size() == 1) {
            return exact.get(0);
        }
        // 复合写法「学科名-阶段名」：从最后一个 - 拆分（学科名可能含 -）
        int split = stageText.lastIndexOf('-');
        if (split > 0) {
            String subjectPart = stageText.substring(0, split);
            String stagePart = stageText.substring(split + 1);
            Map<Long, String> subjectNames = subjectNames();
            List<StageDictItem> byComposite = stages.stream()
                    .filter(s -> stagePart.equals(s.name())
                            && subjectPart.equals(subjectNames.get(s.subjectId())))
                    .toList();
            if (byComposite.size() == 1) {
                return byComposite.get(0);
            }
        }
        // 标点宽容命中（唯一才采纳，避免误配）
        String key = normalizeNameKey(stageText);
        List<StageDictItem> fuzzy = stages.stream()
                .filter(s -> normalizeNameKey(s.name()).equals(key)).toList();
        return fuzzy.size() == 1 ? fuzzy.get(0) : null;
    }

    /** 名称比对键：忽略标点/空白差异（全角半角冒号、连字符、括号、空格等） */
    private static String normalizeNameKey(String text) {
        return text.replaceAll("[\\p{Punct}\\s:：()（）\\-—－_·、，。；]", "");
    }

    /** 表头别名归一（列顺序可变、按表头名识别） */
    private Map<String, String> resolveColumns(List<String> headers) {
        Map<String, String> aliasToCanonical = new LinkedHashMap<>();
        for (String header : headers) {
            String canonical = switch (header) {
                case "题干", "题目" -> COL_CONTENT;
                case "阶段" -> COL_STAGE;
                case "题型", "类型" -> COL_TYPE;
                case "难度" -> COL_DIFFICULTY;
                case "正确答案", "答案" -> COL_ANSWER;
                case "解析" -> COL_ANALYSIS;
                case "标签" -> COL_TAGS;
                default -> OPTION_HEADERS.contains(header) ? header : null;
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

    /** 题型解析：单选/多选/判断/简答（容错「题」后缀） */
    private static Integer parseType(String text) {
        return switch (text) {
            case "单选", "单选题" -> QuestionService.TYPE_SINGLE;
            case "多选", "多选题" -> QuestionService.TYPE_MULTI;
            case "判断", "判断题" -> QuestionService.TYPE_JUDGE;
            case "简答", "简答题" -> QuestionService.TYPE_SHORT;
            default -> null;
        };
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

    /**
     * 正确答案字母解析：分隔符容错（,，、 空格与无分隔连写如 ABC）、大小写不敏感、
     * 去重后按 A~F 顺序；字母须命中本行已填选项列。
     */
    private static List<Integer> parseAnswerLetters(String text, int optionCount,
                                                    int rowNumber, List<ApiResponse.FileError> errors) {
        if (text.isEmpty()) {
            errors.add(new ApiResponse.FileError(rowNumber, COL_ANSWER, "正确答案不能为空"));
            return null;
        }
        String normalized = text.toUpperCase().replaceAll("[,，、;；\\s]", "");
        if (!normalized.matches("[A-F]+")) {
            errors.add(new ApiResponse.FileError(rowNumber, COL_ANSWER,
                    "正确答案须为选项字母（如 C 或 A,B）"));
            return null;
        }
        // 去重后按 A~F 顺序
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < optionCount; i++) {
            char letter = (char) ('A' + i);
            if (normalized.indexOf(letter) >= 0) {
                indexes.add(i);
            }
        }
        for (int i = 0; i < normalized.length(); i++) {
            if (normalized.charAt(i) - 'A' >= optionCount) {
                errors.add(new ApiResponse.FileError(rowNumber, COL_ANSWER,
                        "正确答案字母超出已填选项范围"));
                return null;
            }
        }
        return indexes;
    }

    /** 判断题答案归一：正确/错误、对/错、是/否、√/×、T/F */
    private static String parseJudgeAnswer(String text) {
        return switch (text) {
            case "正确", "对", "是", "√", "T", "t", "true", "TRUE", "True" -> "正确";
            case "错误", "错", "否", "×", "F", "f", "false", "FALSE", "False" -> "错误";
            default -> null;
        };
    }

    private static String typeLabel(Integer type) {
        return switch (type == null ? 0 : type) {
            case QuestionService.TYPE_SINGLE -> "单选";
            case QuestionService.TYPE_MULTI -> "多选";
            case QuestionService.TYPE_JUDGE -> "判断";
            case QuestionService.TYPE_SHORT -> "简答题";
            default -> "";
        };
    }

    /** 预览答案摘要：单选/多选显示正确选项字母（如 C / A,B）；判断/简答显示答案文本 */
    private static String answerSummary(Integer type, List<ImportLine.OptionItem> options, String answer) {
        if (type == QuestionService.TYPE_SINGLE || type == QuestionService.TYPE_MULTI) {
            StringBuilder letters = new StringBuilder();
            String[] keys = {"A", "B", "C", "D", "E", "F"};
            for (int i = 0; i < options.size(); i++) {
                if (options.get(i).correct()) {
                    if (letters.length() > 0) {
                        letters.append(',');
                    }
                    letters.append(keys[i]);
                }
            }
            return letters.toString();
        }
        return answer == null ? "" : (answer.length() > 30 ? answer.substring(0, 30) + "…" : answer);
    }

    private static String difficultyLabel(Integer difficulty) {
        return switch (difficulty == null ? 0 : difficulty) {
            case 1 -> "简单";
            case 2 -> "中等";
            case 3 -> "困难";
            default -> "";
        };
    }

    private Map<Long, String> subjectNames() {
        Map<Long, String> map = new HashMap<>();
        for (SubjectDictItem item : subjectService.listDict()) {
            map.put(item.id(), item.name());
        }
        return map;
    }

    private static String previewKey(Long adminId, String token) {
        return RedisKeys.IMPORT_PREVIEW + "question:" + adminId + ":" + token;
    }
}
