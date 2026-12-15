package com.paperreader.paper.service;

import com.paperreader.common.exception.BusinessException;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaperLifecycleService {
    private static final Logger LOG = LoggerFactory.getLogger(PaperLifecycleService.class);
    private final PaperService papers;
    private final PaperMapper mapper;
    private final ObjectProvider<PlatformTransactionManager> transactions;
    private final Optional<PaperProcessing> processing;
    private final Set<Long> active = ConcurrentHashMap.newKeySet();

    public PaperLifecycleService(PaperService papers, PaperMapper mapper,
            ObjectProvider<PlatformTransactionManager> transactions, Optional<PaperProcessing> processing) {
        this.papers = papers;
        this.mapper = mapper;
        this.transactions = transactions;
        this.processing = processing;
    }

    public record ParseRetry(String parseStatus) {}
    public record IndexRetry(String indexStatus, int indexVersion) {}

    public ParseRetry retryParse(String userId, String paperId) {
        retry(userId, paperId, true);
        return new ParseRetry("PENDING");
    }

    public IndexRetry retryIndex(String userId, String paperId) {
        return new IndexRetry("PENDING", retry(userId, paperId, false));
    }

    private int retry(String userId, String paperId, boolean parse) {
        Paper p = owned(userId, paperId);
        if (!active.add(p.id())) throw busy();
        try {
            if (parse) {
                if (!"FAILED".equals(p.parseStatus()) || !"PENDING".equals(p.indexStatus())) throw busy();
                papers.file(userId, paperId);
            } else if (!"READY".equals(p.parseStatus()) || !"FAILED".equals(p.indexStatus())) {
                throw busy();
            }
            PaperProcessing worker = processing.orElseThrow(this::unavailable);
            // 条件更新抢占失败任务，提交后再通知执行器，网络调用不占事务。
            int changed = parse ? mapper.queueParse(p.id(), p.ownerId())
                    : mapper.queueIndex(p.id(), p.ownerId(), p.indexVersion());
            if (changed != 1) throw busy();
            try {
                worker.enqueue(p.id(), p.indexVersion(), parse);
            } catch (RuntimeException failure) {
                mapper.failSubmission(p.id(), p.indexVersion(), parse);
                throw unavailable();
            }
            return p.indexVersion();
        } finally {
            active.remove(p.id());
        }
    }

    public void delete(String userId, String paperId) {
        Paper p = owned(userId, paperId);
        if (!active.add(p.id())) throw busy();
        try {
            if (!papers.beginDelete(p.id())) throw busy();
            try {
                deleteLocked(p);
            } finally {
                papers.endDelete(p.id());
            }
        } finally {
            active.remove(p.id());
        }
    }

    private void deleteLocked(Paper p) {
        TransactionTemplate tx = new TransactionTemplate(transactions.getObject());
        Paper locked = tx.execute(status -> {
            Paper current = deletable(p);
            papers.storedPath(current);
            if (!"PENDING".equals(current.indexStatus()) && processing.isEmpty()) throw unavailable();
            // 先提交门禁。即使后续向量清理部分成功或进程退出，也不能用旧 READY 回答。
            if ("READY".equals(current.indexStatus()) && mapper.closeIndex(p.id(), p.ownerId()) != 1)
                throw busy();
            return current;
        });
        if (!"PENDING".equals(locked.indexStatus())) {
            try {
                processing.orElseThrow(this::unavailable).removeVectors(p.id());
            } catch (RuntimeException failure) {
                throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, 50001, "向量清理失败，原文已保留");
            }
        }
        try {
            tx.executeWithoutResult(status -> {
                Paper current = deletable(p);
                if (current.indexVersion() != locked.indexVersion()
                        || !current.storageKey().equals(locked.storageKey())
                        || !current.parseStatus().equals(locked.parseStatus())
                        || !current.indexStatus().equals("READY".equals(locked.indexStatus()) ? "FAILED" : locked.indexStatus())) throw busy();
                mapper.deleteChunks(p.id());
                mapper.deletePages(p.id());
                if (mapper.deleteOwned(p.id(), p.ownerId()) != 1) throw busy();
            });
        } catch (DataIntegrityViolationException conflict) {
            throw referenced();
        }
        // 只有数据库提交成功才清理私有文件，避免回滚后论文指向已删除的 PDF。
        Path file = papers.storedPath(locked);
        try {
            Files.deleteIfExists(file);
        } catch (IOException failure) {
            LOG.error("paperFileCleanupFailed paperId={} storageKey={}", p.id(), locked.storageKey());
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, 50001, "论文记录已删除，文件清理需管理员处理");
        }
    }


    private Paper deletable(Paper p) {
        Paper current = mapper.lockOwned(p.id(), p.ownerId());
        if (current == null) throw new BusinessException(HttpStatus.NOT_FOUND, 40401, "论文不存在");
        if (mapper.hasReferences(p.id())) throw referenced();
        if ("PARSING".equals(current.parseStatus()) || "INDEXING".equals(current.indexStatus())) throw busy();
        // 无执行器时，允许删除尚未进入切片阶段的上传；有执行器的待处理任务不抢删。
        if ("PENDING".equals(current.indexStatus()) && (mapper.hasChunks(p.id())
                || (processing.isPresent() && !"FAILED".equals(current.parseStatus())))) throw busy();
        return current;
    }

    private Paper owned(String userId, String paperId) {
        Paper p = papers.accessible(userId, paperId);
        if (!p.ownerId().equals(Long.valueOf(userId)))
            throw new BusinessException(HttpStatus.FORBIDDEN, 40301, "仅上传者可操作论文");
        return p;
    }

    private BusinessException busy() {
        return new BusinessException(HttpStatus.CONFLICT, 40902, "论文正在处理或状态不允许该操作");
    }

    private BusinessException referenced() {
        return new BusinessException(HttpStatus.CONFLICT, 40901, "论文存在发布历史、会话或笔记，无法删除");
    }

    private BusinessException unavailable() {
        return new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, 50001, "论文处理服务不可用，请稍后重试");
    }
}
