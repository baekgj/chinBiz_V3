package com.chinbiz.api.alimtalk;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageOptoutRepository extends JpaRepository<MessageOptout, Long> {
    boolean existsByPhone(String phone);
    Page<MessageOptout> findByPhoneContainingOrderByIdDesc(String phone, Pageable p);
}
