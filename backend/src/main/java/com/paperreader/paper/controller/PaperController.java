package com.paperreader.paper.controller;
import com.paperreader.paper.service.PaperService;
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
    public PaperController(PaperService papers) { this.papers=papers; }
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
