package com.webris.ris.service;

import com.webris.ris.entity.Center;
import com.webris.ris.entity.Study;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.StudyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Removes DICOM images from Orthanc once a study is older than its center's storage retention.
 * Reports, bills and study details are kept; only the images go.
 * Runs only when app.storage.purge-enabled=true (env STORAGE_PURGE_ENABLED).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StorageRetentionService {

    private final CenterRepository centerRepository;
    private final StudyRepository studyRepository;
    private final OrthancService orthancService;

    @Value("${app.storage.purge-enabled:false}")
    private boolean purgeEnabled;

    /** Every night at 01:30 IST. Each run handles up to 200 studies per center. */
    @Scheduled(cron = "0 30 1 * * *", zone = "Asia/Kolkata")
    public void purgeExpiredImages() {
        if (!purgeEnabled) return;
        int removed = 0;
        for (Center c : centerRepository.findAll()) {
            LocalDateTime before = LocalDateTime.now().minusMonths(c.retention().months());
            List<Study> due = studyRepository
                    .findTop200ByCenterIdAndOrthancStudyIdIsNotNullAndImagesPurgedAtIsNullAndCreatedAtBefore(c.getId(), before);
            for (Study s : due) {
                if (orthancService.deleteStudy(s.getOrthancStudyId())) {
                    s.setImagesPurgedAt(LocalDateTime.now());
                    studyRepository.save(s);
                    removed++;
                }
            }
        }
        if (removed > 0) {
            log.info("Storage retention: removed images of {} studies from PACS", removed);
        }
    }
}
