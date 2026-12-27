package com.paperreader.ai;

import com.paperreader.ai.AiData.*;
import com.paperreader.ai.rag.RagService;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@ConditionalOnProperty(name="app.ai.enabled",havingValue="true")
public class AiController {
    private final RagService rag;
    private final com.paperreader.ai.compare.CompareService compareService;
    public AiController(RagService rag,com.paperreader.ai.compare.CompareService compareService){this.rag=rag;this.compareService=compareService;}
    private <T> ApiResponse<T> ok(T result,HttpServletRequest request){return ApiResponse.success(result,(String)request.getAttribute(RequestIdFilter.ATTRIBUTE));}
    @GetMapping("/conversations")
    public ApiResponse<PageResult<Conversation>> conversations(@AuthenticationPrincipal Jwt user,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){return ok(rag.conversations(user.getSubject(),page,pageSize),request);}
    @PostMapping("/papers/{paperId}/conversation")
    public ApiResponse<Conversation> conversation(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,HttpServletRequest request){return ok(rag.conversation(user.getSubject(),paperId),request);}
    @GetMapping("/papers/{paperId}/conversations")
    public ApiResponse<PageResult<Conversation>> paperConversations(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){return ok(rag.paperConversations(user.getSubject(),paperId,page,pageSize),request);}
    @PostMapping("/papers/{paperId}/conversations")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<Conversation> createConversation(@AuthenticationPrincipal Jwt user,@PathVariable String paperId,
            @RequestBody CreateConversationRequest body,HttpServletRequest request){return ok(rag.createConversation(user.getSubject(),paperId,body.title()),request);}
    @PatchMapping("/conversations/{conversationId}")
    public ApiResponse<Conversation> renameConversation(@AuthenticationPrincipal Jwt user,@PathVariable String conversationId,
            @RequestBody RenameConversationRequest body,HttpServletRequest request){return ok(rag.renameConversation(user.getSubject(),conversationId,body.title()),request);}
    @DeleteMapping("/conversations/{conversationId}")
    public ApiResponse<Void> deleteConversation(@AuthenticationPrincipal Jwt user,@PathVariable String conversationId,HttpServletRequest request){rag.deleteConversation(user.getSubject(),conversationId);return ok(null,request);}
    @PostMapping("/papers/compare")
    public ApiResponse<CompareResult> compare(@AuthenticationPrincipal Jwt user,@RequestBody CompareRequest body,HttpServletRequest request){return ok(compareService.compare(user.getSubject(),body),request);}
    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<PageResult<Message>> history(@AuthenticationPrincipal Jwt user,@PathVariable String conversationId,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){return ok(rag.history(user.getSubject(),conversationId,page,pageSize),request);}
    @PostMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<AskResult>> ask(@AuthenticationPrincipal Jwt user,@PathVariable String conversationId,
            @RequestBody AskRequest body,HttpServletRequest request){var result=rag.ask(user.getSubject(),conversationId,body);return ResponseEntity.status(result.repeated()?200:201).body(ok(result.value(),request));}
}
