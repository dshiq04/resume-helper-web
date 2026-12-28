-- 通知中心 / 通知管理支持按标题分词搜索：使用 MySQL 内置 ngram 全文解析器（默认 2-gram）。
ALTER TABLE notification
    ADD FULLTEXT INDEX ft_notification_title (title) WITH PARSER ngram;
