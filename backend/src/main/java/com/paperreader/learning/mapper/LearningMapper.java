package com.paperreader.learning.mapper;
import com.paperreader.learning.entity.*;
import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;
@Mapper
public interface LearningMapper {
    // ---- 待解决问题 F12 ----
    @Insert("INSERT INTO learning_questions (user_id,paper_id,content,status,page_no,created_at,updated_at) VALUES (#{userId},#{paperId},#{content},'OPEN',#{pageNo},#{createdAt},#{updatedAt})")
    @Options(useGeneratedKeys=true, keyProperty="id")
    int insertQuestion(Question q);
    @Select("SELECT id,user_id,paper_id,content,status,page_no,created_at,updated_at FROM learning_questions WHERE id=#{id} AND user_id=#{userId}")
    Question findQuestion(@Param("id") long id, @Param("userId") long userId);
    @Select("<script>SELECT id,user_id,paper_id,content,status,page_no,created_at,updated_at FROM learning_questions WHERE paper_id=#{paperId} AND user_id=#{userId}<if test='status != null'> AND status=#{status}</if> ORDER BY created_at DESC,id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<Question> listQuestions(@Param("paperId") long paperId, @Param("userId") long userId, @Param("status") String status, @Param("offset") long offset, @Param("limit") int limit);
    @Select("<script>SELECT COUNT(*) FROM learning_questions WHERE paper_id=#{paperId} AND user_id=#{userId}<if test='status != null'> AND status=#{status}</if></script>")
    long countQuestions(@Param("paperId") long paperId, @Param("userId") long userId, @Param("status") String status);
    @Update("UPDATE learning_questions SET content=COALESCE(#{body.content},content),status=COALESCE(#{body.status},status),page_no=IF(#{body.pageProvided},#{body.pageNo,jdbcType=INTEGER},page_no),updated_at=#{now} WHERE id=#{id} AND user_id=#{userId}")
    int updateQuestion(@Param("id") long id, @Param("userId") long userId, @Param("body") com.paperreader.learning.dto.request.UpdateQuestionRequest body, @Param("now") java.time.LocalDateTime now);
    @Delete("DELETE FROM learning_questions WHERE id=#{id} AND user_id=#{userId}")
    int deleteQuestion(@Param("id") long id, @Param("userId") long userId);

    // ---- 收藏与标签 F14 ----
    @Select("SELECT user_id,paper_id,favorite,tags,updated_at FROM paper_preferences WHERE user_id=#{userId} AND paper_id=#{paperId}")
    Preference findPreference(@Param("userId") long userId, @Param("paperId") long paperId);
    @Insert("INSERT INTO paper_preferences (user_id,paper_id,favorite,tags,updated_at) VALUES (#{userId},#{paperId},#{favorite},#{tags},#{updatedAt}) ON DUPLICATE KEY UPDATE favorite=#{favorite},tags=#{tags},updated_at=#{updatedAt}")
    int upsertPreference(Preference p);

    // ---- 记录导出 F13 ----
    @Select("SELECT title FROM papers p WHERE p.id=#{paperId} AND " + com.paperreader.paper.mapper.PaperMapper.ACCESS)
    String paperTitle(@Param("paperId") long paperId, @Param("userId") long userId);
    @Select("SELECT type,title,content,page_no,updated_at FROM notes WHERE paper_id=#{paperId} AND user_id=#{userId} ORDER BY created_at ASC,id ASC")
    List<Map<String,Object>> exportNotes(@Param("paperId") long paperId, @Param("userId") long userId);
    @Select("SELECT content,status,page_no FROM learning_questions WHERE paper_id=#{paperId} AND user_id=#{userId} ORDER BY created_at ASC,id ASC")
    List<Map<String,Object>> exportQuestions(@Param("paperId") long paperId, @Param("userId") long userId);
    String SUCCESSFUL_PAIRS = """
        FROM conversations v
        JOIN messages u ON u.conversation_id=v.id AND u.role='USER' AND u.request_status='SUCCEEDED'
        JOIN messages a ON a.conversation_id=v.id AND a.reply_to_message_id=u.id AND a.role='ASSISTANT'
        """;
    String SCOPE = " WHERE v.paper_id=#{paperId} AND v.user_id=#{userId} ";

    @Select("SELECT u.content AS question, a.content AS answer, a.id AS aid "
            + SUCCESSFUL_PAIRS + SCOPE + "ORDER BY u.created_at,u.id")
    List<Map<String,Object>> exportPairs(@Param("paperId") long paperId, @Param("userId") long userId);

    @Select("SELECT c.message_id, c.citation_no, pp.page_no, c.excerpt " + SUCCESSFUL_PAIRS + """
        JOIN message_citations c ON c.message_id=a.id
        JOIN paper_pages pp ON pp.id=c.paper_page_id AND pp.paper_id=v.paper_id
        JOIN paper_chunks pc ON pc.id=c.chunk_id AND pc.paper_page_id=pp.id AND pc.paper_id=v.paper_id
        """ + SCOPE + "ORDER BY c.message_id,c.citation_no")
    List<Map<String,Object>> exportCitations(@Param("paperId") long paperId, @Param("userId") long userId);
}
