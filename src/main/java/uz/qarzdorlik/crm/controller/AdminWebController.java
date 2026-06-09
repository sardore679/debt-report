package uz.qarzdorlik.crm.controller;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;
import uz.qarzdorlik.crm.config.ApplicationProperties;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.service.DebtService;
import uz.qarzdorlik.crm.service.MoneyFormatter;
import uz.qarzdorlik.crm.service.PhoneNumberUtils;

@RestController
@RequestMapping("/web")
public class AdminWebController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final DebtService debtService;
    private final ApplicationProperties applicationProperties;

    public AdminWebController(DebtService debtService, ApplicationProperties applicationProperties) {
        this.debtService = debtService;
        this.applicationProperties = applicationProperties;
    }

    @GetMapping(value = "/debts", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> debts(@RequestParam String accessKey) {
        if (!StringUtils.hasText(applicationProperties.web().accessKey())
                || !applicationProperties.web().accessKey().equals(accessKey)) {
            return ResponseEntity.status(403)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h2>Ruxsat yo'q</h2><p>Access key noto'g'ri.</p>");
        }

        List<Debt> debts = debtService.findAllForExport();
        BigDecimal totalDebt = debts.stream().map(Debt::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPaid = debts.stream().map(Debt::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalRemaining = totalDebt.subtract(totalPaid).max(BigDecimal.ZERO);
        String baseUrl = applicationProperties.web().baseUrl();

        StringBuilder rows = new StringBuilder();
        for (Debt debt : debts) {
            rows.append("<tr>")
                    .append(td(HtmlUtils.htmlEscape(debt.getUser().getFullName())))
                    .append(td(HtmlUtils.htmlEscape(PhoneNumberUtils.format(debt.getUser().getPhoneNumber()))))
                    .append(td(HtmlUtils.htmlEscape(MoneyFormatter.format(debt.getTotalAmount()))))
                    .append(td(HtmlUtils.htmlEscape(MoneyFormatter.format(debt.getPaidAmount()))))
                    .append(td(HtmlUtils.htmlEscape(MoneyFormatter.format(debtService.getRemainingAmount(debt)))))
                    .append(td(HtmlUtils.htmlEscape(debt.getStatus().name())))
                    .append(td(HtmlUtils.htmlEscape(debt.getDueDate().format(DATE_FORMATTER))))
                    .append("</tr>");
        }
        if (rows.isEmpty()) {
            rows.append("<tr><td colspan='7' class='empty'>Hozircha qarzdorlar ro'yxati bo'sh.</td></tr>");
        }

        String actions = "";
        if (StringUtils.hasText(baseUrl)) {
            String safeAccessKey = HtmlUtils.htmlEscape(applicationProperties.web().accessKey());
            actions = """
                    <div class="actions">
                      <a class="action" href="%s/api/admin/export/pdf?accessKey=%s" target="_blank">📄 PDF olish</a>
                      <a class="action secondary" href="%s/api/admin/export/excel?accessKey=%s" target="_blank">📗 Excel olish</a>
                    </div>
                    """.formatted(baseUrl, safeAccessKey, baseUrl, safeAccessKey);
        }

        String html = """
                <!doctype html>
                <html lang="uz">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>Qarzdorlar ro'yxati</title>
                  <style>
                    :root {
                      --bg: #0b1220;
                      --panel: #101a2e;
                      --panel-soft: #16233d;
                      --text: #f5f7fb;
                      --muted: #9fb0cc;
                      --accent: #35c48b;
                      --accent-soft: #1f9d6c;
                      --border: rgba(255,255,255,.08);
                    }
                    * { box-sizing: border-box; }
                    body {
                      margin: 0;
                      font-family: "Segoe UI", Tahoma, sans-serif;
                      background: radial-gradient(circle at top, #16233d 0%%, var(--bg) 55%%);
                      color: var(--text);
                    }
                    .wrap {
                      max-width: 1180px;
                      margin: 0 auto;
                      padding: 32px 18px 48px;
                    }
                    .hero {
                      display: grid;
                      gap: 18px;
                      margin-bottom: 24px;
                    }
                    .headline {
                      padding: 24px;
                      border-radius: 24px;
                      background: linear-gradient(145deg, rgba(53,196,139,.18), rgba(18,32,60,.92));
                      border: 1px solid var(--border);
                    }
                    .headline h1 {
                      margin: 0 0 8px;
                      font-size: clamp(28px, 4vw, 42px);
                    }
                    .headline p {
                      margin: 0;
                      color: var(--muted);
                      line-height: 1.6;
                    }
                    .stats {
                      display: grid;
                      grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
                      gap: 12px;
                    }
                    .card {
                      padding: 18px;
                      border-radius: 20px;
                      background: rgba(16,26,46,.88);
                      border: 1px solid var(--border);
                      box-shadow: 0 12px 40px rgba(0,0,0,.18);
                    }
                    .label {
                      color: var(--muted);
                      font-size: 13px;
                      margin-bottom: 8px;
                    }
                    .value {
                      font-size: 22px;
                      font-weight: 700;
                    }
                    .actions {
                      display: flex;
                      gap: 12px;
                      flex-wrap: wrap;
                      margin: 18px 0 22px;
                    }
                    .action {
                      text-decoration: none;
                      color: #07131f;
                      background: var(--accent);
                      padding: 12px 16px;
                      border-radius: 14px;
                      font-weight: 700;
                    }
                    .action.secondary {
                      color: var(--text);
                      background: var(--panel-soft);
                    }
                    .table-wrap {
                      overflow: auto;
                      border-radius: 24px;
                      border: 1px solid var(--border);
                      background: rgba(10,18,32,.76);
                    }
                    table {
                      width: 100%%;
                      border-collapse: collapse;
                      min-width: 860px;
                    }
                    th, td {
                      padding: 16px 14px;
                      border-bottom: 1px solid var(--border);
                      text-align: left;
                    }
                    th {
                      font-size: 13px;
                      color: var(--muted);
                      background: rgba(255,255,255,.03);
                    }
                    tr:hover td {
                      background: rgba(53,196,139,.05);
                    }
                    .empty {
                      text-align: center;
                      color: var(--muted);
                    }
                    @media (max-width: 720px) {
                      .wrap { padding: 22px 12px 32px; }
                      .headline, .card { border-radius: 18px; }
                    }
                  </style>
                </head>
                <body>
                  <div class="wrap">
                    <section class="hero">
                      <div class="headline">
                        <h1>Qarzdorlar ro'yxati</h1>
                        <p>Telegram botdagi joriy qarzdorlar ro'yxati. Bu sahifa owner access key bilan himoyalangan.</p>
                      </div>
                      <div class="stats">
                        <div class="card"><div class="label">Jami qarz</div><div class="value">%s</div></div>
                        <div class="card"><div class="label">To'langan</div><div class="value">%s</div></div>
                        <div class="card"><div class="label">Qolgan</div><div class="value">%s</div></div>
                        <div class="card"><div class="label">Qarzdorlar soni</div><div class="value">%d</div></div>
                      </div>
                    </section>
                    %s
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Mijoz</th>
                            <th>Telefon</th>
                            <th>Jami qarz</th>
                            <th>To'langan</th>
                            <th>Qolgan</th>
                            <th>Holat</th>
                            <th>Muddat</th>
                          </tr>
                        </thead>
                        <tbody>
                          %s
                        </tbody>
                      </table>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(MoneyFormatter.format(totalDebt)),
                HtmlUtils.htmlEscape(MoneyFormatter.format(totalPaid)),
                HtmlUtils.htmlEscape(MoneyFormatter.format(totalRemaining)),
                debts.size(),
                actions,
                rows
        );

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    private String td(String value) {
        return "<td>" + value + "</td>";
    }
}
