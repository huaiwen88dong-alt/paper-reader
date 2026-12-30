package com.paperreader.note;
import com.paperreader.note.service.NoteService;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.note.entity.Note;
import com.paperreader.note.dto.request.*;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class NoteServiceTest {
    NoteMapper mapper; PaperService papers; NoteService service;
    @BeforeEach void setup(){mapper=mock(NoteMapper.class);papers=mock(PaperService.class);service=new NoteService(mapper,mock(AuthService.class),papers);}
    Note note(){Note n=new Note();n.id=3L;n.paperId=2L;n.userId=1L;n.type="GENERAL";n.content="正文";n.createdAt=LocalDateTime.now();n.updatedAt=n.createdAt;return n;}
    @Test void createsWithDefaultTypeAndGeneratedId(){
        when(mapper.insert(any())).thenAnswer(i->{Note n=i.getArgument(0);n.id=3L;return 1;});
        var result=service.create("1","2",new CreateNoteRequest(null,null,"正文",null,null));
        assertEquals("3",result.id());assertEquals("GENERAL",result.type());verify(papers).forRecord(1L,2L);
    }
    @Test void listingHistoryDoesNotRequireCurrentPaperAccess(){
        when(mapper.list(2L,1L,0L,20)).thenReturn(List.of(note()));when(mapper.count(2L,1L)).thenReturn(1L);
        assertEquals(1,service.list("1","2",1,20).total());verifyNoInteractions(papers);
    }
    @Test void cannotModifyOrDeleteOthersNotes(){
        assertEquals(40401,assertThrows(BusinessException.class,()->service.update("9","3",new UpdateNoteRequest(null,null,"新内容",null))).getCode());
        assertThrows(BusinessException.class,()->service.delete("9","3"));
        verify(mapper,never()).delete(anyLong(),anyLong());verify(mapper,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void ownerUpdatesAndDeletes(){
        when(mapper.findOwned(3L,1L)).thenReturn(note());
        var body=new UpdateNoteRequest(null,"标题",null,null);service.update("1","3",body);
        verify(mapper).update(eq(3L),eq(1L),eq(body),any());service.delete("1","3");verify(mapper).delete(3L,1L);
    }
    @Test void rejectsBadSourcePageTypeAndContent(){
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateNoteRequest(null,null,"正文",null,"99")));
        when(mapper.pageCount(2L)).thenReturn(5);
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateNoteRequest(null,null,"正文",6,null)));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateNoteRequest("READING_CARD",null,"正文",null,null)));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateNoteRequest(null,null," ",null,null)));
        verify(mapper,never()).insert(any());
    }
    @Test void inaccessiblePaperCannotCreate(){
        when(papers.forRecord(1L,2L)).thenThrow(new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,40401,"论文不存在"));
        assertThrows(BusinessException.class,()->service.create("1","2",new CreateNoteRequest(null,null,"正文",null,null)));
        verifyNoInteractions(mapper);
    }
}
