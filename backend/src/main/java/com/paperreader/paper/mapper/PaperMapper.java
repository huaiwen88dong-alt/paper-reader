package com.paperreader.paper.mapper;
import com.paperreader.paper.entity.Paper;
import org.apache.ibatis.annotations.*;
@Mapper
public interface PaperMapper {
    @Insert("INSERT INTO papers (owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,parse_status,index_status,index_version,created_at,updated_at) VALUES (#{ownerId},#{title},#{authors},#{abstractText},#{keywords},#{originalFilename},#{storageKey},#{fileSize},'PENDING','PENDING',1,#{createdAt},#{updatedAt})")
    int insert(Paper paper);
    @Select("SELECT id,owner_id,title,authors,abstract_text,keywords,original_filename,storage_key,file_size,page_count,parse_status,parse_error,index_status,index_error,index_version,created_at,updated_at FROM papers WHERE storage_key=#{key} AND owner_id=#{ownerId}")
    Paper findSaved(@Param("key") String key, @Param("ownerId") Long ownerId);
}
