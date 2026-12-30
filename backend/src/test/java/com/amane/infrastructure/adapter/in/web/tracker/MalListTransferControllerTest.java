package com.amane.infrastructure.adapter.in.web.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.ImportConflictPolicy;
import com.amane.domain.model.MalImportAdjustment;
import com.amane.domain.model.MalImportReport;
import com.amane.domain.model.MalImportRowError;
import com.amane.domain.model.PortableAnimeListExport;
import com.amane.domain.model.PortableAnimeListItem;
import com.amane.domain.model.User;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.tracker.ExportMalListUseCase;
import com.amane.domain.port.in.tracker.ExportMalListUseCase.ExportedMalList;
import com.amane.domain.port.in.tracker.ImportMalListUseCase;
import com.amane.domain.port.in.tracker.ImportMalListUseCase.ImportMalCommand;
import com.amane.domain.port.out.ClockPort;
import com.amane.infrastructure.adapter.in.web.exception.GlobalExceptionHandler;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.config.SecurityConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MockMvc tests for POST /api/v1/me/list/import/mal and GET /api/v1/me/list/export
 * (T-035, F-IMP-001..002, ADR-011).
 */
@WebMvcTest(controllers = MalListTransferController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class MalListTransferControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-30T03:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ImportMalListUseCase importMalListUseCase;

    @MockitoBean
    private ExportMalListUseCase exportMalListUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID userId;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
        userId = UUID.randomUUID();
        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);
    }

    @Test
    void importsMultipartFileWithDefaultSkipPolicyAndReturnsDetailedReport() throws Exception {
        MalImportReport report = new MalImportReport(
                3, 2, 0, 1, 1, 1,
                List.of(new MalImportAdjustment("1", "Airing Show", "RN-040", "Adjusted to WATCHING")),
                List.of(new MalImportRowError(4, "9", "Broken Row", "Invalid row"))
        );
        when(importMalListUseCase.importMalList(eq(userId), any(ImportMalCommand.class))).thenReturn(report);
        byte[] fileContent = "<myanimelist/>".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "animelist.xml", "application/xml", fileContent);

        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .file(file)
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProcessed").value(3))
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.skippedExisting").value(1))
                .andExpect(jsonPath("$.unlinkedStubsCreated").value(1))
                .andExpect(jsonPath("$.adjustments[0].ruleCode").value("RN-040"))
                .andExpect(jsonPath("$.errors[0].rowNumber").value(4));

        ArgumentCaptor<ImportMalCommand> commandCaptor = ArgumentCaptor.forClass(ImportMalCommand.class);
        verify(importMalListUseCase).importMalList(eq(userId), commandCaptor.capture());
        ImportMalCommand command = commandCaptor.getValue();
        assertThat(command.filename()).isEqualTo("animelist.xml");
        assertThat(command.contentType()).isEqualTo("application/xml");
        assertThat(command.content()).isEqualTo(fileContent);
        assertThat(command.onConflict()).isEqualTo(ImportConflictPolicy.SKIP);
    }

    @Test
    void importsMultipartWithOverwritePolicyAndMapsUnreadableFileTo422() throws Exception {
        when(importMalListUseCase.importMalList(eq(userId), any(ImportMalCommand.class)))
                .thenReturn(new MalImportReport(0, 0, 0, 0, 0, 0, List.of(), List.of()));
        MockMultipartFile file = new MockMultipartFile("file", "animelist.xml.gz", "application/gzip", new byte[]{1, 2});

        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .file(file)
                        .param("onConflict", "OVERWRITE")
                        .with(verifiedJwt()))
                .andExpect(status().isOk());

        ArgumentCaptor<ImportMalCommand> commandCaptor = ArgumentCaptor.forClass(ImportMalCommand.class);
        verify(importMalListUseCase).importMalList(eq(userId), commandCaptor.capture());
        assertThat(commandCaptor.getValue().onConflict()).isEqualTo(ImportConflictPolicy.OVERWRITE);

        MockMultipartFile unreadable = new MockMultipartFile("file", "broken.xml", "application/xml", new byte[0]) {
            @Override
            public byte[] getBytes() throws IOException {
                throw new IOException("disk error");
            }
        };
        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .file(unreadable)
                        .with(verifiedJwt()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_IMPORT_FORMAT"));
    }

    @Test
    void propagatesImportLimitDomainViolationAs422() throws Exception {
        when(importMalListUseCase.importMalList(eq(userId), any(ImportMalCommand.class)))
                .thenThrow(new DomainRuleViolationException("IMPORT_LIMIT_EXCEEDED", "Too many entries"));
        MockMultipartFile file = new MockMultipartFile("file", "huge.xml", "application/xml", new byte[]{1});

        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .file(file)
                        .with(verifiedJwt()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("IMPORT_LIMIT_EXCEEDED"));
    }

    @Test
    void rejectsMissingFilePartAndUnknownConflictPolicyWith400() throws Exception {
        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .with(verifiedJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        MockMultipartFile file = new MockMultipartFile("file", "animelist.xml", "application/xml", new byte[]{1});
        mockMvc.perform(multipart("/api/v1/me/list/import/mal")
                        .file(file)
                        .param("onConflict", "UNKNOWN")
                        .with(verifiedJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void exportsMalXmlWithDownloadHeadersAndDefaultsToXmlWhenFormatMissing() throws Exception {
        byte[] xml = "<?xml version=\"1.0\"?><myanimelist/>".getBytes(StandardCharsets.UTF_8);
        PortableAnimeListExport payload = payload();
        when(exportMalListUseCase.exportList(userId, com.amane.domain.model.MalExportFormat.MAL_XML))
                .thenReturn(new ExportedMalList("amane-animelist.xml", "application/xml", xml, payload));

        mockMvc.perform(get("/api/v1/me/list/export")
                        .param("format", "mal-xml")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"amane-animelist.xml\""))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<myanimelist/>")));

        mockMvc.perform(get("/api/v1/me/list/export").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"amane-animelist.xml\""));
    }

    @Test
    void exportsPortableJsonWithDownloadHeaders() throws Exception {
        PortableAnimeListExport payload = payload();
        when(exportMalListUseCase.exportList(userId, com.amane.domain.model.MalExportFormat.MAL_JSON))
                .thenReturn(new ExportedMalList("amane-animelist.json", "application/json", null, payload));

        mockMvc.perform(get("/api/v1/me/list/export")
                        .param("format", "mal-json")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"amane-animelist.json\""))
                .andExpect(jsonPath("$.username").value("Sakura01"))
                .andExpect(jsonPath("$.totalEntries").value(1))
                .andExpect(jsonPath("$.items[0].canonicalTitle").value("Frieren"))
                .andExpect(jsonPath("$.items[0].externalIds.malId").value("52991"));
    }

    @Test
    void rejectsInvalidExportFormatWith400AndRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me/list/export")
                        .param("format", "csv")
                        .with(verifiedJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_EXPORT_FORMAT"));

        mockMvc.perform(get("/api/v1/me/list/export"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    private PortableAnimeListExport payload() {
        PortableAnimeListItem item = new PortableAnimeListItem(
                UUID.randomUUID(),
                "Frieren",
                AnimeFormat.TV,
                28,
                new ExternalIds("154587", "52991"),
                WatchStatus.COMPLETED,
                28,
                1,
                10,
                "Great",
                NOW
        );
        return new PortableAnimeListExport(NOW, "Sakura01", 1, List.of(item));
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
            verifiedJwt() {
        return jwt().jwt(j -> j
                .subject("sub-act")
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", "sakura@example.com")
                .claim("email_verified", true));
    }
}
