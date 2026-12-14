package com.virtualclassroom.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Produces live H2 database ZIP snapshots for manual Admin downloads and scheduled daily backups.
 */
@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int MAX_RETAINED_BACKUPS = 7;

    private final JdbcTemplate jdbcTemplate;
    private final boolean backupEnabled;
    private final Path backupDir;

    public BackupService(JdbcTemplate jdbcTemplate,
                         @Value("${app.backup.enabled:true}") boolean backupEnabled,
                         @Value("${app.backup.dir:./backups}") String backupDir) {
        this.jdbcTemplate = jdbcTemplate;
        this.backupEnabled = backupEnabled;
        this.backupDir = Paths.get(backupDir).toAbsolutePath().normalize();
    }

    /**
     * Creates a live ZIP backup of the database (H2 binary BACKUP TO for persistent file DBs,
     * falling back to an H2 SQL SCRIPT export packaged inside a ZIP for in-memory DBs).
     */
    public byte[] createDatabaseSnapshotBytes() throws IOException {
        Path tempZip = Files.createTempFile("vc-backup-", ".zip");
        Path tempSql = Files.createTempFile("vc-backup-", ".sql");
        try {
            Files.deleteIfExists(tempZip);
            try {
                jdbcTemplate.execute("BACKUP TO '" + tempZip.toString().replace("'", "''") + "'");
                return Files.readAllBytes(tempZip);
            } catch (Exception nonPersistentOrNonH2) {
                Files.deleteIfExists(tempSql);
                jdbcTemplate.execute("SCRIPT TO '" + tempSql.toString().replace("'", "''") + "'");
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                try (ZipOutputStream zos = new ZipOutputStream(baos)) {
                    zos.putNextEntry(new ZipEntry("virtual-classroom-dump.sql"));
                    zos.write(Files.readAllBytes(tempSql));
                    zos.closeEntry();
                }
                return baos.toByteArray();
            }
        } finally {
            Files.deleteIfExists(tempZip);
            Files.deleteIfExists(tempSql);
        }
    }

    /**
     * Runs an automated daily backup at 02:00 and retains the 7 most recent snapshots.
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void runScheduledBackup() {
        if (!backupEnabled) return;
        try {
            Files.createDirectories(backupDir);
            Path target = backupDir.resolve("vc-backup-" + LocalDateTime.now().format(TS_FMT) + ".zip");
            jdbcTemplate.execute("BACKUP TO '" + target.toString().replace("'", "''") + "'");
            pruneOldBackups();
            log.info("Automated database backup created at {}", target);
        } catch (Exception ex) {
            log.warn("Automated database backup skipped: {}", ex.getMessage());
        }
    }

    private void pruneOldBackups() throws IOException {
        try (Stream<Path> files = Files.list(backupDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().endsWith(".zip"))
                    .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                    .toList();
            for (int i = MAX_RETAINED_BACKUPS; i < sorted.size(); i++) {
                Files.deleteIfExists(sorted.get(i));
            }
        }
    }
}
