package com.webris.ris.config;

import com.webris.ris.entity.Center;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.service.UsernameService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Gives every existing center its username code once (e.g. "sunrise"). Existing usernames are not changed. */
@Component
@RequiredArgsConstructor
@Slf4j
public class CenterCodeBackfill implements ApplicationRunner {

    private final CenterRepository centerRepository;
    private final UsernameService usernameService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            for (Center c : centerRepository.findAll()) {
                if (c.getCode() == null || c.getCode().isBlank()) {
                    String code = usernameService.codeFor(c);
                    log.info("Center {} ('{}') username code: {}", c.getId(), c.getName(), code);
                }
            }
        } catch (Exception e) {
            log.error("Center code backfill failed: {}", e.getMessage());
        }
    }
}
