package com.paperreader.paper.mapper;
import com.paperreader.paper.entity.Paper;
import org.apache.ibatis.annotations.*;
@Mapper
public interface PaperMapper {
    @Update("""
        <script>
        UPDATE papers SET
        <choose>
          <when test="parse">parse_status='FAILED',parse_error='解析任务提交失败'</when>
          <otherwise>index_status='FAILED',index_error='索引任务提交失败'</otherwise>
        </choose>
        ,updated_at=UTC_TIMESTAMP(3)
        WHERE id=#{id} AND index_version=#{version} AND index_status='PENDING'
        AND parse_status=<choose><when test="parse">'PENDING'</when><otherwise>'READY'</otherwise></choose>
        </script>
        """)
    int failSubmission(@Param("id") long id, @Param("version") int version, @Param("parse") boolean parse);

    @Select("SELECT " + PaperMapper.COLUMNS + " FROM papers p WHERE p.id=#{id} AND p.owner_id=#{owner} FOR UPDATE")
    Paper lockOwned(@Param("id") long id, @Param("owner") long owner);

    @Update("""
        UPDATE papers SET parse_status='PENDING',parse_error=NULL,index_status='PENDING',
            index_error=NULL,updated_at=UTC_TIMESTAMP(3)
        WHERE id=#{id} AND owner_id=#{owner} AND parse_status='FAILED' AND index_status='PENDING'
        """)
    int queueParse(@Param("id") long id, @Param("owner") long owner);

    @Update("""
        UPDATE papers SET index_status='PENDING',index_error=NULL,updated_at=UTC_TIMESTAMP(3)
        WHERE id=#{id} AND owner_id=#{owner} AND parse_status='READY'
          AND index_status='FAILED' AND index_version=#{version}
        """)
    int queueIndex(@Param("id") long id, @Param("owner") long owner, @Param("version") int version);

    // 撤回历史也会引用论文，不能只统计当前发布。
    @Select("""
        SELECT EXISTS(SELECT 1 FROM group_papers WHERE paper_id=#{id})
            OR EXISTS(SELECT 1 FROM conversations WHERE paper_id=#{id})
            OR EXISTS(SELECT 1 FROM notes WHERE paper_id=#{id})
            OR EXISTS(SELECT 1 FROM reading_progress WHERE paper_id=#{id})
            OR EXISTS(SELECT 1 FROM learning_questions WHERE paper_id=#{id})
            OR EXISTS(SELECT 1 FROM paper_preferences WHERE paper_id=#{id})
        """)
    boolean hasReferences(long id);

    @Select("SELECT EXISTS(SELECT 1 FROM paper_chunks WHERE paper_id=#{id})")
    boolean hasChunks(long id);

    @Update("""
        UPDATE papers SET index_status='FAILED',index_error='删除未完成，请重试删除或重建索引',
            updated_at=UTC_TIMESTAMP(3) WHERE id=#{id} AND owner_id=#{owner} AND index_status='READY'
        """)
    int closeIndex(@Param("id") long id, @Param("owner") long owner);

    @Delete("DELETE FROM paper_chunks WHERE paper_id=#{id}")
    int deleteChunks(long id);

    @Delete("DELETE FROM paper_pages WHERE paper_id=#{id}")
    int deletePages(long id);

    @Delete("DELETE FROM papers WHERE id=#{id} AND owner_id=#{owner}")
    int deleteOwned(@Param("id") long id, @Param("owner") long owner);
    @Insert("INSERT INTO papers (owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,parse_status,index_status,index_version,created_at,updated_at) VALUES (#{ownerId},#{title},#{authors},#{abstractText},#{keywords},#{originalFilename},#{storageKey},#{fileSize},'PENDING','PENDING',1,#{createdAt},#{updatedAt})")
    int insert(Paper paper);
    @Select("SELECT id,owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,page_count,parse_status,parse_error,index_status,index_error,index_version,created_at,updated_at FROM papers WHERE storage_key=#{key} AND owner_id=#{ownerId}")
    Paper findSaved(@Param("key") String key, @Param("ownerId") Long ownerId);

    String COLUMNS="p.id,p.owner_id,p.title,p.authors,p.abstract_text,p.keywords,p.original_filename,p.storage_key,p.file_size,p.page_count,p.parse_status,p.parse_error,p.index_status,p.index_error,p.index_version,p.created_at,p.updated_at";
    String ACCESS="(p.owner_id=#{userId} OR EXISTS (SELECT 1 FROM group_papers gp JOIN group_members gm ON gm.group_id=gp.group_id WHERE gp.paper_id=p.id AND gp.withdrawn_at IS NULL AND gm.user_id=#{userId}))";
    String FILTER=" WHERE " + ACCESS + " AND (#{scope}='all' OR p.owner_id=#{userId}) AND (#{q} IS NULL OR p.title LIKE #{q} OR p.abstract_text LIKE #{q} OR p.authors LIKE #{q} OR p.keywords LIKE #{q})";
    @Select("SELECT " + COLUMNS + " FROM papers p WHERE p.id=#{paperId} AND " + ACCESS)
    Paper findAccessible(@Param("paperId") Long paperId,@Param("userId") Long userId);

    @Select("SELECT " + COLUMNS + " FROM papers p WHERE p.id=#{paperId} AND " + ACCESS + " FOR SHARE")
    Paper lockAccessible(@Param("paperId") long paperId, @Param("userId") long userId);
    @Select("SELECT " + COLUMNS + " FROM papers p" + FILTER + " ORDER BY p.created_at DESC,p.id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<Paper> listAccessible(@Param("userId") Long userId,@Param("scope") String scope,@Param("q") String q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM papers p" + FILTER)
    long countAccessible(@Param("userId") Long userId,@Param("scope") String scope,@Param("q") String q);

    @Update("UPDATE papers SET title=COALESCE(#{body.title},title),authors=COALESCE(#{body.authors},authors),abstract_text=COALESCE(#{body.abstractText},abstract_text),keywords=COALESCE(#{body.keywords},keywords),updated_at=#{updatedAt} WHERE id=#{paperId} AND owner_id=#{userId}")
    int updateMetadata(@Param("paperId") Long paperId,@Param("userId") Long userId,
            @Param("body") com.paperreader.paper.dto.request.UpdatePaperRequest body,
            @Param("updatedAt") java.time.LocalDateTime updatedAt);
}
