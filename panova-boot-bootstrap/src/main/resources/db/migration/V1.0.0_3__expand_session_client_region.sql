-- 省市和运营商名称合并后可能超过 128 个字符，登录和代入会话都保留完整归属地
ALTER TABLE sys_login_session
    ALTER COLUMN client_region TYPE VARCHAR(256);

ALTER TABLE sys_impersonation_session
    ALTER COLUMN client_region TYPE VARCHAR(256);
