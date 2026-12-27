# DSH 插件安装组合风险检测系统

基于插件元数据、SemVer 版本约束和约束满足问题（CSP）的插件安装组合风险检测系统。

项目通过插件依赖声明解析、版本约束求交、不可满足子集（MUS）提取、人工互斥关系审核和组合检查，识别插件安装组合中的元数据约束风险。

> **检测边界：** 本系统基于已登记、已审核的插件元数据和版本约束进行分析，不执行插件真实安装，也不保证真实运行环境中的兼容性。自动分析得到的是声明层面的潜在约束冲突，不应直接解释为已经证实的运行故障。

## 1. 项目能力

### 插件生态与公开查询

- 插件检索：名称、作者前缀、包名、仓库地址和关键词组合查询。
- 插件详情：插件版本、宿主兼容声明、依赖约束、人工关系和已审核冲突候选。
- 公开统计：插件规模、依赖覆盖、解析状态、冲突候选和算法运行统计。

### 插件发布与兼容声明

- 发布者管理本人插件及版本。
- 提交依赖约束和宿主兼容声明。
- 支持单条及批量宿主兼容声明提交。
- 支持宿主新版本兼容性重新确认。
- 未审核声明不参与正式组合检查。

### 数学约束分析

- 保留依赖约束原始表达式。
- 支持 SemVer 比较器与 `||` 析取分支。
- 按依赖模块分组执行约束求交。
- 识别 SAT / UNSAT / UNKNOWN 结果。
- 对不可满足约束集合执行删除式 MUS 提取。
- MUS 结果为包含意义下极小的不可满足子集，不承诺最小基数或枚举全部 MUS。

### 组合检查与历史

- 支持访客匿名组合检查和登录用户保存检查记录。
- 对插件组合执行宿主兼容性、依赖约束、人工互斥和未知声明检查。
- 生成包含冲突模块、MUS 成员和原始约束证据的报告。
- 支持历史检查记录和报告查询。

### 管理与审计

- 管理员管理宿主版本、系统账号、插件上下架和归属转移。
- 审核插件、兼容声明、人工关系和自动约束冲突候选。
- 支持人工关系撤销。
- 支持元数据导入、导入历史、明细和错误导出。
- 支持全量依赖约束分析任务。
- 记录关键业务操作审计日志。
- 密码重置或账号禁用后，使此前签发的 JWT 失效。

## 2. 技术栈

### 后端

- Java 21
- Spring Boot 4.2.1
- Spring Web MVC
- Spring Data JPA
- Spring Security
- MySQL 9.1
- Maven

### 前端

- Vue 3
- TypeScript
- Vite
- Element Plus
- Pinia
- Vue Router
- ECharts

## 3. 项目目录

```text
.
├── docs/
│   ├── system-spec-v2.0.md
│   ├── dev-progress.md
│   ├── handoff.md
│   ├── final-acceptance.md
│   └── sample-data/
├── frontend/
├── scripts/
│   └── e2e/
├── src/
│   ├── main/
│   │   ├── java/
│   │   └── resources/
│   │       └── db/manual/
│   └── test/
├── pom.xml
├── mvnw
├── mvnw.cmd
└── README.md
```

## 4. 环境要求

- JDK 21
- MySQL 9.1（或经验证兼容的 MySQL 版本）
- Node.js / npm
- Windows PowerShell 5.1 或其他可运行项目脚本的终端

## 5. 本地配置

复制：

`src/main/resources/application.properties.example`

为：

`src/main/resources/application.properties`

再填写本地 MySQL 连接配置。

**不要将真实数据库用户名、密码、JWT 密钥或其他凭据提交到 Git。**

首次管理员初始化默认关闭。需要初始化时，通过进程环境变量配置：

- `DSH_ADMIN_BOOTSTRAP_ENABLED=true`
- `DSH_ADMIN_BOOTSTRAP_USERNAME`
- `DSH_ADMIN_BOOTSTRAP_PASSWORD`

密码应通过安全输入方式提供，不应写入脚本、命令历史或仓库文件。初始化成功后清除相关环境变量。具体密码策略和初始化行为以 `AdminBootstrapRunner` 实现为准。

## 6. 数据库说明

当前仓库包含 `src/main/resources/db/manual/` 下的 V14–V23 手工增量 SQL。

这些脚本不是自动迁移工具管理的完整数据库版本链。当前仓库尚未提供从空数据库创建全部业务表的 V1–V13 基线脚本，因此：

- 已有数据库升级前必须备份。
- 执行增量 SQL 前应核对当前表结构、索引和字段。
- 不应在未核实数据库版本时盲目重复执行 `ALTER TABLE`。
- 新环境初始化应先确认基线建库方式，再按顺序执行适用的增量脚本。
- 不要将 Hibernate `ddl-auto=update` 的测试建表结果当作正式生产迁移验收。

详细情况见 `docs/final-acceptance.md`。

## 7. 后端构建与测试

在项目根目录执行：

```powershell
mvn -o -B -DskipTests test-compile
mvn -o -B -DargLine="-Xmx320m -XX:+UseSerialGC" test
```

也可以使用项目 Maven Wrapper：

```powershell
.\mvnw.cmd -o -B -DskipTests test-compile
.\mvnw.cmd -o -B -DargLine="-Xmx320m -XX:+UseSerialGC" test
```

F7 最终全量回归为 595 项测试全部通过（2026-12-28）：test-compile 成功；AdminUserServiceTest 11 项、MySqlAdminUserManagementIntegrationTest 1 项、JwtSessionVersionTest 5 项与全量回归均通过；前端 type-check/build 成功。详见 `docs/final-acceptance.md`。

## 8. 前端检查

```powershell
cd frontend
npm install
npm run type-check
npm run build
```

若本地存在与 `package-lock.json` 一致的依赖锁文件，也可使用：

```powershell
npm ci
```

## 9. E2E 脚本

` scripts/e2e/ ` 提供本地隔离数据库、认证边界和业务闭环验证脚本。

执行前应检查脚本参数、数据库连接和本机环境。E2E 使用隔离测试库，不应直接指向生产数据库。

真实 HTTP 验收记录和已知浏览器环境限制见 `docs/handoff.md` 与 `docs/final-acceptance.md`。

## 10. 验收文档

- 系统规格：`docs/system-spec-v2.0.md`
- 开发进度：`docs/dev-progress.md`
- 开发交接：`docs/handoff.md`
- 最终验收：`docs/final-acceptance.md`

## 11. 项目边界与待完成外部条件

以下事项不应与已完成的代码功能混为一谈：

1. 真实 3935 条插件元数据快照尚需提供并执行实际导入、分析和抽样核验。
2. 数据库全新初始化和旧库升级需要补齐基线方案并在隔离 MySQL 环境验证。
3. 浏览器文件上传曾受浏览器扩展文件访问权限限制，需在实际演示环境复验。
4. F7 最终回归已执行：后端 test-compile 成功；595 项全量测试 0 failures / 0 errors / 0 skipped；前端 type-check/build 成功。

本项目的功能验收不等同于真实生态数据规模实验、生产数据库迁移验收或生产部署验收。