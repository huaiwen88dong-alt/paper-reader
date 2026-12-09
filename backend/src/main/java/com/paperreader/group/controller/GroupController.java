package com.paperreader.group.controller;
import com.paperreader.group.service.GroupService;
import com.paperreader.group.dto.request.*;
import com.paperreader.group.dto.response.*;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {
    private final GroupService groups;
    public GroupController(GroupService groups){this.groups=groups;}
    @PostMapping
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<GroupResponse> create(@AuthenticationPrincipal Jwt user,@Valid @RequestBody CreateGroupRequest body,HttpServletRequest req){return ApiResponse.success(groups.create(user.getSubject(),body),rid(req));}
    @GetMapping
    public ApiResponse<PageResult<GroupResponse>> list(@AuthenticationPrincipal Jwt user,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest req){return ApiResponse.success(groups.list(user.getSubject(),page,pageSize),rid(req));}
    @GetMapping("/{groupId}")
    public ApiResponse<GroupResponse> detail(@AuthenticationPrincipal Jwt user,@PathVariable String groupId,HttpServletRequest req){return ApiResponse.success(groups.detail(user.getSubject(),groupId),rid(req));}
    @GetMapping("/{groupId}/members")
    public ApiResponse<PageResult<MemberResponse>> members(@AuthenticationPrincipal Jwt user,@PathVariable String groupId,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest req){return ApiResponse.success(groups.members(user.getSubject(),groupId,page,pageSize),rid(req));}
    @PostMapping("/{groupId}/members")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<MemberResponse> add(@AuthenticationPrincipal Jwt user,@PathVariable String groupId,@Valid @RequestBody AddMemberRequest body,HttpServletRequest req){return ApiResponse.success(groups.addMember(user.getSubject(),groupId,body),rid(req));}
    private String rid(HttpServletRequest req){return (String)req.getAttribute(RequestIdFilter.ATTRIBUTE);}
}
