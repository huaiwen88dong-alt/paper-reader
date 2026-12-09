package com.paperreader.group.mapper;
import com.paperreader.group.entity.*;
import com.paperreader.group.dto.response.*;
import org.apache.ibatis.annotations.*;
@Mapper
public interface GroupMapper {
    @Insert("INSERT INTO research_groups (name,description,created_by,created_at) VALUES (#{name},#{description},#{createdBy},#{createdAt})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert(ResearchGroup group);
    @Insert("INSERT INTO group_members (group_id,user_id,role,joined_at) VALUES (#{groupId},#{userId},#{role},#{joinedAt})")
    int insertMember(GroupMember member);
    @Select("SELECT group_id,user_id,role,joined_at FROM group_members WHERE group_id=#{groupId} AND user_id=#{userId}")
    GroupMember membership(@Param("groupId") long groupId,@Param("userId") long userId);
    @Select("SELECT id,name,description,created_by,created_at FROM research_groups WHERE id=#{groupId}")
    ResearchGroup find(long groupId);
    @Select("SELECT g.id,g.name,g.description,m.role AS my_role,g.created_at FROM research_groups g JOIN group_members m ON m.group_id=g.id WHERE m.user_id=#{userId} ORDER BY g.created_at DESC,g.id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<GroupResponse> list(@Param("userId") long userId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM group_members WHERE user_id=#{userId}")
    long count(long userId);
    @Select("SELECT CAST(u.id AS CHAR) AS user_id,u.username,u.display_name,m.role,m.joined_at FROM group_members m JOIN users u ON u.id=m.user_id WHERE m.group_id=#{groupId} ORDER BY m.joined_at ASC,m.user_id ASC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<MemberResponse> members(@Param("groupId") long groupId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM group_members WHERE group_id=#{groupId}")
    long countMembers(long groupId);
}
