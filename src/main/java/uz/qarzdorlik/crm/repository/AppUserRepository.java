package uz.qarzdorlik.crm.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.qarzdorlik.crm.domain.entity.AppUser;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByPhoneNumber(String phoneNumber);

    Optional<AppUser> findByTelegramUserId(Long telegramUserId);

    Page<AppUser> findAllByActiveTrueOrderByCreatedAtDesc(Pageable pageable);

    @Query("""
            select u from AppUser u
            where u.active = true and (
                lower(u.firstName) like lower(concat('%', :query, '%'))
                or lower(u.lastName) like lower(concat('%', :query, '%'))
                or lower(coalesce(u.middleName, '')) like lower(concat('%', :query, '%'))
                or lower(u.phoneNumber) like lower(concat('%', :query, '%'))
            )
            order by u.createdAt desc
            """)
    Page<AppUser> search(@Param("query") String query, Pageable pageable);
}
