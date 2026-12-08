package com.example.logistics.location;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.import-units", havingValue = "true")
public class AdminUnitImportRunner implements ApplicationRunner {
    private final AdminUnitImporter importer;

    @Override
    public void run(ApplicationArguments args) {
        try {
            log.info("Imported {} wards", importer.importAll());
        } catch (RuntimeException e) {
            log.error("Could not import administrative units", e); // API lỗi không được làm app chết
        }
    }
}
