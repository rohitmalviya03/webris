package com.webris.ris.repository;

import com.webris.ris.entity.DoctorAvailability;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.util.Collection;
import java.util.List;

public interface DoctorAvailabilityRepository extends JpaRepository<DoctorAvailability, Long> {
    List<DoctorAvailability> findByDoctorIdOrderByDayOfWeekAscStartTimeAsc(Long doctorId);
    List<DoctorAvailability> findByDoctorIdIn(Collection<Long> doctorIds);

    @Modifying
    void deleteByDoctorId(Long doctorId);
}
