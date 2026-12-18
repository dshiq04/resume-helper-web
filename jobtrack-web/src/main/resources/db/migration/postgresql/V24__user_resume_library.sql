-- 结构化个人简历升级为「简历库」：同一用户可保存多份命名简历，分别维护详情与展示开关。
-- 旧数据每人仅一份，补充默认名称后取消 user_id 唯一约束，允许一人多份。
ALTER TABLE user_resume
    ADD COLUMN IF NOT EXISTS name VARCHAR(100);

UPDATE user_resume
SET name = '默认简历'
WHERE name IS NULL OR BTRIM(name) = '';

ALTER TABLE user_resume
    ALTER COLUMN name SET NOT NULL;

DROP INDEX IF EXISTS uk_user_resume_user;
CREATE INDEX IF NOT EXISTS idx_user_resume_user ON user_resume (tenant_id, user_id);
