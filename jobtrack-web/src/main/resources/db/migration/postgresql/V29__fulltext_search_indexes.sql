-- 投递台账 / 简历列表 / 招聘会 / 招聘会意向企业搜索的 PostgreSQL 等价实现：
-- 使用 pg_trgm 三元组索引配合 LOWER(...) LIKE，实现中文连续片段匹配。
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS gin_applications_link_trgm
    ON applications USING gin (LOWER(link) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_job_title_trgm
    ON applications USING gin (LOWER(job_title) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_notes_trgm
    ON applications USING gin (LOWER(notes) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_city_trgm
    ON applications USING gin (LOWER(city) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_channel_trgm
    ON applications USING gin (LOWER(channel) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_salary_trgm
    ON applications USING gin (LOWER(salary) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_contact_name_trgm
    ON applications USING gin (LOWER(contact_name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_applications_contact_info_trgm
    ON applications USING gin (LOWER(contact_info) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS gin_resumes_name_trgm
    ON resumes USING gin (LOWER(name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_resumes_file_name_trgm
    ON resumes USING gin (LOWER(file_name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_resumes_tags_trgm
    ON resumes USING gin (LOWER(tags) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS gin_job_fair_name_trgm
    ON job_fair USING gin (LOWER(name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_province_trgm
    ON job_fair USING gin (LOWER(province) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_city_trgm
    ON job_fair USING gin (LOWER(city) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_district_trgm
    ON job_fair USING gin (LOWER(district) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_address_trgm
    ON job_fair USING gin (LOWER(address) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_remarks_trgm
    ON job_fair USING gin (LOWER(remarks) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS gin_job_fair_company_name_trgm
    ON job_fair_company USING gin (LOWER(company_name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_company_booth_trgm
    ON job_fair_company USING gin (LOWER(booth) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_company_industry_trgm
    ON job_fair_company USING gin (LOWER(industry) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_company_contact_trgm
    ON job_fair_company USING gin (LOWER(contact) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_company_phone_trgm
    ON job_fair_company USING gin (LOWER(contact_phone) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_company_remark_trgm
    ON job_fair_company USING gin (LOWER(remark) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS gin_job_fair_position_position_trgm
    ON job_fair_company_position USING gin (LOWER(position) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_position_location_trgm
    ON job_fair_company_position USING gin (LOWER(location) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS gin_job_fair_position_salary_trgm
    ON job_fair_company_position USING gin (LOWER(salary) gin_trgm_ops);
