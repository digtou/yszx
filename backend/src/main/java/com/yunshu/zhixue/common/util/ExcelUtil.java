package com.yunshu.zhixue.common.util;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Excel 读写工具（02 基础设施层：题库/课程库/面试题库导入共用）。
 *
 * <p>读取：取首个工作表、按表头名识别列（列顺序可变）、行号为物理行号（表头第 1 行）；
 * 写入：生成 .xlsx 模板。内容非法（非 Excel/加密/空文件）由调用方转 10008。
 */
public final class ExcelUtil {

    private ExcelUtil() {
    }

    /** 首个工作表解析结果 */
    public record SheetData(List<String> headers, List<RowData> rows) {
    }

    /** 单行数据：物理行号（表头为第 1 行，数据自第 2 行起）+ 单元格文本（按表头名） */
    public record RowData(int rowNumber, Map<String, String> cells) {
    }

    /**
     * 读取 .xlsx/.xls 首个工作表。
     *
     * <p>表头名统一按全角括号归一（「时长(分钟)」与「时长（分钟）」等价），单元格值转文本（数字去小数尾零）。
     *
     * @throws IOException 非 Excel 内容、加密文档或空文件
     */
    public static SheetData readFirstSheet(InputStream in) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(in)) {
            Sheet sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            if (sheet == null) {
                throw new IOException("工作簿没有工作表");
            }
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                return new SheetData(List.of(), List.of());
            }
            List<String> headers = new ArrayList<>();
            Map<Integer, String> columnNames = new LinkedHashMap<>();
            DataFormatter formatter = new DataFormatter();
            for (int i = 0; i < headerRow.getLastCellNum(); i++) {
                String raw = formatter.formatCellValue(headerRow.getCell(i));
                String name = normalizeHeader(raw);
                headers.add(name);
                if (!name.isEmpty()) {
                    columnNames.put(i, name);
                }
            }
            List<RowData> rows = new ArrayList<>();
            for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> cells = new LinkedHashMap<>();
                boolean hasValue = false;
                for (Map.Entry<Integer, String> entry : columnNames.entrySet()) {
                    String value = cellText(row.getCell(entry.getKey()), formatter);
                    cells.put(entry.getValue(), value);
                    if (!value.isEmpty()) {
                        hasValue = true;
                    }
                }
                if (hasValue) {
                    rows.add(new RowData(r + 1, cells));
                }
            }
            return new SheetData(headers, rows);
        }
    }

    /** 生成 .xlsx（表头 + 数据行），用于导入模板 */
    public static byte[] buildWorkbook(String sheetName, List<String> headers, List<List<String>> dataRows)
            throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                header.createCell(i).setCellValue(headers.get(i));
            }
            for (int r = 0; r < dataRows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                List<String> values = dataRows.get(r);
                for (int i = 0; i < values.size(); i++) {
                    row.createCell(i).setCellValue(values.get(i) == null ? "" : values.get(i));
                }
            }
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    /** 表头归一：去首尾空格、半角括号转全角（消除表头写法差异） */
    private static String normalizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replace('(', '（').replace(')', '）');
    }

    /** 单元格文本化：数字整数值去科学计数/小数尾，公式取缓存结果 */
    private static String cellText(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        switch (type) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                double value = cell.getNumericCellValue();
                if (value == Math.floor(value) && !Double.isInfinite(value)) {
                    return String.valueOf((long) value);
                }
                return String.valueOf(value);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case BLANK:
                return "";
            default:
                return formatter.formatCellValue(cell).trim();
        }
    }
}
