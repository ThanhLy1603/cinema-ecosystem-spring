CREATE TABLE movie_review_comments (
    id BIGSERIAL PRIMARY KEY,
    review_id BIGINT NOT NULL REFERENCES movie_reviews(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    parent_id BIGINT,
    content TEXT NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'HIDDEN')),
    request_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_movie_review_comment_not_own_parent CHECK (parent_id <> id),
    CONSTRAINT uq_movie_review_comment_review_id UNIQUE (review_id, id),
    CONSTRAINT uq_movie_review_comment_request UNIQUE (review_id, user_id, request_id),
    CONSTRAINT fk_movie_review_comment_parent FOREIGN KEY (review_id, parent_id)
        REFERENCES movie_review_comments (review_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_movie_review_comment_thread ON movie_review_comments (review_id, parent_id, id);
