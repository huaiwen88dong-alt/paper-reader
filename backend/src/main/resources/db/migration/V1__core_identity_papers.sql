CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_users_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE papers (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    title VARCHAR(300) NOT NULL,
    authors VARCHAR(500) NULL,
    abstract_text TEXT NULL,
    keywords VARCHAR(500) NULL,
    original_filename VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    file_size BIGINT NOT NULL,
    page_count INT NULL,
    parse_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    parse_error VARCHAR(500) NULL,
    index_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    index_error VARCHAR(500) NULL,
    index_version INT NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_papers_storage_key (storage_key),
    KEY idx_papers_owner_id_created_at_id (owner_id, created_at, id),
    KEY idx_papers_parse_status_updated_at (parse_status, updated_at),
    KEY idx_papers_index_status_updated_at (index_status, updated_at),
    CONSTRAINT fk_papers_owner_id FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_papers_size CHECK (file_size > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE paper_pages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    paper_id BIGINT NOT NULL,
    page_no INT NOT NULL,
    text_content MEDIUMTEXT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_paper_pages_paper_id_page_no (paper_id, page_no),
    CONSTRAINT fk_paper_pages_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE paper_chunks (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    paper_id BIGINT NOT NULL,
    paper_page_id BIGINT NOT NULL,
    index_version INT NOT NULL DEFAULT 1,
    chunk_index INT NOT NULL,
    section_path VARCHAR(500) NULL,
    start_offset INT NOT NULL,
    end_offset INT NOT NULL,
    content MEDIUMTEXT NOT NULL,
    token_count INT NOT NULL,
    strategy VARCHAR(32) NOT NULL,
    embedding_model VARCHAR(150) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_paper_chunks_paper_id_index_version_chunk_index (paper_id, index_version, chunk_index),
    KEY idx_paper_chunks_paper_page_id (paper_page_id),
    CONSTRAINT fk_paper_chunks_paper_id FOREIGN KEY (paper_id) REFERENCES papers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_paper_chunks_paper_page_id FOREIGN KEY (paper_page_id) REFERENCES paper_pages (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
