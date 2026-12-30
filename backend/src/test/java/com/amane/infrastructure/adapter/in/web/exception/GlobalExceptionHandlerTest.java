package com.amane.infrastructure.adapter.in.web.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.QuotaExceededException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.port.out.ClockPort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

class GlobalExceptionHandlerTest {

    private static final Instant FIXED_TIME = Instant.parse("2026-12-26T22:00:00Z");

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ClockPort fixedClock = () -> FIXED_TIME;
        mockMvc = MockMvcBuilders.standaloneSetup(new TestErrorController())
                .setControllerAdvice(new GlobalExceptionHandler(fixedClock))
                .build();
    }

    @Test
    void mapsNotFoundToRfc9457ProblemDetail() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("USER_NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-26T22:00:00Z"))
                .andExpect(jsonPath("$.instance").value("/test/not-found"));
    }

    @Test
    void mapsConflictTo409() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_ANIME_ENTRY"));
    }

    @Test
    void mapsRuleViolationTo422() throws Exception {
        mockMvc.perform(get("/test/rule-violation"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("REWATCH_NOT_ALLOWED"));
    }

    @Test
    void mapsAccessDeniedTo403() throws Exception {
        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ONBOARDING_REQUIRED"));
    }

    @Test
    void mapsQuotaExceededTo429WithRetryAfterHeader() throws Exception {
        mockMvc.perform(get("/test/quota"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "45"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void mapsValidationErrorsTo400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.username").exists());
    }

    @Test
    void sanitizesUnexpected500WithoutLeakingInternalDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.detail", not(containsString("SELECT * FROM users"))));
    }

    @Test
    void mapsInvalidRequestAndTypeMismatchTo400() throws Exception {
        mockMvc.perform(get("/test/invalid-request"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_EXPORT_FORMAT"));

        mockMvc.perform(get("/test/type-mismatch").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void mapsMissingMultipartPartTo400AndUploadTooLargeTo422() throws Exception {
        mockMvc.perform(multipart("/test/multipart"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/test/upload-too-large"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("IMPORT_FILE_TOO_LARGE"));
    }

    @RestController
    static class TestErrorController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "User does not exist");
        }

        @GetMapping("/test/conflict")
        void conflict() {
            throw new ConflictException("DUPLICATE_ANIME_ENTRY", "Anime already in list");
        }

        @GetMapping("/test/rule-violation")
        void ruleViolation() {
            throw new DomainRuleViolationException("REWATCH_NOT_ALLOWED", "Rewatch disabled for airing anime");
        }

        @GetMapping("/test/forbidden")
        void forbidden() {
            throw new AccessDeniedDomainException("ONBOARDING_REQUIRED", "Complete onboarding first");
        }

        @GetMapping("/test/quota")
        void quota() {
            throw new QuotaExceededException("RATE_LIMIT_EXCEEDED", "Too many requests", 45);
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody SamplePayload payload) {
            // validation trigger
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("SQL error: SELECT * FROM users failed");
        }

        @GetMapping("/test/invalid-request")
        void invalidRequest() {
            throw new InvalidRequestException("INVALID_EXPORT_FORMAT", "Unsupported export format");
        }

        @GetMapping("/test/type-mismatch")
        void typeMismatch(@RequestParam int page) {
            // parameter binding trigger
        }

        @PostMapping(value = "/test/multipart", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        void multipart(@RequestPart("file") MultipartFile file) {
            // multipart part resolution trigger
        }

        @GetMapping("/test/upload-too-large")
        void uploadTooLarge() {
            throw new MaxUploadSizeExceededException(5 * 1024 * 1024);
        }
    }

    record SamplePayload(@NotBlank String username) {}
}
