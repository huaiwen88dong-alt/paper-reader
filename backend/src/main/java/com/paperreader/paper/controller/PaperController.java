package com.paperreader.paper.controller;
import com.paperreader.paper.service.PaperService;
import com.paperreader.paper.service.PaperLifecycleService;
import com.paperreader.paper.dto.response.PaperResponse;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
@RestController
@RequestMapping("/api/v1/papers")
public class PaperController {
    private final PaperService papers;
    private final PaperLifecycleService lifecycle;
    public PaperController(PaperService papers, PaperLifecycleService lifecycle) {
        this.papers=papers;
        this.lifecycle=lifecycle;
    }

    @PostMapping("/{paperId}/parse-retry")
    public ApiResponse<PaperLifecycleService.ParseRetry> retryParse(@AuthenticationPrincipal Jwt user,
            @PathVariable String paperId, HttpServletRequest request) {
        return ApiResponse.success(lifecycle.retryParse(user.getSubject(), paperId),
                (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }

    @PostMapping("/{paperId}/index-retry")
    public ApiResponse<PaperLifecycleService.IndexRetry> retryIndex(@AuthenticationPrincipal Jwt user,
            @PathVariable String paperId, HttpServletRequest request) {
        return ApiResponse.success(lifecycle.retryIndex(user.getSubject(), paperId),
                (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }

    @DeleteMapping("/{paperId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt user,
            @PathVariable String paperId, HttpServletRequest request) {
        lifecycle.delete(user.getSubject(), paperId);
        return ApiResponse.success(null, (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @GetMapping
    public ApiResponse<com.paperreader.common.page.PageResult<PaperResponse>> list(@AuthenticationPrincipal Jwt user,
            @RequestParam(required=false) String q, @RequestParam(defaultValue="all") String scope,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int pageSize, HttpServletRequest request) {
        return ApiResponse.success(papers.list(user.getSubject(),q,scope,page,pageSize),(String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @GetMapping("/{paperId}")
    public ApiResponse<PaperResponse> detail(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,HttpServletRequest request) {
        return ApiResponse.success(papers.detail(user.getSubject(),paperId),(String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @PatchMapping("/{paperId}")
    public ApiResponse<PaperResponse> update(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @jakarta.validation.Valid @RequestBody com.paperreader.paper.dto.request.UpdatePaperRequest body,HttpServletRequest request) {
        return ApiResponse.success(papers.update(user.getSubject(),paperId,body),(String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @GetMapping("/{paperId}/parse-status")
    public ApiResponse<com.paperreader.paper.dto.response.PaperStatusResponse> status(@AuthenticationPrincipal Jwt user,
            @PathVariable String paperId,HttpServletRequest request) {
        return ApiResponse.success(papers.status(user.getSubject(),paperId),(String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @GetMapping("/{paperId}/file")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> file(@AuthenticationPrincipal Jwt user,@PathVariable String paperId) {
        var pdf=papers.file(user.getSubject(),paperId);
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .contentLength(pdf.size())
                .header("Content-Disposition",org.springframework.http.ContentDisposition.inline().filename(pdf.filename(),java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header("Cache-Control","private, no-store")
                .header("X-Content-Type-Options","nosniff")
                .body(pdf.resource());
    }
    @PostMapping(consumes="multipart/form-data")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<PaperResponse> upload(@AuthenticationPrincipal Jwt user,
            @RequestParam MultipartFile file, @RequestParam String title,
            @RequestParam(required=false) String authors, @RequestParam(required=false) String abstractText,
            @RequestParam(required=false) String keywords, HttpServletRequest request) {
        return ApiResponse.success(papers.upload(user.getSubject(),file,title,authors,abstractText,keywords),
                (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
}
