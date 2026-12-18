



USE classroom;

ALTER TABLE `exercise`
  ADD COLUMN `analysis` TEXT NULL COMMENT '解析，发题时选填，可为空'
  AFTER `answer`;
