package com.paperreader.progress.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Progress {
    public Long userId, paperId;
    public Integer lastPage;
    public String status;
    public LocalDateTime updatedAt;
}
