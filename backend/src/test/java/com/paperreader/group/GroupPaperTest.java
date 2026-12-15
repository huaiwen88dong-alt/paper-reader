package com.paperreader.group;
import com.paperreader.group.service.GroupService;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.group.entity.*;
import com.paperreader.group.dto.request.PublishPaperRequest;
import com.paperreader.paper.service.PaperService;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.dto.response.PaperResponse;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class GroupPaperTest {
    GroupMapper mapper;PaperService papers;GroupService service;
    @BeforeEach void setup(){mapper=mock(GroupMapper.class);papers=mock(PaperService.class);service=new GroupService(mapper,mock(UserMapper.class),mock(AuthService.class),papers);}
    void mentor(){when(mapper.membership(2L,1L)).thenReturn(new GroupMember(2L,1L,"MENTOR",LocalDateTime.now()));}
    void paper(long owner){var now=LocalDateTime.now();when(papers.detail("1","4")).thenReturn(PaperResponse.from(new Paper(4L,owner,"论文",null,null,null,"a.pdf","key",5,null,"PENDING",null,"PENDING",null,1,now,now)));}
    @Test void mentorPublishesOwnPaper(){mentor();paper(1L);assertEquals("4",service.publish("1","2",new PublishPaperRequest("4")).paper().id());verify(mapper).publish(any());}
    @Test void deniesStudentAndOtherOwners(){
        when(mapper.membership(2L,1L)).thenReturn(new GroupMember(2L,1L,"STUDENT",LocalDateTime.now()));
        assertThrows(BusinessException.class,()->service.publish("1","2",new PublishPaperRequest("4")));
        mentor();paper(9L);assertThrows(BusinessException.class,()->service.publish("1","2",new PublishPaperRequest("4")));verify(mapper,never()).publish(any());
    }
    @Test void duplicateFailsAndWithdrawnCanRepublish(){mentor();paper(1L);var now=LocalDateTime.now();
        when(mapper.publication(2L,4L)).thenReturn(new GroupPaper(2L,4L,1L,now,null));
        assertEquals(40901,assertThrows(BusinessException.class,()->service.publish("1","2",new PublishPaperRequest("4"))).getCode());
        when(mapper.publication(2L,4L)).thenReturn(new GroupPaper(2L,4L,1L,now,now));service.publish("1","2",new PublishPaperRequest("4"));verify(mapper).republish(any());
    }
    @Test void withdrawalOnlyUpdatesPublication(){mentor();when(mapper.publication(2L,4L)).thenReturn(new GroupPaper(2L,4L,1L,LocalDateTime.now(),null));
        service.withdraw("1","2","4");verify(mapper).withdraw(eq(2L),eq(4L),any());verifyNoInteractions(papers);
    }
    @Test void listChecksMembershipAndPaging(){
        assertThrows(BusinessException.class,()->service.papers("1","2",null,1,20));mentor();
        when(mapper.papers(2L,null,0L,20)).thenReturn(List.of());assertTrue(service.papers("1","2",null,1,20).items().isEmpty());
        assertThrows(BusinessException.class,()->service.papers("1","2",null,1,101));
    }
}
