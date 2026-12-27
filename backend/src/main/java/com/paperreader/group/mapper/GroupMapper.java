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

    // 发布和撤回按组串行，避免同一发布记录的并发状态竞争。
    @Select("SELECT id FROM research_groups WHERE id=#{groupId} FOR UPDATE")
    Long lockGroup(long groupId);
    @Select("SELECT group_id,paper_id,published_by,published_at,withdrawn_at FROM group_papers WHERE group_id=#{groupId} AND paper_id=#{paperId}")
    GroupPaper publication(@Param("groupId") long groupId,@Param("paperId") long paperId);
    @Insert("INSERT INTO group_papers (group_id,paper_id,published_by,published_at) VALUES (#{groupId},#{paperId},#{publishedBy},#{publishedAt})")
    int publish(GroupPaper row);
    @Update("UPDATE group_papers SET published_by=#{publishedBy},published_at=#{publishedAt},withdrawn_at=NULL WHERE group_id=#{groupId} AND paper_id=#{paperId}")
    int republish(GroupPaper row);
    @Update("UPDATE group_papers SET withdrawn_at=#{now} WHERE group_id=#{groupId} AND paper_id=#{paperId} AND withdrawn_at IS NULL")
    int withdraw(@Param("groupId") long groupId,@Param("paperId") long paperId,@Param("now") java.time.LocalDateTime now);
    String PAPER_FILTER=" FROM group_papers gp JOIN papers p ON p.id=gp.paper_id WHERE gp.group_id=#{groupId} AND gp.withdrawn_at IS NULL AND (#{q} IS NULL OR p.title LIKE #{q} OR p.authors LIKE #{q} OR p.abstract_text LIKE #{q} OR p.keywords LIKE #{q})";
    @Select("SELECT gp.group_id,gp.paper_id,gp.published_by,gp.published_at,gp.withdrawn_at"+PAPER_FILTER+" ORDER BY gp.published_at DESC,gp.paper_id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<GroupPaper> papers(@Param("groupId") long groupId,@Param("q") String q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*)"+PAPER_FILTER)
    long countPapers(@Param("groupId") long groupId,@Param("q") String q);

    // 阅读清单：组内活跃论文 + 各成员阅读进度
    @Select("SELECT p.id AS paper_id, p.title AS title FROM group_papers gp JOIN papers p ON p.id=gp.paper_id WHERE gp.group_id=#{groupId} AND gp.withdrawn_at IS NULL ORDER BY gp.published_at DESC,gp.paper_id DESC LIMIT #{limit} OFFSET #{offset}")
    java.util.List<java.util.Map<String,Object>> readingListPapers(@Param("groupId") long groupId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM group_papers WHERE group_id=#{groupId} AND withdrawn_at IS NULL")
    long countActivePapers(long groupId);
    @Select("SELECT m.user_id AS user_id, u.display_name AS display_name, rp.last_page AS last_page, rp.status AS status FROM group_members m JOIN users u ON u.id=m.user_id LEFT JOIN reading_progress rp ON rp.paper_id=#{paperId} AND rp.user_id=m.user_id WHERE m.group_id=#{groupId} ORDER BY m.user_id")
    java.util.List<java.util.Map<String,Object>> readingListMembers(@Param("groupId") long groupId,@Param("paperId") long paperId);
}
