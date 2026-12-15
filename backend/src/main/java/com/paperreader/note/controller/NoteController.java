package com.paperreader.note.controller;
import com.paperreader.note.service.NoteService;
import com.paperreader.note.dto.request.*;
import com.paperreader.note.dto.response.NoteResponse;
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
public class NoteController {
    private final NoteService notes;
    public NoteController(NoteService notes){this.notes=notes;}
    @PostMapping("/papers/{paperId}/notes")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<NoteResponse> create(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,@Valid @RequestBody CreateNoteRequest body,HttpServletRequest request){
        return ApiResponse.success(notes.create(user.getSubject(),paperId,body),rid(request));
    }
    @GetMapping("/papers/{paperId}/notes")
    public ApiResponse<PageResult<NoteResponse>> list(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){
        return ApiResponse.success(notes.list(user.getSubject(),paperId,page,pageSize),rid(request));
    }
    @PatchMapping("/notes/{noteId}")
    public ApiResponse<NoteResponse> update(@AuthenticationPrincipal Jwt user,@PathVariable String noteId,@Valid @RequestBody UpdateNoteRequest body,HttpServletRequest request){
        return ApiResponse.success(notes.update(user.getSubject(),noteId,body),rid(request));
    }
    @DeleteMapping("/notes/{noteId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt user,@PathVariable String noteId,HttpServletRequest request){
        notes.delete(user.getSubject(),noteId);return ApiResponse.success(null,rid(request));
    }
    private String rid(HttpServletRequest request){return (String)request.getAttribute(RequestIdFilter.ATTRIBUTE);}
}
