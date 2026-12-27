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
    private final com.paperreader.paper.service.PaperService papers;
    public GroupService(GroupMapper groups,UserMapper users,AuthService auth,com.paperreader.paper.service.PaperService papers){this.groups=groups;this.users=users;this.auth=auth;this.papers=papers;}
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
    @Transactional
    public GroupPaperResponse publish(String userId,String groupId,PublishPaperRequest body){
        var member=mentor(userId,groupId);long pid=id(body.paperId());
        groups.lockGroup(member.groupId());
        var paper=papers.detail(userId,body.paperId());
        if(!paper.ownerId().equals(userId))throw error(403,40301,"只能发布本人上传的论文");
        var existing=groups.publication(member.groupId(),pid);
        if(existing!=null&&existing.withdrawnAt()==null)throw error(409,40901,"论文已发布");
        var row=new GroupPaper(member.groupId(),pid,id(userId),LocalDateTime.now(ZoneOffset.UTC),null);
        try{if(existing==null)groups.publish(row);else groups.republish(row);}
        catch(DuplicateKeyException ex){throw error(409,40901,"论文已发布");}
        return new GroupPaperResponse(groupId,paper,userId,row.publishedAt().toInstant(ZoneOffset.UTC));
    }
    public PageResult<GroupPaperResponse> papers(String userId,String groupId,String q,int page,int size){
        var member=membership(userId,groupId);validatePage(page,size);
        String search=q==null||q.isBlank()?null:"%"+q.trim()+"%";
        var items=groups.papers(member.groupId(),search,((long)page-1)*size,size).stream()
                .map(row->new GroupPaperResponse(row.groupId().toString(),papers.detail(userId,row.paperId().toString()),row.publishedBy().toString(),row.publishedAt().toInstant(ZoneOffset.UTC))).toList();
        return new PageResult<>(items,page,size,groups.countPapers(member.groupId(),search));
    }
    @Transactional
    public void withdraw(String userId,String groupId,String paperId){
        var member=mentor(userId,groupId);long pid=id(paperId);groups.lockGroup(member.groupId());
        var row=groups.publication(member.groupId(),pid);
        if(row==null)throw error(404,40401,"发布记录不存在");
        if(row.withdrawnAt()==null)groups.withdraw(member.groupId(),pid,LocalDateTime.now(ZoneOffset.UTC));
    }
    public record ReadingListItem(String paperId,String title,java.util.List<ReadingListMember> members){}
    public record ReadingListMember(String userId,String displayName,Integer lastPage,String status){}
    public PageResult<ReadingListItem> readingList(String userId,String groupId,int page,int size){
        var member=membership(userId,groupId);validatePage(page,size);long gid=member.groupId();
        var papers=groups.readingListPapers(gid,((long)page-1)*size,size);
        var items=papers.stream().map(row->{
            long pid=((Number)row.get("paper_id")).longValue();
            String title=(String)row.get("title");
            var members=groups.readingListMembers(gid,pid).stream().map(m->{
                String status=m.get("status")==null?"UNREAD":(String)m.get("status");
                Integer lastPage=m.get("last_page")==null?null:((Number)m.get("last_page")).intValue();
                return new ReadingListMember(String.valueOf(((Number)m.get("user_id")).longValue()),(String)m.get("display_name"),lastPage,status);
            }).toList();
            return new ReadingListItem(Long.toString(pid),title,members);
        }).toList();
        return new PageResult<>(items,page,size,groups.countActivePapers(gid));
    }
    private GroupMember mentor(String userId,String groupId){
        var member=membership(userId,groupId);
        if(!"MENTOR".equals(member.role()))throw error(403,40301,"仅组内导师可操作论文发布");return member;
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
