package com.paperreader.annotation.mapper;
import com.paperreader.annotation.entity.Annotation;
import org.apache.ibatis.annotations.*;
@Mapper
public interface AnnotationMapper {
    String COLUMNS="id,user_id,paper_id,page_no,quote,color,content,created_at,updated_at";
    @Insert("INSERT INTO annotations (user_id,paper_id,page_no,quote,color,content,created_at,updated_at) VALUES (#{userId},#{paperId},#{pageNo},#{quote},#{color},#{content},#{createdAt},#{updatedAt})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert(Annotation annotation);
    @Select("SELECT "+COLUMNS+" FROM annotations WHERE id=#{id} AND user_id=#{userId}")
    Annotation findOwned(@Param("id") long id,@Param("userId") long userId);
    @Select("SELECT "+COLUMNS+" FROM annotations WHERE paper_id=#{paperId} AND user_id=#{userId} ORDER BY page_no ASC,id ASC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<Annotation> list(@Param("paperId") long paperId,@Param("userId") long userId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM annotations WHERE paper_id=#{paperId} AND user_id=#{userId}")
    long count(@Param("paperId") long paperId,@Param("userId") long userId);
    @Update("UPDATE annotations SET content=COALESCE(#{body.content},content),color=COALESCE(#{body.color},color),page_no=COALESCE(#{body.pageNo},page_no),updated_at=#{now} WHERE id=#{id} AND user_id=#{userId}")
    int update(@Param("id") long id,@Param("userId") long userId,@Param("body") com.paperreader.annotation.dto.request.UpdateAnnotationRequest body,@Param("now") java.time.LocalDateTime now);
    @Delete("DELETE FROM annotations WHERE id=#{id} AND user_id=#{userId}")
    int delete(@Param("id") long id,@Param("userId") long userId);
}
