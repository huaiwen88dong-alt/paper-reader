package com.paperreader.paper.mapper;
import com.paperreader.paper.entity.Paper;
import org.apache.ibatis.annotations.*;
@Mapper
public interface PaperMapper {
    @Insert("INSERT INTO papers (owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,parse_status,index_status,index_version,created_at,updated_at) VALUES (#{ownerId},#{title},#{authors},#{abstractText},#{keywords},#{originalFilename},#{storageKey},#{fileSize},'PENDING','PENDING',1,#{createdAt},#{updatedAt})")
    int insert(Paper paper);
    @Select("SELECT id,owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,page_count,parse_status,parse_error,index_status,index_error,index_version,created_at,updated_at FROM papers WHERE storage_key=#{key} AND owner_id=#{ownerId}")
    Paper findSaved(@Param("key") String key, @Param("ownerId") Long ownerId);

    String COLUMNS="p.id,p.owner_id,p.title,p.authors,p.abstract_text,p.keywords,p.original_filename,p.storage_key,p.file_size,p.page_count,p.parse_status,p.parse_error,p.index_status,p.index_error,p.index_version,p.created_at,p.updated_at";
    String ACCESS="(p.owner_id=#{userId} OR EXISTS (SELECT 1 FROM group_papers gp JOIN group_members gm ON gm.group_id=gp.group_id WHERE gp.paper_id=p.id AND gp.withdrawn_at IS NULL AND gm.user_id=#{userId}))";
    String FILTER=" WHERE " + ACCESS + " AND (#{scope}='all' OR p.owner_id=#{userId}) AND (#{q} IS NULL OR p.title LIKE #{q} OR p.abstract_text LIKE #{q} OR p.authors LIKE #{q} OR p.keywords LIKE #{q})";
    @Select("SELECT " + COLUMNS + " FROM papers p WHERE p.id=#{paperId} AND " + ACCESS)
    Paper findAccessible(@Param("paperId") Long paperId,@Param("userId") Long userId);
    @Select("SELECT " + COLUMNS + " FROM papers p" + FILTER + " ORDER BY p.created_at DESC,p.id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<Paper> listAccessible(@Param("userId") Long userId,@Param("scope") String scope,@Param("q") String q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM papers p" + FILTER)
    long countAccessible(@Param("userId") Long userId,@Param("scope") String scope,@Param("q") String q);

    @Update("UPDATE papers SET title=COALESCE(#{body.title},title),authors=COALESCE(#{body.authors},authors),abstract_text=COALESCE(#{body.abstractText},abstract_text),keywords=COALESCE(#{body.keywords},keywords),updated_at=#{updatedAt} WHERE id=#{paperId} AND owner_id=#{userId}")
    int updateMetadata(@Param("paperId") Long paperId,@Param("userId") Long userId,
            @Param("body") com.paperreader.paper.dto.request.UpdatePaperRequest body,
            @Param("updatedAt") java.time.LocalDateTime updatedAt);
}
