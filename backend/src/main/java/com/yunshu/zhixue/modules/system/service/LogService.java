package com.yunshu.zhixue.modules.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.system.dto.LogRow;
import com.yunshu.zhixue.modules.system.entity.OperationLog;
import com.yunshu.zhixue.modules.system.mapper.OperationLogMapper;
import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.support.log.IpContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 操作日志服务（04 §5.11 A-G01~A-G04）。
 *
 * <p>筛选 operationType 使用需求 4.5.3 的 7 组中文标签，后端按附录 C 映射展开为 action IN (...)。
 * 清空为物理删除（03 §6 例外），且清空动作自身留痕（X7）。
 */
@Service
@RequiredArgsConstructor
public class LogService {

    /**
     * 筛选标签 → action 取值（04 附录 C，Y6 定稿：operationType 不接受 action 单值）。
     * 「全部」/不传 = 不过滤。
     */
    private static final Map<String, List<String>> OPERATION_TYPE_MAP = new LinkedHashMap<>();

    static {
        OPERATION_TYPE_MAP.put("登录", List.of("登录"));
        OPERATION_TYPE_MAP.put("新增|创建|上传", List.of("新增"));
        OPERATION_TYPE_MAP.put("修改|更新|编辑", List.of("修改"));
        OPERATION_TYPE_MAP.put("删除", List.of("删除"));
        OPERATION_TYPE_MAP.put("禁用|启用", List.of("禁用启用"));
        OPERATION_TYPE_MAP.put("其他", List.of("登出", "导出", "其他"));
    }

    private final OperationLogMapper operationLogMapper;

    /** 日志列表（A-G01） */
    public PageResult<LogRow> list(String keyword, String operationType,
                                   String startDate, String endDate,
                                   Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        LambdaQueryWrapper<OperationLog> wrapper = buildFilter(keyword, operationType, startDate, endDate);
        wrapper.orderByDesc(OperationLog::getId);
        Page<OperationLog> result = operationLogMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<LogRow> rows = result.getRecords().stream().map(this::toRow).toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /** 日志详情（A-G02） */
    public LogRow detail(Long id) {
        OperationLog row = operationLogMapper.selectById(id);
        if (row == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "日志不存在");
        }
        return toRow(row);
    }

    /** 导出 CSV（A-G03）：当前筛选条件下的全部行，带 BOM */
    public String exportCsv(String keyword, String operationType,
                            String startDate, String endDate) {
        LambdaQueryWrapper<OperationLog> wrapper = buildFilter(keyword, operationType, startDate, endDate);
        wrapper.orderByDesc(OperationLog::getId);
        List<OperationLog> rows = operationLogMapper.selectList(wrapper);

        StringBuilder csv = new StringBuilder("\uFEFF"); // BOM，Excel 友好
        csv.append("日志ID,操作人,操作类型,对象类型,对象,IP,操作时间\r\n");
        for (OperationLog row : rows) {
            csv.append(row.getId()).append(',')
                    .append(escapeCsv(row.getUsername())).append(',')
                    .append(escapeCsv(row.getAction())).append(',')
                    .append(escapeCsv(row.getTargetType())).append(',')
                    .append(escapeCsv(row.getTargetName())).append(',')
                    .append(escapeCsv(row.getIp())).append(',')
                    .append(TimeUtil.toDisplay(row.getCreatedAt()))
                    .append("\r\n");
        }
        return csv.toString();
    }

    /** 清空日志（A-G04）：物理删除全部，并写入清空留痕（X7） */
    @Transactional
    public void clear() {
        operationLogMapper.delete(Wrappers.emptyWrapper());
        LoginUser user = CurrentUser.require();
        OperationLog trace = new OperationLog();
        trace.setUserId(user.getId());
        trace.setUsername(user.getAccount());
        trace.setAction("删除");
        trace.setTargetType("操作日志");
        trace.setTargetName("全部日志");
        trace.setIp(IpContext.get() == null ? "" : IpContext.get());
        operationLogMapper.insert(trace);
    }

    // ---------- 私有辅助 ----------

    /** 组合筛选：keyword（操作人/对象模糊）+ operationType 标签映射 + 上海日期范围 */
    private LambdaQueryWrapper<OperationLog> buildFilter(String keyword, String operationType,
                                                         String startDate, String endDate) {
        LambdaQueryWrapper<OperationLog> wrapper = Wrappers.<OperationLog>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String like = keyword.trim();
            wrapper.and(w -> w.like(OperationLog::getUsername, like)
                    .or().like(OperationLog::getTargetName, like));
        }
        if (operationType != null && !operationType.isBlank() && !"全部".equals(operationType)) {
            List<String> actions = OPERATION_TYPE_MAP.get(operationType);
            if (actions == null) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "操作类型筛选值不合法");
            }
            wrapper.in(OperationLog::getAction, actions);
        }
        LocalDate start = parseDate(startDate, "开始日期");
        LocalDate end = parseDate(endDate, "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "开始日期不能晚于结束日期");
        }
        if (start != null) {
            wrapper.ge(OperationLog::getCreatedAt, TimeUtil.dayStartUtc(start));
        }
        if (end != null) {
            wrapper.lt(OperationLog::getCreatedAt, TimeUtil.dayEndUtcExclusive(end));
        }
        return wrapper;
    }

    private LocalDate parseDate(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw BizException.of(ErrorCode.PARAM_INVALID, label + "格式应为 yyyy-MM-dd");
        }
    }

    private LogRow toRow(OperationLog row) {
        return new LogRow(row.getId(), row.getUsername(), row.getAction(),
                row.getTargetType(), row.getTargetName(), row.getIp(),
                TimeUtil.toDisplay(row.getCreatedAt()));
    }

    /** CSV 单元格转义（逗号/引号/换行包裹双引号） */
    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
