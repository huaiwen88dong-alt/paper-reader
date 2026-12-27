package com.paperreader.auth.mapper;
import com.paperreader.auth.entity.User;
import org.apache.ibatis.annotations.*;
@Mapper
public interface UserMapper {
    @Select("SELECT id, username, password_hash, display_name, created_at FROM users WHERE username = #{username}")
    User findByUsername(String username);
    @Insert("INSERT INTO users (username, password_hash, display_name, created_at) VALUES (#{username}, #{hash}, #{name}, #{createdAt})")
    int insert(@Param("username") String username, @Param("hash") String hash,
               @Param("name") String name, @Param("createdAt") java.time.LocalDateTime createdAt);
    @Select("SELECT id, username, password_hash, display_name, created_at FROM users WHERE id = #{id}")
    User findById(Long id);
    @Update("UPDATE users SET display_name=#{name} WHERE id=#{id}")
    int updateDisplayName(@Param("id") long id, @Param("name") String name);
}
