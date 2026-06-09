package uz.qarzdorlik.crm.controller;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.qarzdorlik.crm.dto.BankAccountDto;
import uz.qarzdorlik.crm.dto.PaymentHistoryDto;
import uz.qarzdorlik.crm.dto.UserDashboardDto;
import uz.qarzdorlik.crm.service.BankAccountService;
import uz.qarzdorlik.crm.service.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final BankAccountService bankAccountService;

    public UserController(UserService userService, BankAccountService bankAccountService) {
        this.userService = userService;
        this.bankAccountService = bankAccountService;
    }

    @GetMapping("/{phoneNumber}/dashboard")
    public UserDashboardDto dashboard(@PathVariable String phoneNumber) {
        return userService.getDashboardByPhone(phoneNumber);
    }

    @GetMapping("/{phoneNumber}/payments")
    public List<PaymentHistoryDto> payments(@PathVariable String phoneNumber) {
        return userService.getPaymentHistoryByPhone(phoneNumber);
    }

    @GetMapping("/bank-accounts")
    public List<BankAccountDto> bankAccounts() {
        return bankAccountService.getActiveAccounts();
    }
}
