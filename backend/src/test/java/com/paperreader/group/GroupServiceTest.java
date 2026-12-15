package com.paperreader.group;
import com.paperreader.group.service.GroupService;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.group.entity.*;
import com.paperreader.group.dto.request.*;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.auth.entity.User;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class GroupServiceTest {
    GroupMapper mapper;UserMapper users;GroupService service;
    @BeforeEach void setup(){mapper=mock(GroupMapper.class);users=mock(UserMapper.class);service=new GroupService(mapper,users,mock(AuthService.class),mock(com.paperreader.paper.service.PaperService.class));}
    void mentor(){when(mapper.membership(2L,1L)).thenReturn(new GroupMember(2L,1L,"MENTOR",LocalDateTime.now()));}
    void student(){when(mapper.membership(2L,3L)).thenReturn(new GroupMember(2L,3L,"STUDENT",LocalDateTime.now()));}
    void target(){when(users.findByUsername("student")).thenReturn(new User(3L,"student","hash","学生",LocalDateTime.now()));}
    @Test void createsMentorWithGroup(){
        when(mapper.insert(any())).thenAnswer(i->{ResearchGroup g=i.getArgument(0);g.id=2L;return 1;});
        var result=service.create("1",new CreateGroupRequest("研究组",null));
        assertEquals("2",result.id());assertEquals("MENTOR",result.myRole());
        verify(mapper).insertMember(argThat(m->m.groupId()==2L&&m.userId()==1L&&m.role().equals("MENTOR")));
    }
    @Test void nonmembersCannotRead(){assertThrows(BusinessException.class,()->service.detail("9","2"));assertThrows(BusinessException.class,()->service.members("9","2",1,20));}
    @Test void studentsCannotAddMembers(){student();assertEquals(40301,assertThrows(BusinessException.class,()->service.addMember("3","2",new AddMemberRequest("student",null))).getCode());verifyNoInteractions(users);}
    @Test void mentorAddsExistingStudent(){mentor();target();assertEquals("STUDENT",service.addMember("1","2",new AddMemberRequest("Student",null)).role());}
    @Test void duplicateAndRaceAreConflicts(){
        mentor();target();when(mapper.membership(2L,3L)).thenReturn(new GroupMember(2L,3L,"STUDENT",LocalDateTime.now()));
        assertEquals(40901,assertThrows(BusinessException.class,()->service.addMember("1","2",new AddMemberRequest("student",null))).getCode());
        when(mapper.membership(2L,3L)).thenReturn(null);when(mapper.insertMember(any())).thenThrow(new org.springframework.dao.DuplicateKeyException("duplicate"));
        assertEquals(40901,assertThrows(BusinessException.class,()->service.addMember("1","2",new AddMemberRequest("student",null))).getCode());
    }
    @Test void rejectsMentorRoleMissingUserAndBadPage(){
        mentor();assertThrows(BusinessException.class,()->service.addMember("1","2",new AddMemberRequest("student","MENTOR")));
        assertEquals(40401,assertThrows(BusinessException.class,()->service.addMember("1","2",new AddMemberRequest("student",null))).getCode());
        assertThrows(BusinessException.class,()->service.list("1",0,20));
        when(mapper.list(1L,0L,20)).thenReturn(List.of());assertTrue(service.list("1",1,20).items().isEmpty());
    }
    @Test void creationFailureRollsBackThroughTransactionalProxy(){
        var manager=new org.springframework.transaction.support.AbstractPlatformTransactionManager(){
            protected Object doGetTransaction(){return new Object();}
            protected void doBegin(Object tx,org.springframework.transaction.TransactionDefinition def){}
            protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status){fail("must roll back");}
            protected void doRollback(org.springframework.transaction.support.DefaultTransactionStatus status){rolledBack=true;}
            boolean rolledBack;
        };
        var factory=new org.springframework.aop.framework.ProxyFactory(service);
        factory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(manager,new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        when(mapper.insert(any())).thenAnswer(i->{ResearchGroup g=i.getArgument(0);g.id=2L;return 1;});
        when(mapper.insertMember(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("failed"));
        var proxy=(GroupService)factory.getProxy();
        assertThrows(org.springframework.dao.DataAccessException.class,()->proxy.create("1",new CreateGroupRequest("组",null)));
        assertTrue(manager.rolledBack);
    }
}
