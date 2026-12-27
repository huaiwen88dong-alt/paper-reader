package com.paperreader.annotation.controller;
import com.paperreader.annotation.service.AnnotationService;
import com.paperreader.annotation.dto.request.*;
import com.paperreader.annotation.dto.response.AnnotationResponse;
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
public class AnnotationController {
    private final AnnotationService annotations;
    public AnnotationController(AnnotationService annotations){this.annotations=annotations;}
    @GetMapping("/papers/{paperId}/annotations")
    public ApiResponse<PageResult<AnnotationResponse>> list(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){
        return ApiResponse.success(annotations.list(user.getSubject(),paperId,page,pageSize),rid(request));
    }
    @PostMapping("/papers/{paperId}/annotations")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<AnnotationResponse> create(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,@Valid @RequestBody CreateAnnotationRequest body,HttpServletRequest request){
        return ApiResponse.success(annotations.create(user.getSubject(),paperId,body),rid(request));
    }
    @PatchMapping("/annotations/{annotationId}")
    public ApiResponse<AnnotationResponse> update(@AuthenticationPrincipal Jwt user,@PathVariable String annotationId,@Valid @RequestBody UpdateAnnotationRequest body,HttpServletRequest request){
        return ApiResponse.success(annotations.update(user.getSubject(),annotationId,body),rid(request));
    }
    @DeleteMapping("/annotations/{annotationId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt user,@PathVariable String annotationId,HttpServletRequest request){
        annotations.delete(user.getSubject(),annotationId);return ApiResponse.success(null,rid(request));
    }
    private String rid(HttpServletRequest request){return (String)request.getAttribute(RequestIdFilter.ATTRIBUTE);}
}
