package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.model.ImportConflictPolicy;
import com.amane.domain.model.MalExportFormat;
import com.amane.domain.model.MalImportReport;
import com.amane.domain.port.in.tracker.ExportMalListUseCase;
import com.amane.domain.port.in.tracker.ExportMalListUseCase.ExportedMalList;
import com.amane.domain.port.in.tracker.ImportMalListUseCase;
import com.amane.domain.port.in.tracker.ImportMalListUseCase.ImportMalCommand;
import com.amane.infrastructure.adapter.in.web.exception.InvalidRequestException;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST adapter for MyAnimeList import/export endpoints (F-IMP-001..002, ADR-011).
 */
@RestController
@RequestMapping("/api/v1")
public class MalListTransferController {

    private final ImportMalListUseCase importMalListUseCase;
    private final ExportMalListUseCase exportMalListUseCase;

    public MalListTransferController(
            ImportMalListUseCase importMalListUseCase,
            ExportMalListUseCase exportMalListUseCase
    ) {
        this.importMalListUseCase = importMalListUseCase;
        this.exportMalListUseCase = exportMalListUseCase;
    }

    @PostMapping(value = "/me/list/import/mal", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MalImportReport> importMalList(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "onConflict", required = false) ImportConflictPolicy onConflict
    ) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Unable to read uploaded import file."
            );
        }
        ImportConflictPolicy policy = onConflict == null ? ImportConflictPolicy.SKIP : onConflict;
        MalImportReport report = importMalListUseCase.importMalList(
                currentUser.userId(),
                new ImportMalCommand(file.getOriginalFilename(), file.getContentType(), content, policy)
        );
        return ResponseEntity.ok(report);
    }

    @GetMapping("/me/list/export")
    public ResponseEntity<?> exportMyAnimeList(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(value = "format", required = false) String format
    ) {
        MalExportFormat exportFormat = parseExportFormat(format);
        ExportedMalList exported = exportMalListUseCase.exportList(currentUser.userId(), exportFormat);
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + exported.filename() + "\"");
        if (exportFormat == MalExportFormat.MAL_XML) {
            headers.setContentType(MediaType.APPLICATION_XML);
            return ResponseEntity.ok().headers(headers).body(exported.bytes());
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        return ResponseEntity.ok().headers(headers).body(exported.jsonPayload());
    }

    private MalExportFormat parseExportFormat(String raw) {
        try {
            return MalExportFormat.fromQueryParam(raw);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException(
                    "INVALID_EXPORT_FORMAT",
                    "Unsupported export format. Use 'mal-xml' or 'mal-json'."
            );
        }
    }
}
