-- 投递分享管理页支持按企业名称 / 投递集名称分词搜索：
-- 使用 MySQL 内置 ngram 全文解析器（默认 2-gram），实现中文名称的任意连续片段查询。
ALTER TABLE applications
    ADD FULLTEXT INDEX ft_applications_company_name (company_name) WITH PARSER ngram;

ALTER TABLE share_link
    ADD FULLTEXT INDEX ft_share_link_name (name) WITH PARSER ngram;
