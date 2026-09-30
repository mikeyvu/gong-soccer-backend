package com.mikey.gongsoccer.modules.topup.repository;

import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TopUpRequestRepository extends JpaRepository<TopUpRequestEntity, Long> {
    List<TopUpRequestEntity> findByUserEntity_IdOrderByCreatedAtDescIdDesc(Long userId);
}
