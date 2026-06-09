package uz.qarzdorlik.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "bank_accounts")
public class BankAccount extends BaseEntity {

    @Column(name = "bank_name", nullable = false, length = 150)
    private String bankName;

    @Column(name = "holder_name", nullable = false, length = 150)
    private String holderName;

    @Column(name = "card_number", nullable = false, length = 32)
    private String cardNumber;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id")
    private Admin createdByAdmin;
}
