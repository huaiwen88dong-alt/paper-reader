package com.paperreader.group.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.group.entity.*;
import com.paperreader.group.dto.request.*;
import com.paperreader.group.dto.response.*;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;
import java.time.*;
import java.util.Locale;
@Service
public class GroupService {
    private final GroupMapper groups;
    private final UserMapper users;
    private final AuthService auth;
    public GroupService(GroupMapper groups,UserMapper users,AuthService auth){this.groups=groups;this.users=users;this.auth=auth;}
    @Transactional
    public GroupResponse create(String userId,CreateGroupRequest body){
        auth.currentUser(userId);long uid=id(userId);
        if(body.name()==null||body.name().isBlank()||body.name().length()>100||(body.description()!=null&&body.description().length()>1000)) throw error(400,40001,"课题组参数不合法");
        var group=new ResearchGroup();group.name=body.name();group.description=body.description();group.createdBy=uid;group.createdAt=LocalDateTime.now(ZoneOffset.UTC);
        groups.insert(group);groups.insertMember(new GroupMember(group.id,uid,"MENTOR",group.createdAt));
        return response(group,"MENTOR");
    }
    public PageResult<GroupResponse> list(String userId,int page,int size){
        auth.currentUser(userId);validatePage(page,size);long uid=id(userId);
        return new PageResult<>(groups.list(uid,((long)page-1)*size,size),page,size,groups.count(uid));
    }
    public GroupResponse detail(String userId,String groupId){
        var member=membership(userId,groupId);var group=groups.find(member.groupId());
        if(group==null)throw error(404,40401,"课题组不存在");return response(group,member.role());
    }
    public PageResult<MemberResponse> members(String userId,String groupId,int page,int size){
        var member=membership(userId,groupId);validatePage(page,size);
        return new PageResult<>(groups.members(member.groupId(),((long)page-1)*size,size),page,size,groups.countMembers(member.groupId()));
    }
    @Transactional
    public MemberResponse addMember(String userId,String groupId,AddMemberRequest body){
        var mentor=membership(userId,groupId);
        if(!"MENTOR".equals(mentor.role()))throw error(403,40301,"仅组内导师可添加成员");
        if(body.role()!=null&&!"STUDENT".equals(body.role()))throw error(400,40001,"只能添加学生");
        if(body.username()==null||!body.username().matches("[A-Za-z0-9_]{3,32}"))throw error(400,40001,"用户名不合法");
        var user=users.findByUsername(body.username().toLowerCase(Locale.ROOT));
        if(user==null)throw error(404,40401,"账号不存在");
        if(groups.membership(mentor.groupId(),user.id())!=null)throw error(409,40901,"成员已存在");
        var now=LocalDateTime.now(ZoneOffset.UTC);
        try{groups.insertMember(new GroupMember(mentor.groupId(),user.id(),"STUDENT",now));}
        catch(DuplicateKeyException ex){throw error(409,40901,"成员已存在");}
        return new MemberResponse(user.id().toString(),user.username(),user.displayName(),"STUDENT",now.toInstant(ZoneOffset.UTC));
    }
    private GroupMember membership(String userId,String groupId){
        auth.currentUser(userId);var member=groups.membership(id(groupId),id(userId));
        if(member==null)throw error(404,40401,"课题组不存在");return member;
    }
    private GroupResponse response(ResearchGroup g,String role){return new GroupResponse(g.id.toString(),g.name,g.description,role,g.createdAt.toInstant(ZoneOffset.UTC));}
    private void validatePage(int page,int size){if(page<1||size<1||size>100)throw error(400,40001,"分页不合法");}
    private long id(String text){try{long n=Long.parseLong(text);if(n<=0)throw new NumberFormatException();return n;}catch(NumberFormatException ex){throw error(400,40001,"ID不合法");}}
    private BusinessException error(int status,int code,String message){return new BusinessException(HttpStatus.valueOf(status),code,message);}
}
