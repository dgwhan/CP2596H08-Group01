package com.example.logistics.fleet.service;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.fleet.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ScheduleExcelImportService {

    private final DriverRepository driverRepository;
    private final ScheduleService scheduleService;

    public ImportResult importShifts(Long scheduleId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an Excel file.");
        }

        List<String> errors = new ArrayList<>();
        int importedCount = 0;

        try (InputStream input = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(input)) {

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator =
                    workbook.getCreationHelper().createFormulaEvaluator();

            Row header = sheet.getRow(0);

            if (header == null
                    || !getCell(header, 0, formatter, evaluator).equalsIgnoreCase("Employee code")
                    || !getCell(header, 1, formatter, evaluator).equalsIgnoreCase("Work date")
                    || !getCell(header, 2, formatter, evaluator).equalsIgnoreCase("Shift code")
                    || !getCell(header, 3, formatter, evaluator).equalsIgnoreCase("Start time")
                    || !getCell(header, 4, formatter, evaluator).equalsIgnoreCase("End time")) {
                throw new IllegalArgumentException(
                        "Invalid Excel template. Please use the required 5 columns."
                );
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);

                if (row == null || isEmptyRow(row, formatter, evaluator)) {
                    continue;
                }

                try {
                    String employeeCode =
                            getCell(row, 0, formatter, evaluator).trim();

                    LocalDate workDate = parseDate(row.getCell(1), formatter, evaluator);

                    String shiftCode =
                            getCell(row, 2, formatter, evaluator)
                                    .trim().toUpperCase();

                    LocalTime startTime =
                            parseTime(row.getCell(3), formatter, evaluator);

                    LocalTime endTime =
                            parseTime(row.getCell(4), formatter, evaluator);

                    if (employeeCode.isEmpty()) {
                        throw new IllegalArgumentException("Employee code is required.");
                    }

                    StaffProfile staff = driverRepository
                            .findByEmployeeCode(employeeCode)
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Employee code not found: " + employeeCode
                            ));

                    scheduleService.addShift(
                            scheduleId,
                            staff.getId(),
                            workDate,
                            shiftCode,
                            startTime,
                            endTime
                    );

                    importedCount++;

                } catch (Exception e) {
                    errors.add("Row " + (i + 1) + ": " + e.getMessage());
                }
            }

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Cannot read Excel file. Please check the file format."
            );
        }

        return new ImportResult(importedCount, errors);
    }

    private String getCell(
            Row row,
            int index,
            DataFormatter formatter,
            FormulaEvaluator evaluator
    ) {
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell, evaluator).trim();
    }

    private boolean isEmptyRow(
            Row row,
            DataFormatter formatter,
            FormulaEvaluator evaluator
    ) {
        for (int i = 0; i < 5; i++) {
            if (!getCell(row, i, formatter, evaluator).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private LocalDate parseDate(
            Cell cell,
            DataFormatter formatter,
            FormulaEvaluator evaluator
    ) {
        if (cell == null) {
            throw new IllegalArgumentException("Work date is required.");
        }

        if (cell.getCellType() == CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }

        String value = formatter.formatCellValue(cell, evaluator).trim();
        return LocalDate.parse(value);
    }

    private LocalTime parseTime(
            Cell cell,
            DataFormatter formatter,
            FormulaEvaluator evaluator
    ) {
        if (cell == null) {
            throw new IllegalArgumentException("Time is required.");
        }

        if (cell.getCellType() == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            long nanos = Math.round(value * 86_400_000_000_000L);
            return LocalTime.ofNanoOfDay(
                    Math.floorMod(nanos, 86_400_000_000_000L)
            );
        }

        String value = formatter.formatCellValue(cell, evaluator).trim();

        if (value.length() == 5) {
            value += ":00";
        }

        return LocalTime.parse(value);
    }

    public record ImportResult(int importedCount, List<String> errors) {
    }
}
