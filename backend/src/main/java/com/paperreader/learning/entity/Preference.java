package com.paperreader.learning.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。tags 为 JSON 数组文本，转换由服务层负责。 */
public class Preference {
    public Long userId, paperId;
    public boolean favorite;
    public String tags;
    public LocalDateTime updatedAt;
}
