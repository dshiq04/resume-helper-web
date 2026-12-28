-- 投递分享管理页支持按企业名称 / 投递集名称分词搜索。
-- PostgreSQL 没有内置 ngram 解析器，使用 pg_trgm 三元组索引配合 LOWER(...) LIKE 实现等价的分词检索。
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS gin_applications_company_name_trgm
    ON applications USING gin (LOWER(company_name) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS gin_share_link_name_trgm
    ON share_link USING gin (LOWER(name) gin_trgm_ops);
