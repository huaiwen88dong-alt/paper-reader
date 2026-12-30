package com.paperreader.paper;

import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.service.PaperProcessing;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.nio.file.Files;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaperLifecycleApiTest extends PaperApiFixture {
    @MockitoBean PaperProcessing worker;
    @MockitoBean PlatformTransactionManager manager;
    static final String PATH = "/api/v1/papers/2";

    @Test void rejectsReferencedPaperBeforeClosingIndexOrRemovingVectors() throws Exception {
        state(1,"READY","READY");
        when(papers.hasReferences(2)).thenReturn(true);
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isConflict());
        verify(papers,never()).closeIndex(anyLong(),anyLong());
        verifyNoInteractions(worker);
    }

    @Test void checksReferencesAgainAfterNetworkCall() throws Exception {
        state(1,"READY","FAILED");
        when(papers.hasReferences(2)).thenReturn(false,true);
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isConflict());
        verify(worker).removeVectors(2);
        verify(papers,never()).deleteChunks(2);
    }

    @Test void parseFailureWithoutChunksNeedsNoVectorCleanup() throws Exception {
        state(1,"FAILED","PENDING");
        when(papers.deleteOwned(2,1)).thenReturn(1);
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isOk());
        verifyNoInteractions(worker);
    }

    @Test void mapperBindsBothCompensationStatements() {
        var config = new org.apache.ibatis.session.Configuration();
        var type = com.paperreader.paper.mapper.PaperMapper.class;
        config.addMapper(type);
        var statement = config.getMappedStatement(type.getName()+".failSubmission");
        for (boolean parse : new boolean[]{true,false}) {
            String sql = statement.getBoundSql(java.util.Map.of("parse",parse,"id",2L,"version",7)).getSql();
            assertTrue(sql.contains(parse ? "parse_status='FAILED'" : "index_status='FAILED'"));
        }
    }

    Paper state(long owner, String parse, String index) {
        var p = paper("retry.pdf");
        var result = new Paper(2L,owner,p.title(),null,null,null,p.originalFilename(),p.storageKey(),
                5,null,parse,null,index,null,7,p.createdAt(),p.updatedAt());
        when(papers.findAccessible(2L,1L)).thenReturn(result);
        when(papers.lockOwned(2L,1L)).thenReturn(result);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        return result;
    }

    @Test void protectsAllActions() throws Exception {
        state(4,"FAILED","PENDING");
        for (var request : java.util.List.of(delete(PATH),post(PATH+"/parse-retry"),post(PATH+"/index-retry"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.header("Authorization",authorization)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(worker);
    }

    @Test void retriesOriginalFileAndRejectsLostRace() throws Exception {
        state(1,"FAILED","PENDING");
        Files.writeString(directory.resolve("retry.pdf"),"%PDF-");
        when(papers.queueParse(2,1)).thenReturn(1,0);
        mvc.perform(post(PATH+"/parse-retry").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.parseStatus").value("PENDING"));
        mvc.perform(post(PATH+"/parse-retry").header("Authorization",authorization))
                .andExpect(status().isConflict());
        verify(worker).enqueue(2,7,true);
    }

    @Test void retryUsesSameIndexVersion() throws Exception {
        state(1,"READY","FAILED");
        when(papers.queueIndex(2,1,7)).thenReturn(1);
        mvc.perform(post(PATH+"/index-retry").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.indexVersion").value(7))
                .andExpect(jsonPath("$.data.indexStatus").value("PENDING"));
        verify(worker).enqueue(2,7,false);
        verify(papers,never()).deleteChunks(anyLong());
    }

    @Test void restoresFailureWhenQueueRejects() throws Exception {
        state(1,"READY","FAILED");
        when(papers.queueIndex(2,1,7)).thenReturn(1);
        doThrow(new IllegalStateException()).when(worker).enqueue(2,7,false);
        mvc.perform(post(PATH+"/index-retry").header("Authorization",authorization))
                .andExpect(status().isInternalServerError());
        verify(papers).failSubmission(2,7,false);
    }

    @Test void refusesWrongStatesAndHistory() throws Exception {
        state(1,"READY","READY");
        for (String stage : java.util.List.of("parse","index"))
            mvc.perform(post(PATH+"/"+stage+"-retry").header("Authorization",authorization))
                    .andExpect(status().isConflict());
        when(papers.hasReferences(2)).thenReturn(true);
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isConflict());
        when(papers.hasReferences(2)).thenReturn(false);
        state(1,"READY","INDEXING");
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isConflict());
        verifyNoInteractions(worker);
    }

    @Test void cleansInOrder() throws Exception {
        var failed = state(1,"READY","FAILED");
        var ready = state(1,"READY","READY");
        when(papers.lockOwned(2,1)).thenReturn(ready,failed);
        when(papers.closeIndex(2,1)).thenReturn(1);
        when(papers.deleteOwned(2,1)).thenReturn(1);
        var file = Files.writeString(directory.resolve("retry.pdf"),"%PDF-");
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isOk());
        var order = inOrder(papers,worker,manager);
        order.verify(papers).closeIndex(2,1);
        order.verify(manager).commit(any());
        order.verify(worker).removeVectors(2);
        order.verify(papers).deleteChunks(2);
        order.verify(papers).deletePages(2);
        order.verify(papers).deleteOwned(2,1);
        order.verify(manager).commit(any());
        assertFalse(Files.exists(file));
    }

    @Test void vectorFailurePreservesSource() throws Exception {
        state(1,"READY","READY");
        when(papers.closeIndex(2,1)).thenReturn(1);
        var file = Files.writeString(directory.resolve("retry.pdf"),"%PDF-");
        doThrow(new IllegalStateException()).when(worker).removeVectors(2);
        mvc.perform(delete(PATH).header("Authorization",authorization)).andExpect(status().isInternalServerError());
        verify(papers,never()).deleteChunks(anyLong());
        verify(worker).removeVectors(2);
        assertTrue(Files.exists(file));
    }
}
