package com.yunshu.zhixue.modules.course.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.util.ExcelUtil;
import com.yunshu.zhixue.modules.course.dto.CourseImportConfirmResponse;
import com.yunshu.zhixue.modules.course.dto.CourseImportLine;
import com.yunshu.zhixue.modules.course.dto.CourseImportPreviewResponse;
import com.yunshu.zhixue.modules.course.entity.Course;
import com.yunshu.zhixue.modules.course.entity.CourseSubject;
import com.yunshu.zhixue.modules.course.mapper.CourseMapper;
import com.yunshu.zhixue.modules.course.mapper.CourseSubjectMapper;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 课程批量导入（04 §5.4 A-C06~A-C08，两段式）。
 *
 * <p>导入语义（阶段 8 确认）：Excel 为权威数据源，为空的可选列按空值写入（学科列空 → 「其他学科」）；
 * 「所属学科」一格可写多个学科（逗号/顿号分隔），第一个为主学科，其余为关联学科；
 * 匹配键：有 BV号取 bvid（含逻辑删除行，命中即覆盖并复活），无 BV号取「name + source」（仅未删除行）；
 * 同文件内 BV号重复 → 后行覆盖前行、仅入库一条（计数按顺序模拟：前行「新增」、后行「覆盖更新」）；
 * 被路线引用的课程允许覆盖，route_course 与学员完成记录不动。
 * 校验口径（与题库/面试题库导入一致）：任一行无效 → 30005 整份拒绝、一行不写库；警告行照常写入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CourseImportService {

    /** 导入列（Excel 表头，兼容常见别名） */
    static final String COL_NAME = "课程名称";
    static final String COL_SUBJECT = "所属学科";
    static final String COL_SOURCE = "来源";
    static final String COL_DURATION = "时长（分钟）";
    static final String COL_BVID = "BV号";
    static final String COL_COVER = "封面";
    static final String COL_LINK = "播放链接";
    static final List<String> REQUIRED_COLUMNS = List.of(COL_NAME, COL_DURATION);
    static final int MAX_ROWS = 2000;
    static final int MAX_PREVIEW_ROWS = 200;

    private final CourseMapper courseMapper;
    private final CourseSubjectMapper courseSubjectMapper;
    private final SubjectService subjectService;
    private final StringRedisTemplate redisTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    /** 预览暂存（Redis，TTL 30min） */
    record PreviewPayload(String fileName, List<CourseImportLine> lines) {
    }

    /**
     * 两段式①（A-C06）：上传解析 → 逐行校验 → 预览 + token。
     *
     * <p>文件级失败：非 Excel → 10008；缺必需列 / 无数据行 / 超 2000 行 → 10000。
     * 任一行无效 → 30005 + fileErrors（{row, field, reason}），整份拒绝、一行不写库。
     */
    public CourseImportPreviewResponse preview(MultipartFile file) {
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

        List<SubjectDictItem> subjects = subjectService.listDict();
        List<ApiResponse.FileError> errors = new ArrayList<>();
        List<CourseImportPreviewResponse.Warning> warnings = new ArrayList<>();
        List<CourseImportLine> lines = new ArrayList<>();
        List<CourseImportPreviewResponse.Row> previewRows = new ArrayList<>();
        // 顺序模拟入库（同文件重复 → 后行覆盖前行），保证预览计数与确认一致
        Map<String, Boolean> seenKeys = new HashMap<>();
        int createCount = 0;
        int updateCount = 0;

        for (ExcelUtil.RowData row : sheet.rows()) {
            String name = text(row, columns, COL_NAME);
            String durationText = text(row, columns, COL_DURATION);
            String bvid = text(row, columns, COL_BVID);
            String sourceText = text(row, columns, COL_SOURCE);
            String coverUrl = text(row, columns, COL_COVER);
            String link = text(row, columns, COL_LINK);
            String subjectText = text(row, columns, COL_SUBJECT);

            if (name.isEmpty()) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_NAME, "课程名称不能为空"));
                continue;
            }
            if (name.length() > 100) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_NAME, "课程名称长度不能超过 100"));
                continue;
            }
            Integer duration;
            try {
                duration = Integer.parseInt(durationText);
                if (duration <= 0 || duration > 100000) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException e) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_DURATION, "时长须为 1~100000 的整数（分钟）"));
                continue;
            }
            if (bvid.length() > 20) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_BVID, "BV号长度不能超过 20"));
                continue;
            }
            if (coverUrl.length() > 500) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_COVER, "封面 URL 长度不能超过 500"));
                continue;
            }
            if (link.length() > 500) {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_LINK, "播放链接长度不能超过 500"));
                continue;
            }
            Integer source;
            if (sourceText.isEmpty() || "B站".equals(sourceText) || "bilibili".equalsIgnoreCase(sourceText)) {
                source = CourseService.SOURCE_BILIBILI;
            } else if ("其他".equals(sourceText)) {
                source = CourseService.SOURCE_OTHER;
            } else {
                errors.add(new ApiResponse.FileError(row.rowNumber(), COL_SOURCE, "来源仅支持「B站」或「其他」"));
                continue;
            }

            // 所属学科：一格多学科（,，、;；分隔），第一个为主学科；查不到的学科名 → 警告并忽略（兜底「其他学科」）
            Long primaryId = null;
            Set<Long> extraIds = new LinkedHashSet<>();
            for (String subjectName : splitMulti(subjectText)) {
                SubjectDictItem matched = subjects.stream()
                        .filter(s -> s.name().equals(subjectName)).findFirst().orElse(null);
                if (matched == null) {
                    warnings.add(new CourseImportPreviewResponse.Warning(
                            row.rowNumber(), "学科「" + subjectName + "」不存在，已按「其他学科」处理"));
                    continue;
                }
                if (primaryId == null) {
                    primaryId = matched.id();
                } else if (!matched.id().equals(primaryId)) {
                    extraIds.add(matched.id());
                }
            }

            String matchKey = bvid.isEmpty() ? "n:" + name + ":" + source : "b:" + bvid;
            String action;
            if (seenKeys.containsKey(matchKey)) {
                action = "覆盖更新";
                updateCount++;
            } else if (matchesExisting(bvid, name, source)) {
                action = "覆盖更新";
                updateCount++;
                seenKeys.put(matchKey, false);
            } else {
                action = "新增";
                createCount++;
                seenKeys.put(matchKey, true);
            }

            lines.add(new CourseImportLine(row.rowNumber(), name,
                    bvid.isEmpty() ? null : bvid, duration, source,
                    coverUrl.isEmpty() ? null : coverUrl,
                    link.isEmpty() ? null : link,
                    primaryId, List.copyOf(extraIds)));
            if (previewRows.size() < MAX_PREVIEW_ROWS) {
                List<String> subjectNames = new ArrayList<>();
                if (primaryId != null) {
                    subjectNames.add(nameOf(subjects, primaryId));
                }
                for (Long extraId : extraIds) {
                    subjectNames.add(nameOf(subjects, extraId));
                }
                previewRows.add(new CourseImportPreviewResponse.Row(
                        row.rowNumber(), name, bvid, duration,
                        source == CourseService.SOURCE_BILIBILI ? "B站" : "其他",
                        subjectNames, action));
            }
        }

        if (!errors.isEmpty()) {
            throw BizException.fileErrors(errors);
        }

        String routeHint = buildRouteReferenceHint(lines);

        String token = UUID.randomUUID().toString().replace("-", "");
        LoginUser user = CurrentUser.require();
        try {
            String json = objectMapper.writeValueAsString(new PreviewPayload(originalName, lines));
            redisTemplate.opsForValue().set(
                    previewKey(user.getId(), token), json, Duration.ofMinutes(30));
        } catch (Exception e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }

        return new CourseImportPreviewResponse(
                originalName, file.getSize(), lines.size(),
                createCount, updateCount,
                warnings.size(), routeHint,
                previewRows,
                warnings.size() > MAX_PREVIEW_ROWS ? warnings.subList(0, MAX_PREVIEW_ROWS) : warnings,
                token);
    }

    /**
     * 两段式②（A-C07）：消费 token 单事务入库（同步，不建任务表）。
     * 每行写 sort_order = 当前批次基数 + 数据行序号（新增与覆盖更新均按 Excel 行序重排）；
     * 写入后记 1 条汇总操作日志（文件名 + 新增/更新计数）。
     */
    @Transactional
    public CourseImportConfirmResponse confirm(String previewToken) {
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

        Integer maxSort = courseMapper.maxImportSortOrder();
        int base = maxSort == null ? 0 : maxSort;
        int createCount = 0;
        int updateCount = 0;
        int seq = 0;
        // 同文件重复 key 只入库一次（后行覆盖前行），计数与预览一致
        Map<String, Long> written = new HashMap<>();
        for (CourseImportLine line : payload.lines()) {
            seq++;
            String matchKey = line.bvid() != null ? "b:" + line.bvid() : "n:" + line.name() + ":" + line.source();
            Long targetId = written.get(matchKey);
            if (targetId == null) {
                targetId = matchExisting(line);
            }
            Course course = targetId == null ? null : loadAny(targetId, line.bvid());
            if (course == null) {
                course = new Course();
                createCount++;
            } else {
                updateCount++;
            }
            course.setName(line.name());
            course.setBvid(line.bvid());
            course.setCoverUrl(line.coverUrl());
            course.setDurationMinutes(line.durationMinutes());
            course.setSource(line.source());
            course.setLink(line.link());
            course.setSubjectId(line.subjectId());
            course.setSortOrder(base + seq);
            // 置空让自动填充/ON UPDATE 刷新 updated_at（selectById 载入的旧值会被 updateById 原样写回）
            course.setUpdatedAt(null);
            if (course.getId() == null) {
                courseMapper.insert(course);
            } else {
                if (course.getDeleteFlag() != null && course.getDeleteFlag() == 1) {
                    courseMapper.reviveById(course.getId());
                }
                courseMapper.updateById(course);
            }
            written.put(matchKey, course.getId());
            syncExtraSubjects(course.getId(), new LinkedHashSet<>(line.extraSubjectIds()));
        }

        // 1 条汇总操作日志（文件名 + 新增/更新计数）
        eventPublisher.publishEvent(new OperationLogEvent(
                user.getId(), user.getAccount(), "新增", "课程",
                "批量导入「" + payload.fileName() + "」：新增 " + createCount + " 门、更新 " + updateCount + " 门",
                IpContext.get()));
        return new CourseImportConfirmResponse(createCount, updateCount, createCount + updateCount);
    }

    /** 导入模板（A-C08）：7 列表头 + 1 行示例（与需求 4.3.2 批量导入格式一致） */
    public byte[] buildTemplate() {
        try {
            return ExcelUtil.buildWorkbook("课程导入", List.of(
                    COL_NAME, COL_SUBJECT, COL_SOURCE, COL_DURATION, COL_BVID, COL_COVER, COL_LINK),
                    List.of(List.of(
                            "示例：AI应用开发实战", "AI应用与智能体开发", "B站", "200",
                            "BV1xx411c7mD", "https://i0.hdslb.com/bfs/archive/xxxx.jpg",
                            "https://www.bilibili.com/video/BV1xx411c7mD")));
        } catch (IOException e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }
    }

    // ---------- 内部工具 ----------

    /** 表头别名归一：期望列名 ← 别名（列顺序可变，按表头名识别） */
    private Map<String, String> resolveColumns(List<String> headers) {
        Map<String, String> aliasToCanonical = new HashMap<>();
        for (String header : headers) {
            String canonical = switch (header) {
                case "课程名称", "课程标题", "标题" -> COL_NAME;
                case "所属学科", "学科" -> COL_SUBJECT;
                case "来源", "课程来源" -> COL_SOURCE;
                case "时长（分钟）", "时长(分钟)", "时长" -> COL_DURATION;
                case "BV号", "BVID", "bvid", "BV" -> COL_BVID;
                case "封面", "封面URL", "封面图片", "封面链接" -> COL_COVER;
                case "播放链接", "课程链接", "链接" -> COL_LINK;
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

    /** 多值单元格拆分：中英文逗号、顿号、分号 */
    private static List<String> splitMulti(String text) {
        List<String> parts = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return parts;
        }
        for (String part : text.split("[,，、;；]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
        return parts;
    }

    /** 该行是否命中库中已有课程（bvid 含逻辑删除行；name+source 仅未删除行） */
    private boolean matchesExisting(String bvid, String name, Integer source) {
        return matchExisting(new CourseImportLine(0, name,
                bvid.isEmpty() ? null : bvid, 0, source, null, null, null, List.of())) != null;
    }

    private Long matchExisting(CourseImportLine line) {
        if (line.bvid() != null) {
            Course course = courseMapper.selectAnyByBvid(line.bvid());
            return course == null ? null : course.getId();
        }
        List<Course> candidates = courseMapper.selectLiveByNames(List.of(line.name())).stream()
                .filter(c -> line.source().equals(c.getSource()))
                .toList();
        return candidates.isEmpty() ? null : candidates.get(0).getId();
    }

    /** 加载待覆盖课程（含逻辑删除行，复活场景需感知） */
    private Course loadAny(Long id, String bvid) {
        Course course = courseMapper.selectById(id);
        if (course == null && bvid != null) {
            course = courseMapper.selectAnyByBvid(bvid);
        }
        return course;
    }

    /** 路线引用提示：如「其中 N 门课程已被 M 条学习路线引用」（不改变覆盖行为，P13-02） */
    private String buildRouteReferenceHint(List<CourseImportLine> lines) {
        List<Long> ids = new ArrayList<>();
        for (CourseImportLine line : lines) {
            Long id = matchExisting(line);
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return null;
        }
        List<CourseMapper.CourseRouteRef> refs = courseMapper.selectRouteRefsByCourseIds(ids);
        if (refs.isEmpty()) {
            return null;
        }
        Set<Long> courseIds = new HashSet<>();
        Set<Long> routeIds = new HashSet<>();
        for (CourseMapper.CourseRouteRef ref : refs) {
            courseIds.add(ref.courseId());
            routeIds.add(ref.routeId());
        }
        return "其中 " + courseIds.size() + " 门课程已被 " + routeIds.size()
                + " 条学习路线引用（覆盖更新不影响路线与完成记录）";
    }

    private static String nameOf(List<SubjectDictItem> subjects, Long id) {
        return subjects.stream().filter(s -> s.id().equals(id)).map(SubjectDictItem::name)
                .findFirst().orElse("其他学科");
    }

    /** course_subject 差量对齐（同 CourseService：命中行复活/多余行逻辑删除/缺的插入） */
    private void syncExtraSubjects(Long courseId, Set<Long> desiredIds) {
        Set<Long> matched = new HashSet<>();
        for (CourseSubject existing : courseSubjectMapper.selectAnyByCourseId(courseId)) {
            if (desiredIds.contains(existing.getSubjectId())) {
                matched.add(existing.getSubjectId());
                if (existing.getDeleteFlag() != null && existing.getDeleteFlag() == 1) {
                    courseSubjectMapper.reviveById(existing.getId());
                }
            } else if (existing.getDeleteFlag() == null || existing.getDeleteFlag() == 0) {
                courseSubjectMapper.deleteById(existing.getId());
            }
        }
        for (Long subjectId : desiredIds) {
            if (!matched.contains(subjectId)) {
                CourseSubject link = new CourseSubject();
                link.setCourseId(courseId);
                link.setSubjectId(subjectId);
                courseSubjectMapper.insert(link);
            }
        }
    }

    private static String previewKey(Long adminId, String token) {
        return RedisKeys.IMPORT_PREVIEW + "course:" + adminId + ":" + token;
    }
}
