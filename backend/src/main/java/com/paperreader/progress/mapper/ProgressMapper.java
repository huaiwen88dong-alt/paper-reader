package com.paperreader.progress.mapper;
import com.paperreader.progress.entity.Progress;
import org.apache.ibatis.annotations.*;
@Mapper
public interface ProgressMapper {
    @Select("SELECT user_id,paper_id,last_page,status,updated_at FROM reading_progress WHERE user_id=#{userId} AND paper_id=#{paperId}")
    Progress find(@Param("userId") long userId, @Param("paperId") long paperId);
    @Insert("INSERT INTO reading_progress (user_id,paper_id,last_page,status,updated_at) VALUES (#{userId},#{paperId},#{lastPage},#{status},#{updatedAt}) ON DUPLICATE KEY UPDATE last_page=#{lastPage},status=#{status},updated_at=#{updatedAt}")
    int upsert(Progress progress);
}
