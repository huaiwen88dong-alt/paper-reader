package com.paperreader.learning.controller;
import com.paperreader.learning.service.QuestionService;
import com.paperreader.learning.service.PreferenceService;
import com.paperreader.learning.service.ExportService;
import com.paperreader.learning.dto.request.*;
import com.paperreader.learning.dto.response.*;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1")
public class LearningController {
    private final QuestionService questions;
    private final PreferenceService preferences;
    private final ExportService export;
    public LearningController(QuestionService questions, PreferenceService preferences, ExportService export) {
        this.questions = questions; this.preferences = preferences; this.export = export;
    }
    @PostMapping("/papers/{paperId}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<QuestionResponse> createQuestion(@AuthenticationPrincipal Jwt user, @PathVariable String paperId, @Valid @RequestBody CreateQuestionRequest body, HttpServletRequest request) {
        return ApiResponse.success(questions.create(user.getSubject(), paperId, body), rid(request));
    }
    @GetMapping("/papers/{paperId}/questions")
    public ApiResponse<PageResult<QuestionResponse>> listQuestions(@AuthenticationPrincipal Jwt user, @PathVariable String paperId,
            @RequestParam(required=false) String status, @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int pageSize, HttpServletRequest request) {
        return ApiResponse.success(questions.list(user.getSubject(), paperId, status, page, pageSize), rid(request));
    }
    @PatchMapping("/questions/{questionId}")
    public ApiResponse<QuestionResponse> updateQuestion(@AuthenticationPrincipal Jwt user, @PathVariable String questionId, @Valid @RequestBody UpdateQuestionRequest body, HttpServletRequest request) {
        return ApiResponse.success(questions.update(user.getSubject(), questionId, body), rid(request));
    }
    @DeleteMapping("/questions/{questionId}")
    public ApiResponse<Void> deleteQuestion(@AuthenticationPrincipal Jwt user, @PathVariable String questionId, HttpServletRequest request) {
        questions.delete(user.getSubject(), questionId);
        return ApiResponse.success(null, rid(request));
    }
    @GetMapping("/papers/{paperId}/preference")
    public ApiResponse<PreferenceResponse> getPreference(@AuthenticationPrincipal Jwt user, @PathVariable String paperId, HttpServletRequest request) {
        return ApiResponse.success(preferences.get(user.getSubject(), paperId), rid(request));
    }
    @PutMapping("/papers/{paperId}/preference")
    public ApiResponse<PreferenceResponse> savePreference(@AuthenticationPrincipal Jwt user, @PathVariable String paperId, @Valid @RequestBody UpdatePreferenceRequest body, HttpServletRequest request) {
        return ApiResponse.success(preferences.save(user.getSubject(), paperId, body), rid(request));
    }
    @GetMapping("/papers/{paperId}/reading-export")
    public ResponseEntity<String> exportReading(@AuthenticationPrincipal Jwt user, @PathVariable String paperId) {
        var result = export.export(user.getSubject(), paperId);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .header("Content-Disposition", ContentDisposition.attachment().filename(result.filename(), StandardCharsets.UTF_8).build().toString())
                .header("Cache-Control", "private, no-store")
                .body(result.markdown());
    }
    private String rid(HttpServletRequest request) { return (String) request.getAttribute(RequestIdFilter.ATTRIBUTE); }
}
