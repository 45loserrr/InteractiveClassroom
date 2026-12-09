-- 给已有的 exercise 表加 analysis 列（不重建表，不丢数据）
-- 新库直接用 V1__init.sql 即可。
-- 执行：mysql -u root -p classroom < V2__add_analysis.sql

USE classroom;

ALTER TABLE `exercise`
  ADD COLUMN `analysis` TEXT NULL COMMENT '解析，发题时选填，可为空'
  AFTER `answer`;
