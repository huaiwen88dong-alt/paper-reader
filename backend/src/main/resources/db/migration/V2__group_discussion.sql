CREATE TABLE research_groups (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(1000) NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    CONSTRAINT fk_research_groups_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE group_members (
    group_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(24) NOT NULL,
    joined_at DATETIME(3) NOT NULL,
    PRIMARY KEY (group_id, user_id),
    KEY idx_group_members_user_id_group_id (user_id, group_id),
    CONSTRAINT fk_group_members_group_id FOREIGN KEY (group_id) REFERENCES research_groups (id) ON DELETE RESTRICT,
    CONSTRAINT fk_group_members_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE group_papers (
    group_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    published_by BIGINT NOT NULL,
    published_at DATETIME(3) NOT NULL,
    withdrawn_at DATETIME(3) NULL,
    PRIMARY KEY (group_id, paper_id),
    KEY idx_group_papers_paper_id_withdrawn_at_group_id (paper_id, withdrawn_at, group_id),
    KEY idx_group_papers_group_id_withdrawn_at_published_at (group_id, withdrawn_at, published_at),
    CONSTRAINT fk_group_papers_group_id FOREIGN KEY (group_id) REFERENCES research_groups (id) ON DELETE RESTRICT,
    CONSTRAINT fk_group_papers_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_group_papers_published_by FOREIGN KEY (published_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE comments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    group_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    parent_id BIGINT NULL,
    content TEXT NOT NULL,
    deleted_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    KEY idx_comments_group_id_paper_id_created_at_id (group_id, paper_id, created_at, id),
    KEY idx_comments_parent_id (parent_id),
    CONSTRAINT fk_comments_group_id FOREIGN KEY (group_id, paper_id) REFERENCES group_papers (group_id, paper_id) ON DELETE RESTRICT,
    CONSTRAINT fk_comments_author_id FOREIGN KEY (author_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_comments_parent_id FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE reading_feedback (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    group_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    KEY idx_reading_feedback_group_id_paper_id_created_at_id (group_id, paper_id, created_at, id),
    KEY idx_reading_feedback_group_id_paper_id_user_id_created_at (group_id, paper_id, user_id, created_at),
    CONSTRAINT fk_reading_feedback_group_id FOREIGN KEY (group_id, paper_id) REFERENCES group_papers (group_id, paper_id) ON DELETE RESTRICT,
    CONSTRAINT fk_reading_feedback_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
