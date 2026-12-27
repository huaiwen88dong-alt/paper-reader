package com.paperreader.term;
import com.paperreader.term.service.TermService;
import com.paperreader.term.mapper.TermMapper;
import com.paperreader.term.entity.Term;
import com.paperreader.term.dto.request.*;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class TermServiceTest {
    TermMapper mapper; PaperService papers; TermService service;
    @BeforeEach void setup(){mapper=mock(TermMapper.class);papers=mock(PaperService.class);service=new TermService(mapper,mock(AuthService.class),papers);}
    Term term(){Term t=new Term();t.id=3L;t.paperId=2L;t.userId=1L;t.term="术语";t.definition="释义";t.createdAt=LocalDateTime.now();t.updatedAt=t.createdAt;return t;}
    @Test void createsWithGeneratedIdAndRequiresPaperAccess(){
        when(mapper.insert(any())).thenAnswer(i->{Term t=i.getArgument(0);t.id=3L;return 1;});
        var result=service.create("1","2",new CreateTermRequest("术语","释义"));
        assertEquals("3",result.id());assertEquals("术语",result.term());verify(papers).detail("1","2");
    }
    @Test void listingDoesNotRequireCurrentPaperAccess(){
        when(mapper.list(2L,1L,null,0L,20)).thenReturn(List.of(term()));when(mapper.count(2L,1L,null)).thenReturn(1L);
        assertEquals(1,service.list("1","2",null,1,20).total());verifyNoInteractions(papers);
    }
    @Test void cannotModifyOrDeleteOthersTerms(){
        assertEquals(40401,assertThrows(BusinessException.class,()->service.update("9","3",new UpdateTermRequest("新术语",null))).getCode());
        assertThrows(BusinessException.class,()->service.delete("9","3"));
        verify(mapper,never()).delete(anyLong(),anyLong());verify(mapper,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void ownerUpdatesAndDeletes(){
        when(mapper.findOwned(3L,1L)).thenReturn(term());
        var body=new UpdateTermRequest("新术语",null);service.update("1","3",body);
        verify(mapper).update(eq(3L),eq(1L),eq(body),any());service.delete("1","3");verify(mapper).delete(3L,1L);
    }
    @Test void rejectsInvalidTermAndDefinition(){
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateTermRequest(" ","释义")));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateTermRequest("a".repeat(201),"释义")));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateTermRequest("术语"," ")));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateTermRequest("术语","a".repeat(10001))));
        verify(mapper,never()).insert(any());
    }
    @Test void inaccessiblePaperCannotCreate(){
        when(papers.detail("1","2")).thenThrow(new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,40401,"论文不存在"));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateTermRequest("术语","释义")));
        verifyNoInteractions(mapper);
    }
}
