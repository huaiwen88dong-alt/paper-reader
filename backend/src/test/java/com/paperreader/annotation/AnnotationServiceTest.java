package com.paperreader.annotation;
import com.paperreader.annotation.service.AnnotationService;
import com.paperreader.annotation.mapper.AnnotationMapper;
import com.paperreader.annotation.entity.Annotation;
import com.paperreader.annotation.dto.request.*;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class AnnotationServiceTest {
    AnnotationMapper mapper; PaperService papers; AnnotationService service;
    @BeforeEach void setup(){mapper=mock(AnnotationMapper.class);papers=mock(PaperService.class);service=new AnnotationService(mapper,mock(AuthService.class),papers);}
    Annotation annotation(){Annotation a=new Annotation();a.id=3L;a.paperId=2L;a.userId=1L;a.pageNo=1;a.quote="原文";a.color="#FFD";a.content="批注内容";a.createdAt=LocalDateTime.now();a.updatedAt=a.createdAt;return a;}
    @Test void createsWithGeneratedIdAndRequiresPaperAccess(){
        when(mapper.insert(any())).thenAnswer(i->{Annotation a=i.getArgument(0);a.id=3L;return 1;});
        var result=service.create("1","2",new CreateAnnotationRequest(1,"原文","#FFD","批注内容"));
        assertEquals("3",result.id());assertEquals(1,result.pageNo());verify(papers).detail("1","2");
    }
    @Test void listingHistoryDoesNotRequireCurrentPaperAccess(){
        when(mapper.list(2L,1L,0L,20)).thenReturn(List.of(annotation()));when(mapper.count(2L,1L)).thenReturn(1L);
        assertEquals(1,service.list("1","2",1,20).total());verifyNoInteractions(papers);
    }
    @Test void cannotModifyOrDeleteOthersAnnotations(){
        assertEquals(40401,assertThrows(BusinessException.class,()->service.update("9","3",new UpdateAnnotationRequest("新内容",null,null))).getCode());
        assertThrows(BusinessException.class,()->service.delete("9","3"));
        verify(mapper,never()).delete(anyLong(),anyLong());verify(mapper,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void ownerUpdatesAndDeletes(){
        when(mapper.findOwned(3L,1L)).thenReturn(annotation());
        var body=new UpdateAnnotationRequest("新内容",null,null);service.update("1","3",body);
        verify(mapper).update(eq(3L),eq(1L),eq(body),any());service.delete("1","3");verify(mapper).delete(3L,1L);
    }
    @Test void rejectsInvalidPageNoAndContent(){
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateAnnotationRequest(0,null,null,"批注")));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateAnnotationRequest(1,null,null," ")));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateAnnotationRequest(1,null,null,null)));
        verify(mapper,never()).insert(any());
    }
    @Test void inaccessiblePaperCannotCreate(){
        when(papers.detail("1","2")).thenThrow(new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,40401,"论文不存在"));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateAnnotationRequest(1,null,null,"批注")));
        verifyNoInteractions(mapper);
    }
}
