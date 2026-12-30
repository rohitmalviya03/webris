package com.webris.ris.repository;

import com.webris.ris.entity.Center;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface CenterRepository extends JpaRepository<Center, Long> {
    @org.springframework.data.jpa.repository.Query(value = "SELECT COUNT(*) FROM centers WHERE code = :c", nativeQuery = true)
    long countCode(@org.springframework.data.repository.query.Param("c") String code);

    List<Center> findByIsActiveTrue();
}
