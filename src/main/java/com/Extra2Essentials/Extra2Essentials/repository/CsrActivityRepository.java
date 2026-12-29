package com.Extra2Essentials.Extra2Essentials.repository;

import com.Extra2Essentials.Extra2Essentials.model.CsrActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface CsrActivityRepository extends JpaRepository<CsrActivity, Long> {
    List<CsrActivity> findByCompanyIdOrderByDateDesc(Long companyId);
    List<CsrActivity> findByCompanyIdAndDateBetweenOrderByDateDesc(Long companyId, LocalDate from, LocalDate to);
}
