package com.paperreader.ai;

import com.paperreader.ai.AiData.*;
import com.paperreader.ai.chunk.ChunkingStrategy.*;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/** SQL ownership is kept here; transaction boundaries belong to the calling services. */
public final class AiRepository {
    private final JdbcTemplate db;
    public AiRepository(JdbcTemplate db) { this.db = db; }
    public List<Conversation> conversations(long user, int page, int size) {
        return db.query("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE user_id=? ORDER BY updated_at DESC,id DESC LIMIT ? OFFSET ?",
                CONVERSATION, user, size, (page - 1L) * size);
    }
    public long conversationCount(long user) {
        return db.queryForObject("SELECT COUNT(*) FROM conversations WHERE user_id=?", Long.class, user);
    }
    public long messageCount(long conversation) {
        return db.queryForObject("SELECT COUNT(*) FROM messages WHERE conversation_id=?", Long.class, conversation);
    }
    public boolean processing(long conversation) {
        return db.queryForObject("SELECT COUNT(*) FROM messages WHERE conversation_id=? AND request_status='PROCESSING'", Integer.class, conversation) > 0;
    }
    public long beginQuestion(long conversation, AskRequest request, String fingerprint, String content) {
        var previous = request(conversation, request.clientRequestId());
        if (!previous.isEmpty()) {
            long id = ((Number) previous.get(0).get("id")).longValue();
            db.update("UPDATE messages SET request_status='PROCESSING',request_updated_at=UTC_TIMESTAMP(3) WHERE id=?", id);
            return id;
        }
        return insert("""
                INSERT INTO messages(conversation_id,role,content,mode,selected_text,page_no,client_request_id,
                request_fingerprint,request_status,request_updated_at,created_at)
                VALUES (?,'USER',?,?,?,?,?,?,'PROCESSING',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))
                """, conversation, content, request.mode(),
                request.selectedText(), request.pageNo(), request.clientRequestId(), fingerprint);
    }
    public void saveAnswer(long conversation, long question, Answer answer, List<Chunk> context, String model) {
        long assistant = insert("""
                INSERT INTO messages(conversation_id,role,content,reply_to_message_id,evidence_status,model_name,prompt_version,created_at)
                VALUES (?,'ASSISTANT',?,?,?,?,?,UTC_TIMESTAMP(3))
                """, conversation, answer.answer(), question, answer.evidenceStatus(), model, "rag-v1");
        for (Reference reference : answer.evidenceRefs()) {
            Chunk chunk = context.stream().filter(c -> Long.toString(c.id()).equals(reference.chunkId())).findFirst().orElseThrow();
            db.update("INSERT INTO message_citations(message_id,paper_page_id,citation_no,chunk_id,excerpt,created_at) VALUES (?,?,?,?,?,UTC_TIMESTAMP(3))",
                    assistant, chunk.pageId(), reference.citationNo(), chunk.id(), chunk.content());
        }
        db.update("UPDATE messages SET request_status='SUCCEEDED',request_updated_at=UTC_TIMESTAMP(3) WHERE id=?", question);
        db.update("UPDATE conversations SET updated_at=UTC_TIMESTAMP(3) WHERE id=?", conversation);
    }
    public void failQuestion(long question) {
        db.update("UPDATE messages SET request_status='FAILED',request_updated_at=UTC_TIMESTAMP(3) WHERE id=? AND request_status='PROCESSING'", question);
    }
    public void indexReady(long paper, int version) {
        db.update("UPDATE papers SET index_status='READY',index_error=NULL,updated_at=UTC_TIMESTAMP(3) WHERE id=? AND index_version=? AND index_status='INDEXING'", paper, version);
    }
    public void upgradeEmbedding(long paper, int version, String previous, String next) {
        db.update("UPDATE paper_chunks SET embedding_model=? WHERE paper_id=? AND index_version=? AND embedding_model=?",
                next, paper, version, previous);
    }

    public long insert(String sql, Object... values) {
        var key = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    public Map<String,Object> paper(long id) {
        return db.queryForMap("SELECT id,owner_id,storage_key,index_version,parse_status,index_status FROM papers WHERE id=?", id);
    }
    public List<Long> unfinished() {
        return db.queryForList("SELECT id FROM papers WHERE parse_status IN ('PENDING','PARSING') OR (parse_status='READY' AND index_status IN ('PENDING','INDEXING'))", Long.class);
    }
    public List<Long> ready() {
        return db.queryForList("SELECT id FROM papers WHERE parse_status='READY' AND index_status='READY'", Long.class);
    }
    public void recover() {
        db.update("UPDATE papers SET parse_status='PENDING' WHERE parse_status='PARSING'");
        db.update("UPDATE papers SET index_status='PENDING' WHERE index_status='INDEXING'");
        db.update("UPDATE messages SET request_status='FAILED',request_updated_at=UTC_TIMESTAMP(3) WHERE request_status='PROCESSING'");
    }
    public boolean claim(long id, int version, boolean parse) {
        return db.update(parse
                ? "UPDATE papers SET parse_status='PARSING',updated_at=UTC_TIMESTAMP(3) WHERE id=? AND index_version=? AND parse_status='PENDING'"
                : "UPDATE papers SET index_status='INDEXING',index_error=NULL,updated_at=UTC_TIMESTAMP(3) WHERE id=? AND index_version=? AND parse_status='READY' AND index_status='PENDING'", id, version) == 1;
    }
    public void pages(long id, List<Page> pages) {
        db.update("DELETE FROM paper_chunks WHERE paper_id=?", id);
        db.update("DELETE FROM paper_pages WHERE paper_id=?", id);
        for (Page page : pages) db.update("INSERT INTO paper_pages(paper_id,page_no,text_content,created_at) VALUES (?,?,?,UTC_TIMESTAMP(3))", id, page.pageNo(), page.text());
        db.update("UPDATE papers SET page_count=?,parse_status='READY',parse_error=NULL,updated_at=UTC_TIMESTAMP(3) WHERE id=?", pages.size(), id);
    }
    public List<Page> pages(long id) {
        return db.query("SELECT page_no,text_content FROM paper_pages WHERE paper_id=? ORDER BY page_no", (rs,n) -> new Page(rs.getInt(1),rs.getString(2)),id);
    }
    public void chunks(long paperId, int version, List<Draft> drafts, String model) {
        int index = 0;
        for (Draft draft : drafts) {
            long pageId = db.queryForObject("SELECT id FROM paper_pages WHERE paper_id=? AND page_no=?", Long.class, paperId, draft.pageNo());
            db.update("""
                    INSERT INTO paper_chunks(paper_id,paper_page_id,index_version,chunk_index,section_path,
                    start_offset,end_offset,content,token_count,strategy,embedding_model,created_at)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(3))
                    """, paperId,pageId,version,index++,draft.sectionPath(),draft.startOffset(),draft.endOffset(),
                    draft.content(),draft.tokenCount(),draft.strategy(),model);
        }
    }
    public List<Chunk> chunks(long id, int version) {
        return db.query("""
                SELECT c.id,c.paper_id,c.paper_page_id,p.page_no,c.index_version,c.content,c.section_path,c.embedding_model,c.start_offset,c.end_offset,p.text_content
                FROM paper_chunks c JOIN paper_pages p ON p.id=c.paper_page_id AND p.paper_id=c.paper_id
                WHERE c.paper_id=? AND c.index_version=? ORDER BY c.chunk_index
                """, (rs,n) -> {
                    String original=rs.getString(11), content=rs.getString(6);
                    int start=rs.getInt(9),end=rs.getInt(10);
                    if(start<0 || end<=start || end>original.length() || !original.substring(start,end).equals(content))
                        throw new IllegalStateException("Chunk does not match its source page");
                    return new Chunk(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getInt(4),rs.getInt(5),content,rs.getString(7),rs.getString(8));
                },id,version);
    }
    public void failed(long id, boolean parse) {
        db.update(parse
                ? "UPDATE papers SET parse_status='FAILED',parse_error='PDF 无法提取正文、受保护或超过处理限制',updated_at=UTC_TIMESTAMP(3) WHERE id=?"
                : "UPDATE papers SET index_status='FAILED',index_error='向量索引不可用或模型配置不一致，请检查服务后重试',updated_at=UTC_TIMESTAMP(3) WHERE id=?", id);
    }
    private static final RowMapper<Conversation> CONVERSATION = (rs,n) -> new Conversation(rs.getString("id"),rs.getString("paper_id"),rs.getString("user_id"),rs.getString("title"),rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("updated_at").toInstant());
    public Conversation conversation(long id, long user, boolean lock) {
        var rows = db.query("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE id=? AND user_id=?" + (lock ? " FOR UPDATE" : ""), CONVERSATION,id,user);
        return rows.isEmpty() ? null : rows.get(0);
    }
    public Conversation getOrCreate(long user, long paper) {
        var rows = db.query("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE user_id=? AND paper_id=? ORDER BY updated_at DESC,id DESC LIMIT 1", CONVERSATION, user, paper);
        if (!rows.isEmpty()) return rows.get(0);
        long id = insert("INSERT INTO conversations(user_id,paper_id,title,created_at,updated_at) VALUES (?,?,?,UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))", user, paper, null);
        return db.queryForObject("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE id=?", CONVERSATION, id);
    }
    public List<Conversation> paperConversations(long user, long paper, int page, int size) {
        return db.query("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE user_id=? AND paper_id=? ORDER BY updated_at DESC,id DESC LIMIT ? OFFSET ?",
                CONVERSATION, user, paper, size, (page - 1L) * size);
    }
    public long paperConversationCount(long user, long paper) {
        return db.queryForObject("SELECT COUNT(*) FROM conversations WHERE user_id=? AND paper_id=?", Long.class, user, paper);
    }
    public Conversation createConversation(long user, long paper, String title) {
        long id = insert("INSERT INTO conversations(user_id,paper_id,title,created_at,updated_at) VALUES (?,?,?,UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))", user, paper, title);
        return db.queryForObject("SELECT id,paper_id,user_id,title,created_at,updated_at FROM conversations WHERE id=?", CONVERSATION, id);
    }
    public void renameConversation(long id, long user, String title) {
        db.update("UPDATE conversations SET title=?,updated_at=UTC_TIMESTAMP(3) WHERE id=? AND user_id=?", title, id, user);
    }
    public void deleteConversation(long id, long user) {
        db.update("DELETE FROM message_citations WHERE message_id IN (SELECT id FROM messages WHERE conversation_id=?)", id);
        db.update("DELETE FROM messages WHERE conversation_id=?", id);
        db.update("DELETE FROM conversations WHERE id=? AND user_id=?", id, user);
    }
    public List<Message> messages(long conversation, int page, int size) {
        return db.query("SELECT m.id,m.conversation_id,m.role,m.content,m.evidence_status,m.created_at,COALESCE(m.mode,u.mode) AS mode FROM messages m LEFT JOIN messages u ON u.id=m.reply_to_message_id WHERE m.conversation_id=? ORDER BY m.created_at,m.id LIMIT ? OFFSET ?",
                (rs,n) -> new Message(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),citations(rs.getLong(1)),rs.getString(5),rs.getTimestamp(6).toInstant(),rs.getString(7)),conversation,size,(page-1L)*size);
    }
    public Message message(long id) {
        return db.queryForObject("SELECT m.id,m.conversation_id,m.role,m.content,m.evidence_status,m.created_at,COALESCE(m.mode,u.mode) AS mode FROM messages m LEFT JOIN messages u ON u.id=m.reply_to_message_id WHERE m.id=?",
                (rs,n) -> new Message(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),citations(rs.getLong(1)),rs.getString(5),rs.getTimestamp(6).toInstant(),rs.getString(7)),id);
    }
    private List<Citation> citations(long message) {
        return db.query("SELECT c.id,c.chunk_id,p.page_no,c.excerpt,c.citation_no FROM message_citations c JOIN paper_pages p ON p.id=c.paper_page_id WHERE c.message_id=? ORDER BY c.citation_no",
                (rs,n) -> new Citation(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getString(4),rs.getInt(5)),message);
    }
    public List<Map<String,Object>> request(long conversation, String request) {
        return db.queryForList("SELECT id,request_fingerprint,request_status FROM messages WHERE conversation_id=? AND client_request_id=?",conversation,request);
    }
    public AskResult result(long userMessage) {
        long assistant = db.queryForObject("SELECT id FROM messages WHERE reply_to_message_id=?",Long.class,userMessage);
        return new AskResult(message(userMessage),message(assistant));
    }
    public String history(long conversation, int budget) {
        var rows = db.queryForList("""
                SELECT u.content AS question,a.content AS answer FROM messages u JOIN messages a ON a.reply_to_message_id=u.id
                WHERE u.conversation_id=? AND u.request_status='SUCCEEDED' ORDER BY u.created_at DESC,u.id DESC LIMIT 6
                """,conversation);
        String result = "";
        for (var row : rows) {
            String turn = "USER: " + row.get("question") + "\nASSISTANT: " + row.get("answer") + "\n";
            if (com.paperreader.ai.chunk.FixedChunker.estimate(turn + result) > budget) break;
            result = turn + result;
        }
        return result;
    }
}
