package com.yunshu.zhixue.modules.student.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.ExcelUtil;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.stats.dto.InterviewRecordRow;
import com.yunshu.zhixue.modules.stats.dto.StudentStats;
import com.yunshu.zhixue.modules.stats.service.StudentStatsService;
import com.yunshu.zhixue.modules.student.dto.BatchIdsRequest;
import com.yunshu.zhixue.modules.student.dto.BatchStatusRequest;
import com.yunshu.zhixue.modules.student.dto.ProfileUpdateRequest;
import com.yunshu.zhixue.modules.student.dto.PortalProfileResponse;
import com.yunshu.zhixue.modules.student.dto.StudentDetailResponse;
import com.yunshu.zhixue.modules.student.dto.StudentRow;
import com.yunshu.zhixue.modules.student.entity.Student;
import com.yunshu.zhixue.modules.student.mapper.StudentMapper;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 学员管理服务（04 §5.8 A-U01~A-U08；§4.8 P-M01/P-M02 个人中心）。
 *
 * <p>管理端为只读管理（列表/详情/启禁用/删除/导出）；学员端个人中心经本服务
 * 读取与修改本人资料。学习统计经 stats 模块聚合（02 §3.2 不跨模块直连 Mapper）；
 * 删除为逻辑删除，其练习/面试明细数据保留（03 §6）。
 */
@Service
@RequiredArgsConstructor
public class StudentService {

    private static final DateTimeFormatter EXPORT_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final StudentMapper studentMapper;
    private final StudentStatsService studentStatsService;
    private final SubjectService subjectService;

    /** 学员列表（A-U01）：昵称/手机号模糊 + 状态筛选，created_at DESC, id DESC */
    public PageResult<StudentRow> list(String keyword, Integer status, Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        LambdaQueryWrapper<Student> wrapper = buildFilter(keyword, status);
        wrapper.orderByDesc(Student::getCreatedAt).orderByDesc(Student::getId);

        Page<Student> result = studentMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }
        Map<Long, StudentStats> stats = studentStatsService.batchStats(
                result.getRecords().stream().map(Student::getId).toList());
        List<StudentRow> rows = result.getRecords().stream()
                .map(s -> {
                    StudentStats stat = stats.getOrDefault(s.getId(), StudentStats.zero(s.getId()));
                    return new StudentRow(
                            s.getId(), s.getNickname(), s.getAvatar(), s.getMobile(),
                            TimeUtil.toDisplay(s.getCreatedAt()),
                            TimeUtil.toDisplay(s.getLastLoginAt()),
                            s.getStatus(),
                            stat.studyDays(), stat.practiceCount(), stat.interviewCount());
                })
                .toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /** 启用/禁用（A-U02）：只翻转 status，不主动失效既有令牌（注 3） */
    @Transactional
    public void updateStatus(Long id, Integer status) {
        requireStudent(id);
        studentMapper.update(null, Wrappers.<Student>lambdaUpdate()
                .eq(Student::getId, id)
                .set(Student::getStatus, status));
    }

    /** 批量启用/禁用（A-U03）：部分 id 不存在或已删除 → 10003 */
    @Transactional
    public void batchStatus(BatchStatusRequest request) {
        List<Long> ids = normalizeIds(request.ids());
        requireAllExist(ids);
        studentMapper.update(null, Wrappers.<Student>lambdaUpdate()
                .in(Student::getId, ids)
                .set(Student::getStatus, request.status()));
    }

    /** 删除学员（A-U04，逻辑删除；练习/面试明细保留） */
    @Transactional
    public void delete(Long id) {
        requireStudent(id);
        studentMapper.deleteById(id);
    }

    /** 批量删除（A-U05）：部分 id 不存在或已删除 → 10003 */
    @Transactional
    public void batchDelete(BatchIdsRequest request) {
        List<Long> ids = normalizeIds(request.ids());
        requireAllExist(ids);
        studentMapper.deleteByIds(ids);
    }

    /** 学员详情 + 学习统计（A-U06） */
    public StudentDetailResponse detail(Long id) {
        Student student = requireStudent(id);
        StudentStats stats = studentStatsService.stats(id);
        return new StudentDetailResponse(
                student.getId(), student.getNickname(), student.getAvatar(), student.getMobile(),
                student.getEmail(), student.getGender(),
                TimeUtil.toDisplay(student.getCreatedAt()),
                TimeUtil.toDisplay(student.getLastLoginAt()),
                student.getStatus(),
                stats.studyDays(), stats.courseCount(), stats.practiceCount(),
                stats.accuracyRate(), stats.interviewCount());
    }

    /** 该学员 AI 面试记录分页（A-U07，默认 5 条/页） */
    public PageResult<InterviewRecordRow> interviews(Long id, Long page, Long pageSize) {
        requireStudent(id);
        return studentStatsService.pageInterviewRecords(id, page, pageSize);
    }

    /**
     * 导出学员列表（A-U08）：复用 A-U01 筛选、不分页，列固定 10 列。
     * 手机号不脱敏；正确率输出形如 `86%`；最后登录为空输出空串；
     * 时间按 Asia/Shanghai 格式化 yyyy-MM-dd HH:mm:ss；无匹配行仍返回仅表头工作表。
     */
    public byte[] export(String keyword, Integer status) {
        LambdaQueryWrapper<Student> wrapper = buildFilter(keyword, status);
        wrapper.orderByDesc(Student::getCreatedAt).orderByDesc(Student::getId);
        Long count = studentMapper.selectCount(wrapper);
        if (count != null && count > AppConstants.EXPORT_MAX_ROWS) {
            throw BizException.of(ErrorCode.PARAM_INVALID,
                    "单次导出不能超过 " + AppConstants.EXPORT_MAX_ROWS + " 行，请缩小筛选范围");
        }
        List<Student> students = studentMapper.selectList(wrapper);
        Map<Long, StudentStats> stats = studentStatsService.batchStats(
                students.stream().map(Student::getId).toList());

        List<List<String>> rows = new ArrayList<>();
        for (Student student : students) {
            StudentStats stat = stats.getOrDefault(student.getId(), StudentStats.zero(student.getId()));
            List<String> row = new ArrayList<>();
            row.add(student.getNickname());
            row.add(student.getMobile());
            row.add(student.getEmail() == null ? "" : student.getEmail());
            row.add(formatExportTime(student.getCreatedAt()));
            row.add(formatExportTime(student.getLastLoginAt()));
            row.add(String.valueOf(stat.studyDays()));
            row.add(String.valueOf(stat.practiceCount()));
            row.add(stat.accuracyRate() + "%");
            row.add(String.valueOf(stat.interviewCount()));
            row.add(student.getStatus() != null && student.getStatus() == 1 ? "已启用" : "已禁用");
            rows.add(row);
        }
        try {
            return ExcelUtil.buildWorkbook("学员列表",
                    List.of("学员昵称", "手机号", "邮箱", "注册时间", "最后登录",
                            "学习天数", "刷题总数", "正确率", "面试次数", "状态"),
                    rows);
        } catch (IOException e) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR);
        }
    }

    // ---------- 个人中心（学员端 P-M01/P-M02） ----------

    /** 个人信息（P-M01）：手机号脱敏 + 学习统计（只计未删除明细，无数据记 0） */
    public PortalProfileResponse portalProfile(Long id) {
        Student student = requireStudent(id);
        StudentStats stats = studentStatsService.stats(id);
        long wrongCount = studentStatsService.wrongQuestionCount(id);
        return new PortalProfileResponse(
                student.getId(),
                student.getNickname(),
                maskMobile(student.getMobile()),
                student.getEmail(),
                student.getGender(),
                student.getPreferredSubjectId(),
                student.getAvatar(),
                student.getGuideFinished() != null && student.getGuideFinished() == 1,
                new PortalProfileResponse.Stats(
                        stats.practiceCount(), stats.interviewCount(), wrongCount),
                new PortalProfileResponse.Study(stats.studyDays(), stats.accuracyRate()));
    }

    /**
     * 修改资料（P-M02）：全量提交语义（与表单一致）——email/avatar/preferredSubjectId
     * 空即清空写 NULL，gender 缺省保留原值；邮箱应用层唯一预检 + 唯一键兜底（Q11）。
     * 返回修改后的最新个人信息。
     */
    @Transactional
    public PortalProfileResponse updatePortalProfile(Long id, ProfileUpdateRequest request) {
        requireStudent(id);

        String nickname = request.nickname().trim();
        if (nickname.isEmpty() || nickname.length() > 20) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "用户名长度须为 1~20 个字符");
        }

        String email = emptyToNull(request.email());
        if (email != null) {
            if (!EMAIL_PATTERN.matcher(email).matches()) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "邮箱格式不正确");
            }
            Long others = studentMapper.selectCount(Wrappers.<Student>lambdaQuery()
                    .eq(Student::getEmail, email)
                    .ne(Student::getId, id));
            if (others != null && others > 0) {
                throw BizException.of(ErrorCode.CONTACT_OCCUPIED, "该邮箱已被其他账号使用");
            }
        }

        String avatar = emptyToNull(request.avatar());
        if (avatar != null && !avatar.startsWith("/files/")) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "头像须为站内图片链接（/files/**）");
        }

        Long preferredSubjectId = request.preferredSubjectId();
        if (preferredSubjectId != null) {
            boolean exists = subjectService.listDict().stream()
                    .anyMatch(s -> java.util.Objects.equals(s.id(), preferredSubjectId));
            if (!exists) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "所属学科不存在");
            }
        }

        Integer gender = request.gender();
        if (gender != null && gender != 0 && gender != 1 && gender != 2) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "性别取值 0/1/2");
        }

        try {
            var update = Wrappers.<Student>lambdaUpdate()
                    .eq(Student::getId, id)
                    .set(Student::getNickname, nickname)
                    .set(Student::getEmail, email)
                    .set(Student::getAvatar, avatar)
                    .set(Student::getPreferredSubjectId, preferredSubjectId);
            if (gender != null) {
                update.set(Student::getGender, gender);
            }
            studentMapper.update(null, update);
        } catch (DataIntegrityViolationException e) {
            // uk_student_email 并发兜底（Q11）
            throw BizException.of(ErrorCode.CONTACT_OCCUPIED, "该邮箱已被其他账号使用");
        }
        return portalProfile(id);
    }

    /** 手机号脱敏：138****1234（P-M01，仅学员端展示口径） */
    private static String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return "";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    /** 空白串 → null（可清空字段的统一口径） */
    private static String emptyToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    // ---------- 内部工具 ----------

    /** 列表/导出共用筛选（A-U01/A-U08） */
    private LambdaQueryWrapper<Student> buildFilter(String keyword, Integer status) {
        LambdaQueryWrapper<Student> wrapper = Wrappers.<Student>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String like = keyword.trim();
            wrapper.and(w -> w.like(Student::getNickname, like).or().like(Student::getMobile, like));
        }
        if (status != null) {
            wrapper.eq(Student::getStatus, status);
        }
        return wrapper;
    }

    private Student requireStudent(Long id) {
        Student student = studentMapper.selectById(id);
        if (student == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学员不存在或已被删除");
        }
        return student;
    }

    /** id 列表归一：去重；每项必须 >0（04 A-U03/A-U05） */
    private List<Long> normalizeIds(List<Long> ids) {
        LinkedHashSet<Long> unique = new LinkedHashSet<>(ids);
        if (unique.stream().anyMatch(id -> id == null || id <= 0)) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "学员 id 必须为正整数");
        }
        return new ArrayList<>(unique);
    }

    /** 批量操作前校验：部分不存在或已删除 → 10003（注 4 口径） */
    private void requireAllExist(List<Long> ids) {
        Long exist = studentMapper.selectCount(Wrappers.<Student>lambdaQuery()
                .in(Student::getId, ids));
        if (exist == null || exist != ids.size()) {
            throw BizException.of(ErrorCode.NOT_FOUND, "部分学员不存在或已被删除");
        }
    }

    /** 导出时间格式化：UTC → Asia/Shanghai 展示值再格式化；空值输出空串 */
    private static String formatExportTime(LocalDateTime utc) {
        LocalDateTime display = TimeUtil.toDisplay(utc);
        return display == null ? "" : display.format(EXPORT_TIME);
    }
}
