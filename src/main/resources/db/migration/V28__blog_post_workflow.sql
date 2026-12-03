UPDATE blog_posts SET status = 'DRAFT' WHERE status IS NULL;
UPDATE blog_posts SET published_at = COALESCE(created_at, CURRENT_TIMESTAMP)
WHERE status = 'PUBLISHED' AND published_at IS NULL;

ALTER TABLE blog_posts
    ALTER COLUMN status SET DEFAULT 'DRAFT',
    ALTER COLUMN status SET NOT NULL,
    ALTER COLUMN published_at DROP DEFAULT,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_blog_posts_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'));

CREATE INDEX idx_blog_posts_published_date ON blog_posts (published_at DESC, id DESC)
WHERE status = 'PUBLISHED';
