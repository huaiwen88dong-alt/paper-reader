CREATE TABLE reading_progress (
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    last_page INT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'UNREAD',
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (user_id, paper_id),
    CONSTRAINT fk_reading_progress_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reading_progress_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_questions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    page_no INT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    KEY idx_learning_questions_user_id_paper_id_status_created_at (user_id, paper_id, status, created_at),
    CONSTRAINT fk_learning_questions_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_learning_questions_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE paper_preferences (
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    favorite BOOLEAN NOT NULL DEFAULT FALSE,
    tags JSON NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (user_id, paper_id),
    CONSTRAINT fk_paper_preferences_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_paper_preferences_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
