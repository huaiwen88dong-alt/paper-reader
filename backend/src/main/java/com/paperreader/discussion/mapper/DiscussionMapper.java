package com.paperreader.discussion.mapper;

import com.paperreader.discussion.dto.DiscussionDto.*;
import com.paperreader.discussion.entity.Submission;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface DiscussionMapper {
    record Scope(long groupId, long paperId, long userId) {}
    record Moderation(long authorId, String role) {}

    String ACCESS = """
        SELECT gm.role FROM group_papers gp
        JOIN group_members gm ON gm.group_id=gp.group_id
        WHERE gp.group_id=#{groupId} AND gp.paper_id=#{paperId}
          AND gm.user_id=#{userId} AND gp.withdrawn_at IS NULL
        """;

    @Select(ACCESS)
    String role(Scope scope);

    @Select(ACCESS + " FOR SHARE")
    String lockAccess(Scope scope);

    @Select("""
        SELECT id FROM comments WHERE id=#{parentId} AND group_id=#{groupId}
          AND paper_id=#{paperId} AND deleted_at IS NULL FOR SHARE
        """)
    Long lockParent(Submission row);

    @Insert("""
        INSERT INTO comments(group_id,paper_id,author_id,parent_id,content,created_at)
        VALUES(#{groupId},#{paperId},#{userId},#{parentId},#{content},UTC_TIMESTAMP(3))
        """)
    @Options(useGeneratedKeys=true, keyProperty="id")
    int addComment(Submission row);

    String COMMENTS = """
        SELECT c.id,c.group_id,c.paper_id,c.author_id,u.display_name AS author_name,c.parent_id,
               IF(c.deleted_at IS NULL,c.content,'') AS content,c.deleted_at IS NOT NULL AS deleted,c.created_at
        FROM comments c JOIN users u ON u.id=c.author_id
        """;

    @Select(COMMENTS + " WHERE c.id=#{id}")
    Comment comment(long id);

    @Select(COMMENTS + """
        WHERE c.group_id=#{s.groupId} AND c.paper_id=#{s.paperId}
        ORDER BY c.created_at,c.id LIMIT #{size} OFFSET #{offset}
        """)
    List<Comment> comments(@Param("s") Scope scope, @Param("size") int size, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM comments WHERE group_id=#{groupId} AND paper_id=#{paperId}")
    long countComments(Scope scope);

    @Select("""
        SELECT c.author_id,gm.role FROM comments c
        JOIN group_papers gp ON gp.group_id=c.group_id AND gp.paper_id=c.paper_id
        JOIN group_members gm ON gm.group_id=c.group_id
        WHERE c.id=#{id} AND gm.user_id=#{user} AND gp.withdrawn_at IS NULL FOR UPDATE
        """)
    Moderation lockComment(@Param("id") long id, @Param("user") long user);

    @Update("UPDATE comments SET content='',deleted_at=UTC_TIMESTAMP(3) WHERE id=#{id} AND deleted_at IS NULL")
    int clearComment(long id);

    @Insert("""
        INSERT INTO reading_feedback(group_id,paper_id,user_id,content,created_at)
        VALUES(#{groupId},#{paperId},#{userId},#{content},UTC_TIMESTAMP(3))
        """)
    @Options(useGeneratedKeys=true, keyProperty="id")
    int addFeedback(Submission row);

    String FEEDBACK = """
        SELECT f.id,f.group_id,f.paper_id,f.user_id,u.display_name,f.content,f.created_at
        FROM reading_feedback f JOIN users u ON u.id=f.user_id
        """;
    String VISIBLE = """
        WHERE f.group_id=#{s.groupId} AND f.paper_id=#{s.paperId}
          AND (#{mentor} OR f.user_id=#{s.userId})
        """;

    @Select(FEEDBACK + " WHERE f.id=#{id}")
    Feedback feedback(long id);

    @Select(FEEDBACK + VISIBLE + " ORDER BY f.created_at DESC,f.id DESC LIMIT #{size} OFFSET #{offset}")
    List<Feedback> feedbackList(@Param("s") Scope scope, @Param("mentor") boolean mentor,
                                @Param("size") int size, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM reading_feedback f " + VISIBLE)
    long countFeedback(@Param("s") Scope scope, @Param("mentor") boolean mentor);
}
