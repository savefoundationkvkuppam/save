package com.example.backend.controller;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RestController
@RequestMapping("/api/backup")
@CrossOrigin(origins = "http://localhost:5173")
public class BackupController {
    private static final Set<String> SKIP = Set.of("UploadImage");

    @PersistenceContext
    private EntityManager em;

    @GetMapping("/export")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> export(@RequestHeader(value = "X-Backup-Key", required = false) String key) {
        String expected = System.getenv("BACKUP_KEY");
        if (expected == null || expected.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Backup is switched off. Set the BACKUP_KEY environment variable on the server.");
        }
        if (key == null || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Wrong backup key.");
        }
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (EntityType<?> type : em.getMetamodel().getEntities()) {
                if (SKIP.contains(type.getName())) continue;
                List<Field> fields = new ArrayList<>();
                for (Attribute<?, ?> a : type.getAttributes()) {
                    if (a.isCollection() || a.isAssociation()) continue;
                    if (a.getName().toLowerCase().contains("password")) continue;
                    if (a.getJavaMember() instanceof Field f) {
                        f.setAccessible(true);
                        fields.add(f);
                    }
                }
                StringBuilder csv = new StringBuilder("\uFEFF");
                for (int i = 0; i < fields.size(); i++) {
                    if (i > 0) csv.append(',');
                    csv.append(cell(fields.get(i).getName()));
                }
                csv.append('\n');
                for (Object row : em.createQuery("select e from " + type.getName() + " e", type.getJavaType()).getResultList()) {
                    for (int i = 0; i < fields.size(); i++) {
                        if (i > 0) csv.append(',');
                        Object v = null;
                        try {
                            v = fields.get(i).get(row);
                        } catch (IllegalAccessException ignored) {
                        }
                        csv.append(cell(v));
                    }
                    csv.append('\n');
                }
                zip.putNextEntry(new ZipEntry(type.getName() + ".csv"));
                zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"save_backup_" + LocalDate.now() + ".zip\"")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(bytes.toByteArray());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not build the backup.");
        }
    }

    private static String cell(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v);
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
