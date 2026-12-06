package com.example.backend.contoller;
import com.example.backend.ReportService;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static com.example.backend.ReportUtil.*;

@RestController
@RequestMapping("/api/reports")
@CrossOrigin(origins = "http://localhost:5173")
public class ReportController {
    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/meetings.pdf")
    public ResponseEntity<byte[]> meetingsPdf(@RequestParam(required = false) String month,
                                              @RequestParam(required = false) String year) {
        ReportService.Table t = meetingTable(month, year);
        return pdf(t.title().replace(' ', '_') + ".pdf", t.title(), List.of(t),
                new float[]{9, 5, 9, 9, 10, 6, 15, 15, 15, 8});
    }

    @GetMapping("/members.pdf")
    public ResponseEntity<byte[]> membersPdf() {
        ReportService.Table t = service.memberWise();
        return pdf("member_wise_report.pdf", t.title(), List.of(t), new float[]{12, 30, 15, 15, 18, 15});
    }

    @GetMapping("/financial.pdf")
    public ResponseEntity<byte[]> financialPdf(@RequestParam String year) {
        ReportService.Table t = financialTable(year);
        return pdf("financial_statement_" + year + ".pdf", t.title(), List.of(t), new float[]{15, 40, 15, 20});
    }

    @GetMapping("/export.xlsx")
    public ResponseEntity<byte[]> excel(@RequestParam String month, @RequestParam String year) {
        List<ReportService.Table> tables = List.of(meetingTable(month, null), meetingTable(null, year),
                service.memberWise(), financialTable(year));
        String[] names = {"Monthly", "Yearly", "Member", "Finance"};
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font f = wb.createFont();
            f.setBold(true);
            head.setFont(f);
            for (int i = 0; i < tables.size(); i++) {
                Sheet sh = wb.createSheet(names[i]);
                Row hr = sh.createRow(0);
                List<String> header = tables.get(i).header();
                for (int c = 0; c < header.size(); c++) {
                    Cell cell = hr.createCell(c);
                    cell.setCellValue(header.get(c));
                    cell.setCellStyle(head);
                }
                int r = 1;
                for (List<String> row : tables.get(i).rows()) {
                    Row xr = sh.createRow(r++);
                    for (int c = 0; c < row.size(); c++) xr.createCell(c).setCellValue(row.get(c));
                }
                for (int c = 0; c < header.size(); c++) { sh.autoSizeColumn(c); }
                sh.createFreezePane(0, 1);
            }
            wb.write(out);
            return download("shg_reports_" + month + ".xlsx", XLSX, out.toByteArray());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not build the Excel file");
        }
    }

    private ReportService.Table meetingTable(String month, String year) {
        try {
            if (month != null && !month.isBlank())
                return service.meetings("Monthly meeting report " + month, monthStart(month), monthEnd(month));
            if (year != null && !year.isBlank()) {
                int y = Integer.parseInt(year.trim());
                return service.meetings("Yearly meeting report " + y, LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31));
            }
        } catch (DateTimeException | NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Month must be YYYY-MM and year must be YYYY");
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give month=YYYY-MM or year=YYYY");
    }

    private ReportService.Table financialTable(String year) {
        try {
            int y = Integer.parseInt(year.trim());
            return service.financial("Financial statement " + y, LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31));
        } catch (DateTimeException | NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Year must be YYYY");
        }
    }

    private ResponseEntity<byte[]> download(String name, MediaType type, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(type).body(body);
    }

    private ResponseEntity<byte[]> pdf(String file, String title, List<ReportService.Table> tables, float[] widths) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8);
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            doc.add(new Paragraph(title, titleFont));
            doc.add(new Paragraph("Generated " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                    small));
            doc.add(new Paragraph(" "));
            for (ReportService.Table t : tables) {
                if (t.rows().isEmpty()) {
                    doc.add(new Paragraph("No records found.", small));
                    continue;
                }
                PdfPTable table = new PdfPTable(widths);
                table.setWidthPercentage(100);
                table.setHeaderRows(1);
                for (String h : t.header()) {
                    PdfPCell c = new PdfPCell(new Phrase(h, headFont));
                    c.setBackgroundColor(new Color(0x1F, 0x4E, 0x79));
                    c.setPadding(4);
                    table.addCell(c);
                }
                for (List<String> row : t.rows()) {
                    for (String v : row) {
                        PdfPCell c = new PdfPCell(new Phrase(v, small));
                        c.setPadding(3);
                        c.setVerticalAlignment(Element.ALIGN_TOP);
                        table.addCell(c);
                    }
                }
                doc.add(table);
            }
            doc.close();
            return download(file, MediaType.APPLICATION_PDF, out.toByteArray());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not build the PDF");
        }
    }
}
