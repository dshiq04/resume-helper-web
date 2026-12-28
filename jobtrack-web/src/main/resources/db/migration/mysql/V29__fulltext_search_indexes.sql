-- 投递台账 / 简历列表 / 招聘会 / 招聘会意向企业的搜索统一接入 ngram 全文解析器：
-- 1. 投递台账：公司、链接、岗位、备注、城市、渠道、薪资、联系人等一次关键字命中；
-- 2. 简历列表：简历名称、原始文件名与标签；
-- 3. 招聘会：名称、省市区、地址与备注；
-- 4. 招聘会意向企业及其岗位：企业名称、展位、行业、联系人、备注以及岗位信息。

ALTER TABLE applications
    ADD FULLTEXT INDEX ft_applications_search (
        company_name, link, job_title, notes, city, channel, salary, contact_name, contact_info
    ) WITH PARSER ngram;

ALTER TABLE resumes
    ADD FULLTEXT INDEX ft_resumes_search (name, file_name, tags) WITH PARSER ngram;

ALTER TABLE job_fair
    ADD FULLTEXT INDEX ft_job_fair_search (
        name, province, city, district, address, remarks
    ) WITH PARSER ngram;

ALTER TABLE job_fair_company
    ADD FULLTEXT INDEX ft_job_fair_company_search (
        company_name, booth, industry, contact, contact_phone, remark
    ) WITH PARSER ngram;

ALTER TABLE job_fair_company_position
    ADD FULLTEXT INDEX ft_job_fair_position_search (
        position, location, salary
    ) WITH PARSER ngram;
