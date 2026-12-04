# 正式库上线前脚本（只准备，未执行）

## 1. 时机

仅在**上线窗口获批、停止写入后、开放流量前**执行；不得提前对正式库运行。正式库当前 schema 为 `mili_pay_platform`。

## 2. 清理 staging seed

- SQL：`cleanup_staging_seed.sql`
- 只删除 V8 seed 的 `tenant_id='0' + user_no='U0001' + login_name='admin' + password_hash LIKE '{noop}%'` 账号，以及其 `user_session/login_log/user_role`。
- 保留 `tenant_lease('0')`、`role(ADMIN)`、`permission_code`、`role_permission`（正式管理员仍需要）。
- 幂等：重复执行不报错；执行前后 SELECT 计数。

## 3. 创建正式管理员（BCrypt）

```powershell
# 先备份（脚本强制）
.\formal-admin.ps1 -Mode cleanup -BackupFile D:\backups\formal-before-launch.sql -ConfirmFormal
.\formal-admin.ps1 -Mode create -AdminUserNo U1001 -AdminLogin opsadmin `
  -BackupFile D:\backups\formal-before-launch.sql -ConfirmFormal
```

- 数据库密码与新管理员密码均用 `Read-Host -AsSecureString` 输入，不写死、不入仓库。
- BCrypt 通过本地 `spring-security-crypto` jar + jshell 生成；临时 SQL 执行后删除。
- 新管理员 `pwd_must_change=1`，首登必须改密；改密后 `token_version+1` 并撤销旧会话。
- 若 user_no/login 已存在，脚本拒绝覆盖。

## 4. 回滚

- 正式库：停止写入，恢复执行前 `mysqldump`（`--databases mili_pay_platform`）；或按环境快照恢复。
- 清理 seed：回滚 = 从备份恢复该账号及相关行（脚本不保留明文密码）。
- 创建管理员：回滚 = 按 `user_no` 删除 `sys_user/user_role/user_session`（脚本不自动执行）。

## 5. 未执行声明

当前正式库仍有 V8 seed；本目录脚本**尚未执行**，等待上线窗口。见 Q-25。
