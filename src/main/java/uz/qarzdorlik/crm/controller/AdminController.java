package uz.qarzdorlik.crm.controller;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.qarzdorlik.crm.config.ApplicationProperties;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.dto.BankAccountCreateRequest;
import uz.qarzdorlik.crm.dto.BankAccountDto;
import uz.qarzdorlik.crm.dto.AdminStatsDto;
import uz.qarzdorlik.crm.dto.DebtListItemDto;
import uz.qarzdorlik.crm.dto.DebtUpdateByPhoneRequest;
import uz.qarzdorlik.crm.dto.DebtorCreateRequest;
import uz.qarzdorlik.crm.dto.DebtorDetailDto;
import uz.qarzdorlik.crm.dto.PaginatedResponse;
import uz.qarzdorlik.crm.dto.PaymentApprovalRequest;
import uz.qarzdorlik.crm.dto.PendingPaymentDto;
import uz.qarzdorlik.crm.dto.QuickDebtorCreateRequest;
import uz.qarzdorlik.crm.exception.UnauthorizedException;
import uz.qarzdorlik.crm.service.AdminService;
import uz.qarzdorlik.crm.service.BankAccountService;
import uz.qarzdorlik.crm.service.DebtService;
import uz.qarzdorlik.crm.service.PaymentService;
import uz.qarzdorlik.crm.service.export.DebtExportService;
import uz.qarzdorlik.crm.service.export.ExportedFile;

@Validated
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final DebtService debtService;
    private final PaymentService paymentService;
    private final BankAccountService bankAccountService;
    private final DebtExportService debtExportService;
    private final ApplicationProperties applicationProperties;

    public AdminController(AdminService adminService,
                           DebtService debtService,
                           PaymentService paymentService,
                           BankAccountService bankAccountService,
                           DebtExportService debtExportService,
                           ApplicationProperties applicationProperties) {
        this.adminService = adminService;
        this.debtService = debtService;
        this.paymentService = paymentService;
        this.bankAccountService = bankAccountService;
        this.debtExportService = debtExportService;
        this.applicationProperties = applicationProperties;
    }

    @GetMapping("/debts")
    public PaginatedResponse<DebtListItemDto> debts(@RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size,
                                                    @RequestParam(required = false) String query,
                                                    @RequestParam(required = false) BigDecimal minAmount,
                                                    @RequestParam(required = false) Integer deadlineDays) {
        if (query != null && !query.isBlank()) {
            return PaginatedResponse.from(debtService.search(query, page, size));
        }
        if (minAmount != null) {
            return PaginatedResponse.from(debtService.filterByMinimumAmount(minAmount, page, size));
        }
        if (deadlineDays != null && deadlineDays > 0) {
            return PaginatedResponse.from(debtService.upcomingDeadlines(deadlineDays, page, size));
        }
        return PaginatedResponse.from(debtService.listDebts(page, size));
    }

    @GetMapping("/debts/{debtId}")
    public DebtorDetailDto debtDetail(@PathVariable Long debtId) {
        return debtService.getDebtDetail(debtId);
    }

    @PostMapping("/debts")
    public DebtorDetailDto createDebt(@RequestHeader("X-Admin-Phone") String adminPhone,
                                      @Valid @RequestBody DebtorCreateRequest request) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        return debtService.createDebtor(request, admin);
    }

    @PostMapping("/debts/quick")
    public DebtorDetailDto createQuickDebt(@RequestHeader("X-Admin-Phone") String adminPhone,
                                           @Valid @RequestBody QuickDebtorCreateRequest request) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        return debtService.createQuickDebtor(request, admin);
    }

    @PatchMapping("/debts/payment")
    public DebtorDetailDto updatePayment(@RequestHeader("X-Admin-Phone") String adminPhone,
                                         @Valid @RequestBody DebtUpdateByPhoneRequest request) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        return debtService.updateDebtByPhone(request, admin);
    }

    @DeleteMapping("/users/{phoneNumber}")
    public ResponseEntity<Void> deleteUser(@RequestHeader("X-Admin-Phone") String adminPhone,
                                           @PathVariable String phoneNumber) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        debtService.deleteByPhone(phoneNumber, admin);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public AdminStatsDto stats() {
        return debtService.getAdminStats();
    }

    @GetMapping("/payments/pending")
    public PaginatedResponse<PendingPaymentDto> pendingPayments(@RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "20") int size) {
        return PaginatedResponse.from(paymentService.getPendingPayments(page, size));
    }

    @PostMapping("/payments/approve")
    public PendingPaymentDto approvePayment(@RequestHeader("X-Admin-Phone") String adminPhone,
                                            @Valid @RequestBody PaymentApprovalRequest request) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        return paymentService.approvePayment(request, admin);
    }

    @GetMapping("/bank-accounts")
    public List<BankAccountDto> bankAccounts() {
        return bankAccountService.getActiveAccounts();
    }

    @PostMapping("/bank-accounts")
    public BankAccountDto createBankAccount(@RequestHeader("X-Admin-Phone") String adminPhone,
                                            @Valid @RequestBody BankAccountCreateRequest request) {
        Admin admin = adminService.getByPhoneNumber(adminPhone);
        return bankAccountService.create(request, admin);
    }

    @GetMapping("/export/{format}")
    public ResponseEntity<byte[]> export(@PathVariable String format,
                                         @RequestParam(required = false) String accessKey,
                                         @RequestHeader(value = "X-Admin-Phone", required = false) String adminPhone) {
        validateExportAccess(accessKey, adminPhone);
        ExportedFile file = "pdf".equalsIgnoreCase(format)
                ? debtExportService.exportPdf(debtService.findAllForExport())
                : debtExportService.exportExcel(debtService.findAllForExport());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.bytes());
    }

    private void validateExportAccess(String accessKey, String adminPhone) {
        if (adminPhone != null && !adminPhone.isBlank()) {
            adminService.getByPhoneNumber(adminPhone);
            return;
        }
        if (applicationProperties.web() != null
                && applicationProperties.web().accessKey() != null
                && applicationProperties.web().accessKey().equals(accessKey)) {
            return;
        }
        throw new UnauthorizedException("Export uchun ruxsat yo'q");
    }
}
