package com.paperreader.paper.dto.response;
import com.paperreader.paper.entity.Paper;
public record PaperStatusResponse(String parseStatus,Integer pageCount,String parseError,
                                  String indexStatus,String indexError,int indexVersion) {
    public static PaperStatusResponse from(Paper p) {
        return new PaperStatusResponse(p.parseStatus(),p.pageCount(),p.parseError(),p.indexStatus(),p.indexError(),p.indexVersion());
    }
}
