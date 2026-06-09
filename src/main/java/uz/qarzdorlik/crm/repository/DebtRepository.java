package uz.qarzdorlik.crm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;

public interface DebtRepository extends JpaRepository<Debt, Long> {

    Page<Debt> findAllByOrderByCreatedDateDescIdDesc(Pageable pageable);

    Page<Debt> findAllByStatusInOrderByCreatedDateDescIdDesc(Collection<DebtStatus> statuses, Pageable pageable);

    Page<Debt> findAllByTotalAmountGreaterThanEqualOrderByTotalAmountDescCreatedDateDesc(BigDecimal minAmount, Pageable pageable);

    Page<Debt> findAllByStatusInAndTotalAmountGreaterThanEqualOrderByTotalAmountDescCreatedDateDesc(
            Collection<DebtStatus> statuses,
            BigDecimal minAmount,
            Pageable pageable
    );

    List<Debt> findAllByUserIdOrderByCreatedDateDesc(Long userId);

    List<Debt> findAllByStatusInAndDueDateLessThanEqual(Collection<DebtStatus> statuses, LocalDate dueDate);

    List<Debt> findAllByStatusInAndDueDateBetween(Collection<DebtStatus> statuses, LocalDate from, LocalDate to);

    @Query("""
            select coalesce(sum(d.totalAmount), 0)
            from Debt d
            where d.createdDate between :from and :to
            """)
    BigDecimal sumTotalAmountBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select coalesce(sum(d.paidAmount), 0)
            from Debt d
            where d.createdDate between :from and :to
            """)
    BigDecimal sumPaidAmountBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByStatus(DebtStatus status);

    @Query("""
            select coalesce(sum(d.totalAmount), 0)
            from Debt d
            """)
    BigDecimal sumAllTotalAmount();

    @Query("""
            select coalesce(sum(d.paidAmount), 0)
            from Debt d
            """)
    BigDecimal sumAllPaidAmount();

    @Query("""
            select d from Debt d
            join fetch d.user
            order by d.createdDate desc, d.id desc
            """)
    List<Debt> findAllWithUserOrderByCreatedDateDesc();

    @Query("""
            select d from Debt d
            join fetch d.user
            where d.status in :statuses
            order by d.createdDate desc, d.id desc
            """)
    List<Debt> findAllWithUserByStatusInOrderByCreatedDateDesc(@Param("statuses") Collection<DebtStatus> statuses);

    @Query("""
            select d from Debt d
            join d.user u
            where d.status in :statuses
              and u.active = true
              and (
                lower(u.firstName) like lower(concat('%', :query, '%'))
                or lower(u.lastName) like lower(concat('%', :query, '%'))
                or lower(coalesce(u.middleName, '')) like lower(concat('%', :query, '%'))
                or lower(u.phoneNumber) like lower(concat('%', :query, '%'))
              )
            order by d.createdDate desc, d.id desc
            """)
    Page<Debt> searchActive(@Param("query") String query,
                            @Param("statuses") Collection<DebtStatus> statuses,
                            Pageable pageable);
}
