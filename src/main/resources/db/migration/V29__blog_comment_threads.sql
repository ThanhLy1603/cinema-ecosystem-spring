UPDATE blog_comments SET status = 'ACTIVE' WHERE status IS NULL;
UPDATE blog_comments SET status = 'HIDDEN' WHERE status NOT IN ('ACTIVE', 'HIDDEN');

UPDATE blog_comments child
SET parent_id = NULL
FROM blog_comments parent
WHERE child.parent_id = parent.id AND (child.post_id <> parent.post_id OR child.id = parent.id);

ALTER TABLE blog_comments
    ALTER COLUMN status SET NOT NULL,
    ADD COLUMN request_id UUID,
    ADD CONSTRAINT chk_blog_comment_status CHECK (status IN ('ACTIVE', 'HIDDEN')),
    ADD CONSTRAINT chk_blog_comment_not_own_parent CHECK (parent_id <> id),
    ADD CONSTRAINT uq_blog_comment_post_id UNIQUE (post_id, id),
    ADD CONSTRAINT uq_blog_comment_request UNIQUE (post_id, user_id, request_id);

ALTER TABLE blog_comments
    DROP CONSTRAINT blog_comments_parent_id_fkey,
    ADD CONSTRAINT fk_blog_comment_parent_in_post
        FOREIGN KEY (post_id, parent_id) REFERENCES blog_comments (post_id, id) ON DELETE CASCADE;

CREATE INDEX idx_blog_comment_thread ON blog_comments (post_id, parent_id, id);
