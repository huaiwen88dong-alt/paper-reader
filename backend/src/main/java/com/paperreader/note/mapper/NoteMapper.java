package com.paperreader.note.mapper;
import com.paperreader.note.entity.Note;
import org.apache.ibatis.annotations.*;
@Mapper
public interface NoteMapper {
    String COLUMNS="id,user_id,paper_id,type,title,content,page_no,source_message_id,created_at,updated_at";
    @Insert("INSERT INTO notes (user_id,paper_id,type,title,content,page_no,source_message_id,created_at,updated_at) VALUES (#{userId},#{paperId},#{type},#{title},#{content},#{pageNo},#{sourceMessageId},#{createdAt},#{updatedAt})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert(Note note);
    @Select("SELECT "+COLUMNS+" FROM notes WHERE id=#{id} AND user_id=#{userId}")
    Note findOwned(@Param("id") long id,@Param("userId") long userId);
    @Select("SELECT "+COLUMNS+" FROM notes WHERE paper_id=#{paperId} AND user_id=#{userId} ORDER BY created_at DESC,id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<Note> list(@Param("paperId") long paperId,@Param("userId") long userId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM notes WHERE paper_id=#{paperId} AND user_id=#{userId}")
    long count(@Param("paperId") long paperId,@Param("userId") long userId);
    @Update("UPDATE notes SET type=COALESCE(#{body.type},type),title=COALESCE(#{body.title},title),content=COALESCE(#{body.content},content),page_no=COALESCE(#{body.pageNo},page_no),updated_at=#{now} WHERE id=#{id} AND user_id=#{userId}")
    int update(@Param("id") long id,@Param("userId") long userId,@Param("body") com.paperreader.note.dto.request.UpdateNoteRequest body,@Param("now") java.time.LocalDateTime now);
    @Delete("DELETE FROM notes WHERE id=#{id} AND user_id=#{userId}")
    int delete(@Param("id") long id,@Param("userId") long userId);
    @Select("SELECT COUNT(*) FROM messages m JOIN conversations c ON c.id=m.conversation_id WHERE m.id=#{messageId} AND m.role='ASSISTANT' AND c.user_id=#{userId} AND c.paper_id=#{paperId}")
    int sourceAllowed(@Param("messageId") long messageId,@Param("userId") long userId,@Param("paperId") long paperId);
    @Select("SELECT page_count FROM papers WHERE id=#{paperId}")
    Integer pageCount(long paperId);
}
