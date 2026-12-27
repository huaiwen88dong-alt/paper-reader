package com.paperreader.term.controller;
import com.paperreader.term.service.TermService;
import com.paperreader.term.dto.request.*;
import com.paperreader.term.dto.response.TermResponse;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1")
public class TermController {
    private final TermService terms;
    public TermController(TermService terms){this.terms=terms;}
    @GetMapping("/papers/{paperId}/terms")
    public ApiResponse<PageResult<TermResponse>> list(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @RequestParam(required=false) String q,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){
        return ApiResponse.success(terms.list(user.getSubject(),paperId,q,page,pageSize),rid(request));
    }
    @PostMapping("/papers/{paperId}/terms")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<TermResponse> create(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,@Valid @RequestBody CreateTermRequest body,HttpServletRequest request){
        return ApiResponse.success(terms.create(user.getSubject(),paperId,body),rid(request));
    }
    @PatchMapping("/terms/{termId}")
    public ApiResponse<TermResponse> update(@AuthenticationPrincipal Jwt user,@PathVariable String termId,@Valid @RequestBody UpdateTermRequest body,HttpServletRequest request){
        return ApiResponse.success(terms.update(user.getSubject(),termId,body),rid(request));
    }
    @DeleteMapping("/terms/{termId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt user,@PathVariable String termId,HttpServletRequest request){
        terms.delete(user.getSubject(),termId);return ApiResponse.success(null,rid(request));
    }
    private String rid(HttpServletRequest request){return (String)request.getAttribute(RequestIdFilter.ATTRIBUTE);}
}
