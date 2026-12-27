package com.paperreader.discussion.service;

import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.common.page.PageQuery;
import com.paperreader.common.page.PageResult;
import com.paperreader.discussion.dto.DiscussionDto.*;
import com.paperreader.discussion.entity.Submission;
import com.paperreader.discussion.mapper.DiscussionMapper;
import com.paperreader.discussion.mapper.DiscussionMapper.Scope;
import com.paperreader.notification.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiscussionService {
    private final DiscussionMapper mapper;
    private final AuthService auth;
    private final NotificationService notifications;

    public DiscussionService(DiscussionMapper mapper, AuthService auth, NotificationService notifications) {
        this.mapper = mapper;
        this.auth = auth;
        this.notifications = notifications;
    }

    private static long id(String raw) {
        try {
            if (raw != null && raw.matches("[0-9]{1,19}")) {
                long value = Long.parseLong(raw);
                if (value > 0) return value;
            }
        } catch (NumberFormatException overflow) {
            // Out of range for a signed BIGINT.
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, 40001, "ID 不合法");
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, 40401, "发布或评论不存在");
    }

    private Scope scope(String user, String group, String paper) {
        auth.currentUser(user);
        return new Scope(id(group), id(paper), id(user));
    }

    // Hold the publication lock through insert so withdrawal cannot slip between check and write.
    private Submission submission(Scope s, String content, Long parent) {
        if (mapper.lockAccess(s) == null) throw missing();
        return new Submission(s.groupId(), s.paperId(), s.userId(), parent, content);
    }

    @Transactional
    public Comment post(String user, String group, String paper, NewComment body) {
        Scope s = scope(user, group, paper);
        Long parent = body.parentId() == null ? null : id(body.parentId());
        Submission row = submission(s, body.content(), parent);
        if (parent != null && mapper.lockParent(row) == null) throw missing();
        mapper.addComment(row);
        notifications.recordMentions(s.groupId(), s.paperId(), row.userId, row.id, row.content);
        return mapper.comment(row.id);
    }

    @Transactional(readOnly=true)
    public PageResult<Comment> comments(String user, String group, String paper, PageQuery query) {
        Scope s = scope(user, group, paper);
        if (mapper.role(s) == null) throw missing();
        int page = query.getPage(), size = query.getPageSize();
        return new PageResult<>(mapper.comments(s, size, (page - 1L) * size), page, size, mapper.countComments(s));
    }

    @Transactional
    public void delete(String user, String comment) {
        auth.currentUser(user);
        long uid = id(user), cid = id(comment);
        var access = mapper.lockComment(cid, uid);
        if (access == null) throw missing();
        if (access.authorId() != uid && !"MENTOR".equals(access.role())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, 40301, "仅作者或本组导师可删除评论");
        }
        mapper.clearComment(cid);
    }

    @Transactional
    public Feedback submit(String user, String group, String paper, NewFeedback body) {
        Submission row = submission(scope(user, group, paper), body.content(), null);
        mapper.addFeedback(row);
        return mapper.feedback(row.id);
    }

    @Transactional(readOnly=true)
    public PageResult<Feedback> feedback(String user, String group, String paper, PageQuery query) {
        Scope s = scope(user, group, paper);
        String role = mapper.role(s);
        if (role == null) throw missing();
        boolean mentor = "MENTOR".equals(role);
        int page = query.getPage(), size = query.getPageSize();
        return new PageResult<>(mapper.feedbackList(s, mentor, size, (page - 1L) * size),
                page, size, mapper.countFeedback(s, mentor));
    }
}
