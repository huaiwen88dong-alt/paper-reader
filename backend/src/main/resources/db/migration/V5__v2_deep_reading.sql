-- V2 深度阅读：多会话、批注锚点、术语库
-- 说明：个人资料复用 users.display_name；阅读卡片复用 notes.type=READING_CARD；阅读清单由 reading_progress 派生，均不建新表。

-- 多会话：允许每人每论文多个会话，并支持标题
ALTER TABLE conversations DROP INDEX uq_conversations_user_id_paper_id;
ALTER TABLE conversations ADD COLUMN title VARCHAR(200) NULL AFTER paper_id;
ALTER TABLE conversations ADD KEY idx_conversations_user_id_updated_at (user_id, updated_at);

CREATE TABLE annotations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    page_no INT NOT NULL,
    quote TEXT NULL,
    color VARCHAR(24) NULL,
    content TEXT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    KEY idx_annotations_user_id_paper_id_page_no (user_id, paper_id, page_no),
    CONSTRAINT fk_annotations_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_annotations_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE terms (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    term VARCHAR(200) NOT NULL,
    definition TEXT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    KEY idx_terms_user_id_paper_id (user_id, paper_id),
    CONSTRAINT fk_terms_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_terms_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
