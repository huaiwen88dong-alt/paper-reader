CREATE TABLE conversations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_conversations_user_id_paper_id (user_id, paper_id),
    CONSTRAINT fk_conversations_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_conversations_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE messages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(24) NOT NULL,
    content MEDIUMTEXT NOT NULL,
    mode VARCHAR(24) NULL,
    selected_text TEXT NULL,
    page_no INT NULL,
    client_request_id VARCHAR(64) NULL,
    request_fingerprint CHAR(64) NULL,
    request_status VARCHAR(24) NULL,
    request_updated_at DATETIME(3) NULL,
    reply_to_message_id BIGINT NULL,
    evidence_status VARCHAR(24) NULL,
    model_name VARCHAR(100) NULL,
    prompt_version VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_messages_conversation_id_client_request_id (conversation_id, client_request_id),
    UNIQUE KEY uq_messages_reply_to_message_id (reply_to_message_id),
    KEY idx_messages_conversation_id_created_at_id (conversation_id, created_at, id),
    KEY idx_messages_request_status_request_updated_at (request_status, request_updated_at),
    CONSTRAINT fk_messages_conversation_id FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_messages_reply_to_message_id FOREIGN KEY (reply_to_message_id) REFERENCES messages (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE message_citations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    message_id BIGINT NOT NULL,
    paper_page_id BIGINT NOT NULL,
    citation_no INT NOT NULL,
    chunk_id BIGINT NOT NULL,
    excerpt TEXT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_message_citations_message_id_citation_no (message_id, citation_no),
    KEY idx_message_citations_paper_page_id (paper_page_id),
    CONSTRAINT fk_message_citations_message_id FOREIGN KEY (message_id) REFERENCES messages (id) ON DELETE RESTRICT,
    CONSTRAINT fk_message_citations_paper_page_id FOREIGN KEY (paper_page_id) REFERENCES paper_pages (id) ON DELETE RESTRICT,
    CONSTRAINT fk_message_citations_chunk_id FOREIGN KEY (chunk_id) REFERENCES paper_chunks (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    type VARCHAR(24) NOT NULL DEFAULT 'GENERAL',
    title VARCHAR(200) NULL,
    content MEDIUMTEXT NOT NULL,
    page_no INT NULL,
    source_message_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    KEY idx_notes_user_id_paper_id_created_at_id (user_id, paper_id, created_at, id),
    CONSTRAINT fk_notes_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notes_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notes_source_message_id FOREIGN KEY (source_message_id) REFERENCES messages (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
