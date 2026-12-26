# server-framework-sdk 设计与使用说明

## 1. 构建与发布

- Gradle 构建，Java 17 工具链。
- 测试分层：默认跳过 `network` / `benchmark` / `slow` 标签用例，使用 `-PallTests` 全量执行。
- 发布到私有 Maven：`./gradlew publish`，坐标 `com.bytehonor.sdk:server-framework-sdk:<version>`。
- 版本变更需同步验证下游 server 编译；本 SDK 通过 `api` 暴露 `lang-framework-sdk` 与 `applet-concept-sdk`。

## 2. 包结构与职责

| 包 | 说明 |
| --- | --- |
| `context` | `SpringServer` 静态门面、`ServerContext` 节点信息（id/ip/name/port/env） |
| `listener` | `ApplicationReadyListener` 在应用就绪后初始化上下文并异步触发 `SpringStarter` |
| `scheduler` | `CronPlanScheduler` 分钟派发、`CronPlanRegistry` 注册表、`CronPlanPool` 执行池、集群组 `ClusterGroupManager` |
| `scheduler.plan.time` | `TimeGroup` / `TimeCron` 时间规则（周/日/时/分） |
| `web.advisor` | `GlobalExceptionAdvisor` + `ResponseStandardAdvisor` |
| `web.response` | 统一响应构造；`@ResponseNotWrap` 仅支持标注在方法上 |
| `web.request` | 请求参数取值、分页、过滤、参数容器 |
| `web.feign` | Feign 拦截器配置与扩展 |
| `exception` | `SpringServerException`、`ErrorConverter` 异常到响应码映射 |

## 3. 请求与响应约定

- 统一响应为 `JsonResponse`；`ErrorConverter` 的映射优先级：
  1. 业务异常 `StandardException`：保留业务码与消息，`code <= 0` 归一为 400；
  2. `IllegalArgumentException` / `SpringServerException`：400 + 原消息；
  3. Spring MVC `ErrorResponse` 及参数绑定类异常：保留 HTTP 语义与状态短语；
  4. 其他未预期异常：`FRAMEWORK_ERROR` + `SYSTEM_ERROR`，不透传底层消息。
- `RequestGetter.required*` 缺失参数抛 `IllegalArgumentException("missing parameter: <key>")`，不要使用 NPE 表达业务缺失。
- `RequestPager`：非正数 `limit` 回退默认值，超过上限截断；`offset` 与 `page` 同时存在时 `offset` 优先。
- `RequestFilter`：先按实体元数据做字段白名单，再校验操作符；未知字段（即使带未知后缀）直接丢弃；过滤允许 `eq/neq/gt/egt/lt/elt/like/like_left/like_right/in`，拒绝 `asc/desc/between`。
- `RequestParamMap` 保持插入顺序（`LinkedHashMap`）。

## 4. 调度约定

- `CronPlanScheduler` 单线程 tick 每分钟派发，业务任务由 `CronPlanPool`（2 线程）执行。
- `CronPlanRegistry` 使用 plan 类简名作为 key：重名注册 fail-fast；`required(name)` 不存在时抛 `IllegalArgumentException("plan not found: <name>")`。
- `CronPlanTrigger` 按计划简名加 15 秒进程内锁做短时防抖去重：锁窗口内重复提交跳过并告警；提交成功后即写入 `CronPlanRunRecordCache`，不追踪内部执行是否成功；`plan.create`/线程池提交失败会释放本次锁且不记录。
- `TimeGroup` 规则：`minutes`（0-59）、`hours`（0-23）、`days`（1-31）、`weeks`（1-7），允许 `SchedulerConstants.ANY(-1)` 通配；非法值在 builder 调用时立即抛 `SpringServerException`；`days` 与 `weeks` 不允许同时指定（匹配为 AND 而非标准 cron 的 OR，避免误用）。
- `TimeGroup.getCrons()` 返回不可变视图。

## 5. 遗留问题跟踪

未完成的评审项与背景说明见仓库根目录 `question.md`；改动前请按“确认一条改一条”的方式推进。
