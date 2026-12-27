package com.paperreader.term.mapper;
import com.paperreader.term.entity.Term;
import org.apache.ibatis.annotations.*;
@Mapper
public interface TermMapper {
    String COLUMNS="id,user_id,paper_id,term,definition,created_at,updated_at";
    @Insert("INSERT INTO terms (user_id,paper_id,term,definition,created_at,updated_at) VALUES (#{userId},#{paperId},#{term},#{definition},#{createdAt},#{updatedAt})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert(Term term);
    @Select("SELECT "+COLUMNS+" FROM terms WHERE id=#{id} AND user_id=#{userId}")
    Term findOwned(@Param("id") long id,@Param("userId") long userId);
    @Select("<script>SELECT "+COLUMNS+" FROM terms WHERE paper_id=#{paperId} AND user_id=#{userId}"
        + "<if test='q != null'> AND (term LIKE CONCAT('%',#{q},'%') OR definition LIKE CONCAT('%',#{q},'%'))</if>"
        + " ORDER BY term ASC,id ASC LIMIT #{limit} OFFSET #{offset}</script>")
    java.util.List<Term> list(@Param("paperId") long paperId,@Param("userId") long userId,@Param("q") String q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("<script>SELECT COUNT(*) FROM terms WHERE paper_id=#{paperId} AND user_id=#{userId}"
        + "<if test='q != null'> AND (term LIKE CONCAT('%',#{q},'%') OR definition LIKE CONCAT('%',#{q},'%'))</if></script>")
    long count(@Param("paperId") long paperId,@Param("userId") long userId,@Param("q") String q);
    @Update("UPDATE terms SET term=COALESCE(#{body.term},term),definition=COALESCE(#{body.definition},definition),updated_at=#{now} WHERE id=#{id} AND user_id=#{userId}")
    int update(@Param("id") long id,@Param("userId") long userId,@Param("body") com.paperreader.term.dto.request.UpdateTermRequest body,@Param("now") java.time.LocalDateTime now);
    @Delete("DELETE FROM terms WHERE id=#{id} AND user_id=#{userId}")
    int delete(@Param("id") long id,@Param("userId") long userId);
}
