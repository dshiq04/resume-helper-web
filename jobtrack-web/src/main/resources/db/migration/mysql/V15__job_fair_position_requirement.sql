-- 招聘会意向岗位：增加岗位要求字段，记录该岗位的技能/经验要求。
ALTER TABLE job_fair_company_position
    ADD COLUMN requirement VARCHAR(1000) NULL AFTER salary;
