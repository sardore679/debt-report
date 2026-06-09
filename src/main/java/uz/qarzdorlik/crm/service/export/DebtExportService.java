package uz.qarzdorlik.crm.service.export;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.service.MoneyFormatter;
import uz.qarzdorlik.crm.service.PhoneNumberUtils;

@Service
public class DebtExportService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public ExportedFile exportExcel(List<Debt> debts) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Qarzdorlar");
            createHeader(sheet.createRow(0));
            int rowIndex = 1;
            for (Debt debt : debts) {
                Row row = sheet.createRow(rowIndex++);
                fillRow(row, debt);
            }
            for (int i = 0; i < 9; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(outputStream);
            return new ExportedFile(
                    "qarzdorlar.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    outputStream.toByteArray()
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Excel export yaratilolmadi", exception);
        }
    }

    public ExportedFile exportPdf(List<Debt> debts) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, outputStream);
            document.open();
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            document.add(new Paragraph("Qarzdorlar hisobot", titleFont));
            document.add(new Paragraph(" "));
            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            addHeaderCell(table, "Mijoz");
            addHeaderCell(table, "Telefon");
            addHeaderCell(table, "Qarz");
            addHeaderCell(table, "To'langan");
            addHeaderCell(table, "Holat");
            addHeaderCell(table, "Muddat");
            for (Debt debt : debts) {
                table.addCell(debt.getUser().getFullName());
                table.addCell(PhoneNumberUtils.format(debt.getUser().getPhoneNumber()));
                table.addCell(MoneyFormatter.format(debt.getTotalAmount()));
                table.addCell(MoneyFormatter.format(debt.getPaidAmount()));
                table.addCell(debtStatusLabel(debt.getStatus()));
                table.addCell(debt.getDueDate().format(DATE_FORMATTER));
            }
            document.add(table);
            document.close();
            return new ExportedFile("qarzdorlar.pdf", "application/pdf", outputStream.toByteArray());
        } catch (DocumentException | IOException exception) {
            throw new IllegalStateException("PDF export yaratilolmadi", exception);
        }
    }

    private void createHeader(Row headerRow) {
        String[] headers = {"ID", "Mijoz", "Telefon", "Qarz sanasi", "Qarz", "To'langan", "Qolgan", "Holat", "Muddat"};
        for (int i = 0; i < headers.length; i++) {
            headerRow.createCell(i).setCellValue(headers[i]);
        }
    }

    private void fillRow(Row row, Debt debt) {
        BigDecimal remaining = debt.getTotalAmount().subtract(debt.getPaidAmount()).max(BigDecimal.ZERO);
        row.createCell(0).setCellValue(debt.getId());
        row.createCell(1).setCellValue(debt.getUser().getFullName());
        row.createCell(2).setCellValue(PhoneNumberUtils.format(debt.getUser().getPhoneNumber()));
        row.createCell(3).setCellValue(debt.getCreatedDate().format(DATE_FORMATTER));
        row.createCell(4).setCellValue(debt.getTotalAmount().doubleValue());
        row.createCell(5).setCellValue(debt.getPaidAmount().doubleValue());
        row.createCell(6).setCellValue(remaining.doubleValue());
        row.createCell(7).setCellValue(debtStatusLabel(debt.getStatus()));
        row.createCell(8).setCellValue(debt.getDueDate().format(DATE_FORMATTER));
    }

    private void addHeaderCell(PdfPTable table, String text) {
        PdfPCell cell = new PdfPCell(new Phrase(text));
        table.addCell(cell);
    }

    private String debtStatusLabel(DebtStatus status) {
        return switch (status) {
            case PAID -> "To'langan";
            case PARTIAL -> "Qisman to'langan";
            case UNPAID -> "To'lanmagan";
            case OVERDUE -> "Muddati o'tgan";
        };
    }
}
