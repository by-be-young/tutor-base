-- ----------------------------------------------------------------------------
-- V29 AI 助教：DeepSeek 旧模型名迁移到当前线上模型
--
-- 背景：DeepSeek 已于 2026-07-24 停止 deepseek-chat / deepseek-reasoner 模型名；
-- 当前官方 API 模型为 deepseek-flash（DeepSeek-V4.1-Flash-1214）与
-- deepseek-v4-pro（DeepSeek-V4-Pro-0813）。把已保存的旧模型名迁移到 deepseek-flash，
-- 并清空过期的连通性测试结果，让卡片回到“待测试”状态。
-- ----------------------------------------------------------------------------

SET lock_timeout = '5s';
SET statement_timeout = '30s';

UPDATE public.ai_assistant_config
SET model = 'deepseek-flash',
    last_verified_at = NULL,
    last_verify_ok = NULL,
    last_verify_message = NULL,
    updated_at = now()
WHERE provider = 'deepseek'
  AND model IN ('deepseek-chat', 'deepseek-reasoner', 'deepseek-v4-flash', 'deepseek-v4-flash-vision-exp');
