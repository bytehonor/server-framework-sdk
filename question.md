# server-framework-sdk 问题清单（讨论稿）

- 基线：`2.6.11`（commit `9363bd2`），评审期间的 2.7.0 批量改动已全部回撤回基线（补丁临时备份在 `/tmp/server-framework-sdk-2.7.0-wip.patch`）。
- 用途：逐条确认「是否改 / 怎么改 / 影响哪些项目」，确认一条改一条，不再一次性铺开。
- 影响面统计来自本地 `github/server`（18 个 server 目录）、`github/web`（7 个前端工程）与 `github/sdk`。

## 总览

| 编号 | 问题 | 建议 | 状态 |
| --- | --- | --- | --- |
| 1 | HTTP `limit=-1` 触发全量查询（jdbc 侧存在有意设计的“不分页”能力） | 只收口 HTTP 边界，先确认是否有人依赖 | **已解决**：只改 `RequestPager`，非正数回退默认值，上限 1000 |
| 2 | `ServerContext.env` 未赋值导致 `SpringServer.property()` 必 NPE | 只补一行赋值，其余加固拆开 | **已解决**：`init` 补 `self().env = env;` |
| 3 | 响应包装与异常映射（类级注解失效、String 返回被包装、`/error` 变成功、错误码/消息） | 分 5 个子项，先定平台 HTTP 契约 | 待讨论 |
| 4 | 启动生命周期（异步 starter、500ms、吞异常、无关闭清理） | 拆成最小改动 | 待讨论 |
| 5 | 调度器：集群失租约、公共定时池、防重入、记录时机、本地锁、管理端点 | 逐项单列 | 待讨论 |
| 6 | 请求解析：过滤操作符校验、IP 取值、参数异常风格 | 低优先级 | 待讨论 |
| 7 | 打包与测试：库内 `application.properties`、依赖边界、Feign 死配置、长睡眠测试 | 低风险，可先做测试 Tag | 部分解决：测试 Tag 已做 |

---

## 1. HTTP `limit=-1` 与 jdbc 侧的“不分页”

> 已确认：`limit=-1` 只保留给内部 `QueryCondition.all()`，HTTP 参数不允许；上限 1000。
> 修改落在 `RequestPager`：`limit < 1` 回退 `LIMIT_DEF(20)`，`limit > 1000` 截断为 `LIMIT_MAX_TOP`，`pager()` 与 `limit()` 一致；`QueryPager` / `LimitClause` / `JdbcProxyDao` 未改。

**jdbc 侧确实存在“不分页”设置，且是有意设计的内部能力，不能简单删掉：**

- `QueryCondition.all()` → `QueryPager` 的 `limit = PageLimits.LIMIT_NON (-1)`。
- `SqlConverter` → `LimitClause.of(offset, -1)`；`LimitClause.unlimited()` 为 true 时 SQL 不渲染 `LIMIT`。
- `JdbcProxyDao.doQuery()` 对 `unlimited()` 分支调用 `doQuerySelectAll()`：先 `count`，再按 `LIMIT_MAX_TOP=1000` 分片循环查询，最终**全部装入同一个 List 返回**。
- `QueryCondition.all()` 在 server 项目里共 **318 处**（缓存重建、批量任务、内部全量扫描等），属于既有正常用法。
- `LeftJoinPrepareStatement` 明确禁止 unlimited（`left join condition unlimited forbidden`）。

**问题只在 HTTP 入口把 `-1` 原样透传进了 `QueryPager`：**

- `RequestPager.pager(RequestParamMap)`：`limit = IntegerKit.optional(request.limit, 20)` → `QueryPager.of(counted, offset, limit)`；`QueryPager.setLimit()` 对 `-1` 原样保留（`LIMIT_NON`），`-2` 等负数才归一为默认 20。
- `RequestPager.limit(request)` 只做了 `> LIMIT_MAX_TOP` 截断，`limit=-1` 时返回 `-1`。
- 影响入口：`RequestParser.and/condition`（**121 处**引用）走 `RequestPager.pager(map)`；另有 **17 处** 直接调用 `RequestPager.limit/page/pager`。
- 调用方并未防御 `-1` 的例子：
  - `chain-monitor-server/.../FutureUserController.java:121-128`：`limit = RequestPager.limit(request)`，随后 `if (limit > topn) limit = topn`，`-1 > 30` 为 false，`limit=-1` 继续流入 `listSubscribesTopn(offset, limit)`。
  - `crypto-bridge-server/.../AssetKlineController.java:30-34`：`limit` 直接传给 `AssetFetchers.kline(...)`。
- 搜索 server / web / sdk 代码，未发现任何调用方主动使用 `limit=-1`（前端源码与 server 代码均无）。`spring-server-demo` 的 `UserProfileDao` 注释还提到“LeftJoinPrepareStatement 不允许不限条数”。

**待确认：**

1. 对外 HTTP 接口是否允许 `limit=-1` 全量返回？若没有任何业务依赖（代码里没搜到），建议在 `RequestPager` 层归一化非正数为默认值，不做“无限”语义。
2. 若要改，是否只改 `RequestPager`（HTTP 边界），**不动** `QueryCondition.all()` / `QueryPager` / `LimitClause` / `JdbcProxyDao`？这样内部 318 处调用不受影响。
3. 是否同时给 `limit` 加上限（例如 `LIMIT_MAX_TOP=1000`，或 `LIMIT_MAX=200`）。注意当前有 17 处手动 `RequestPager` 用法，上限值需要逐个确认是否会被业务需要突破。
4. `RequestPager.limit()` 返回 `-1` 的问题是否一并修（建议与第 1 点同一处改）。

---

## 2. `ServerContext`：原来的问题是什么

> 已确认并修改：仅在 `ServerContext.init(env)` 末尾补 `self().env = env;`，其余加固项未做。

**原始缺陷只有一处，是明确的 Bug：**

- `context/ServerContext.java` 声明了 `private Environment env;`，但 `ServerContext.init(Environment env)` 只赋值了 `name / port / id / ip`，**从未执行 `self().env = env`**（历史首个版本起就没赋值）。
- 后果：`ServerContext.getEnv()` 永远返回 `null`；`SpringServer.property(String key)`（`SpringServer.java:38-42` 直接 `getEnv().getProperty(key)`）一调用就 NPE。
- 影响面：在 server 项目中 `SpringServer.property` 使用 **0 处**、`getEnv()` 使用 **0 处**，所以是公共 API 层面的缺陷，尚未在生产代码触发。

**上一轮我额外加的改动不是原问题必需，应拆开单独评估：**

- `local.server.port`：只为解决“`server.port` 未配置/为 0 时 id 变成 `name-0`”。实际检查 17 个含配置的 server：dev/prod 的 `application-*.properties` 全部显式配置了 `server.port` 与 `spring.application.name`，目前没有这个场景，可不做。
- `bytehonor.server.ip`：是我为“IP 探测不可靠”新增的配置键，仓库里没有使用需求，建议不做。
- 网卡探测（原 `LocalEnvUtils.localIp()` 遍历所有网卡后取“最后一个”非回环非虚拟 IPv4）：是否真的命中 docker/veth/utun 取决于部署机网卡顺序，属经验问题，未在生产验证，可单列讨论，不改也不影响本次 Bug。
- `volatile` 字段、`reset()`、上下文关闭清理：属于健壮性加固，可与第 4 项一起讨论。

**待确认：** 第 2 项是否就只改成“`init` 里补 `self().env = env;`”这一行？其余加固项先不碰。

---

## 3. 响应包装与异常映射

先列出事实，**其中 HTTP 状态码一项涉及平台现有契约，需要先拍板**。

### 3.1 现状（文件与行为）

- `ResponseStandardAdvisor`（所有 18 个 server 启动类均标注 `@ServerStandard`，`@ServerBeautify` 使用 0 处）：
  - `supports`/`beforeBodyWrite` 用 `returnType.hasMethodAnnotation(...)` 判断 `@ResponseNotWrap`；注解本身声明了 `@Target({TYPE, METHOD})`，但 **类上标注不起作用**（Spring 7.1.1 `hasMethodAnnotation` 只查方法注解）。
  - 对所有非 `@ResponseNotWrap` 方法生效，包括 `@RestController` 返回 `String` 的方法：Spring 已按原返回类型选中 `StringHttpMessageConverter`，advice 把 body 换成 `JsonResponse` 后写出强转失败。现有命中点：`access-proxy-server/.../WechatController.java:18`、`common-basic-server/.../AliyunOssController.java:46`（均返回 `String` 且无注解）。
  - 无条件 `response.setStatusCode(HttpStatus.OK)`：已处于 4xx/5xx 的响应（`ResponseEntity` 错误、异常处理器、Boot 默认 `/error` 的 `BasicErrorController`）也会被改成 HTTP 200 并包成 `code=0, message=success, data=错误详情`。
  - `body == null` 时返回 422 + `code=111, message=METHOD_RETURN_NULL`。
- `GlobalExceptionAdvisor` + `ErrorConverter`：
  - 捕获 `Exception`，一律返回 `code=400, message=ex.getMessage()`；`StandardException` 的业务 `code` 被丢弃（server 项目里有 13 个 `StandardException` 子类，如 `CommonBasicServerException(3, ...)`）；NPE / SQL 等未预期异常的原始消息会透传给客户端；每个 4xx 都按 `LOG.error` 打印堆栈。
- `ResponseBeautifyAdvisor`：仅方法级 `@ResponseWrap` 生效（4 处，均在 `spring-server-demo`），同样强制 200。

### 3.2 影响面（与上一轮判断不同的地方）

- `cloud-gateway-server/.../GatewayControllerAdvisor.java:17-23` 明确写了 `@ResponseStatus(code = HttpStatus.OK)`，异常也返回 HTTP 200 + `JsonResponse.error(StandardCode.BAD_REQUEST, ...)`。
- 前端 `web/hertz-web-app/src/util/request.js:35-60`：只在 axios 的 **2xx 成功分支**里读取 `body.code`，`code !== 0` 时 `Promise.reject(body.message)`，`code === 1001`（token 过期）触发 `expired()`；非 2xx 会进入 axios error 分支（`AxiosError`，取不到业务 message，1001 逻辑也不会触发）。
- 13 个 server 引入 `spring-cloud-starter-openfeign`；Feign 接口大量直接返回 `JsonResponse<...>`（`JsonResponse<` 共 172 处，`JsonResponse.safeGet` 20 处），未发现自定义 `ErrorDecoder`。非 2xx 会走 Feign 异常/fallback，而不是返回带业务 code 的 `JsonResponse`。
- 结论：**“业务错误也返回 HTTP 200 + JsonResponse 信封”看起来是平台既有约定**，把错误改成 4xx/5xx 会同时影响所有前端调用与 13 个 Feign 服务，需要同步改前端拦截器与各服务调用方。

### 3.3 建议拆分的子项（先讨论 3.1 的契约，其余可单独改）

- **3A**：类级 `@ResponseNotWrap` / `@ResponseWrap` 失效（纯 SDK 内修复，无外部影响）。
- **3B**：`String` / `byte[]` / `Resource` 响应被包装导致强转失败（可改 advisor 判定或给两个 Controller 方法补 `@ResponseNotWrap`，需确认是否要顺带修这两个接口）。
- **3C**：`/error`、`ResponseEntity` 4xx/5xx 被强制改成 200 并包成 `code=0 success`（建议无论契约如何都修：错误响应至少不包装成成功信封）。
- **3D**：`ErrorConverter` 不泄露未预期异常消息、保留 `StandardException.code`（会改变客户端拿到的 `message` / `code`，需确认前端与 Feign 调用方是否依赖当前文案）。
- **3E**：是否保留“强制 HTTP 200”。若保留，3D 只改响应体；若改标准 HTTP 状态，需单独立项评估前端与 13 个 Feign 服务。

**待确认：** 逐项给结论（3A/3B/3C 可先做；3D 需确认；3E 建议暂不动）。

---

## 4. 启动生命周期

- `ApplicationReadyHandler.handle(context)`：在 `ApplicationReadyEvent` 阶段把 starter 丢进 `SpringTaskPoolExecutor`（静态池），先 `Sleep.millis(500)` 再执行 `SpringStarter.start()`。
- `SpringServer.bean(SpringStarter.class)` 在应用没有 `SpringStarter` Bean 时直接抛 `NoSuchBeanDefinitionException`，后面的 null 判断是死代码；17 个 server 实现了 `SpringStarter`。
- starter 抛错只被 `SafeTask` 记录日志，应用继续健康上报。
- `SpringServer.init` 在 `ApplicationReadyEvent` 才写入静态持有者，启动期间（Web 容器已随 `finishRefresh` 启动，到 ready 之间）Bean 调用 `SpringServer.bean/id()` 可能读到空上下文。
- 没有 `ContextClosedEvent` 清理：调度任务、静态持有者不会随上下文关闭停止/清理。

**待确认：** 是否改为同步执行（去掉线程池和 500ms）？starter 异常是否应当阻断启动（会影响 17 个服务，需要确认启动逻辑无瞬时失败依赖）？关闭清理是否单独做？

---

## 5. 调度器（逐项拆分）

- **5.1 集群租约失锁不恢复**：`ClusterGroupFactory.keepAlive()` 发现 `which(subject) != server` 只记日志，不清 `subject`、不停止已调度的 `ServerWork`，也不允许重新竞争 → 旧节点继续执行、新持有者同时执行。使用 `ClusterGroupScheduler` 的只有 `crypto-bridge-server`（1 处）。
- **5.2 `ServerWork` 占用公共定时池**：`ServerWork` 直接 `scheduleAtFixedRate` 到 `ScheduleTaskPoolExecutor`（线程数=CPU 核数），与每分钟的 `SpringPlanTask`、`ClusterGroupScheduler` tick 共用线程；阻塞型 work 可能拖住计划 tick。且 `SpringPlanTask` 用执行时的 `LocalDateTime.now()` 匹配，延迟跨分钟会漏掉该分钟的计划。使用 `ServerWorkScheduler` 的 9 个 server。
- **5.3 `SpringPlanPoolExecutor` / `SpringPlanTask`**：无界队列、无同计划防重入（手动 `run` 与 tick 可并发）、执行记录在提交时写入（失败也显示已执行）、单个计划异常会中断同批后续计划。使用 `SpringPlanScheduler` 的 14 个 server。
- **5.4 `SpringPlanFactory`**：以类简单名作 key，同名不同类静默覆盖；`required()` 用 `NPE(message=name)`。
- **5.5 本地锁竞态**：`CachePlanLocker` 使用 `lang-framework-sdk` 的 `SpringLocker.lock()`（`getIfPresent` 后再 `put`，非原子）。多节点部署的服务均传入 Redis 锁实现；仅 `health-monitor-server` 使用 `SpringPlanScheduler.start()` 默认本地锁（需确认是否单节点部署）。
- **5.6 调度管理端点**：`SpringServerAutoConfiguration` 无条件注册 `SchedulerController`（`/actuator/scheduler/plans|detail|pause|play|run|print/{name}`），状态变更使用 GET、无鉴权；仓库内未搜到 `/actuator/scheduler` 的调用方（可能有运维手工脚本）。`ExampleController` 同样无条件注册。
- **5.7 `TimeGroup`**：`day` 与 `week` 同时配置是 AND（标准 cron 是 OR）；`day=31` 在 2 月静默不触发；`minutes/hours/days/weeks` 构建期不校验、到 `done()` 才报错；`getCrons()` 返回内部可变列表。`TimeCronBuilder` 与 `TimeGroupBuilder` 能力重复（server 项目全部使用 `TimeGroupBuilder`，`TimeCronBuilder` 仅在 SDK 测试出现）。

**待确认：** 每一项是否改、以及改动方式；5.1/5.2/5.3 影响面明确但需要分别评审；5.6 要确认是否有运维脚本调用再决定改 POST / 加开关。

---

## 6. 请求解析其他项

- **6.1 `RequestFilter` 校验顺序与操作符**：当前先校验操作符再判断字段是否存在 → 请求里带未知参数且含 `__`（如 `utm__source=x`）会抛 400；`ValueOperator` 的 `asc`/`desc`/`between` 可通过 `codeOf` 进入过滤链路，`asc/desc` 在 SQL 渲染层抛 `no sql for operator`，`between` 渲染成单占位符非法 SQL。建议：字段不存在先丢弃；过滤场景显式拒绝 `asc/desc/between`。
- **6.2 `RequestSession.getIp`**：优先读 `Request-Ip`，其次无 `X-Forwarded-For` 处理，直接 `getRemoteAddr()`。影响面：`RequestSession.getIp` 共 39 处调用；在 server / web 的 Java/JS 代码里**未搜到任何写入 `Request-Ip` 或 `X-Forwarded-For` 的地方**，因此当前实际取到的基本都是 `getRemoteAddr()`，伪造风险取决于外部网关是否注入该头。需确认网关的实际行为后再决定是否改（也可能保持不动，仅加注释）。
- **6.3 小项**：`RequestGetter.required()` 缺失时抛 `NullPointerException(key)`（被 `ErrorConverter` 变成 `message=参数名` 的 400）；`RequestGetter.map` 对同名多值参数只取第一个；`RequestParamMap` 用 `HashMap` 与注释“有序容器”不符；`RequestFilter` 丢弃空字符串过滤值（无法按空串查询）。

---

## 7. 打包、依赖与测试

- **7.1 库 jar 内含 `src/main/resources/application.properties`**（只有一行 `spring.web.resources.add-mappings=false`）：所有 server 都有自己的 `application.properties`（当前可能优先覆盖），但若应用用 yml/纯环境变量，Boot 会加载库内这份配置并全局关闭静态资源映射。
- **7.2 `build.gradle`**：`spring-webmvc`、`spring-boot-*`、`feign-core` 是 `implementation` 但出现在公开 API 签名中；版本硬编码无 BOM；`spring-boot-health`、`spring-boot-actuator`、`configuration-processor` 未见使用；`@AutoConfigureAfter` 对这些通过 ImportSelector 导入的普通 `@Configuration` 不生效；没有 `AutoConfiguration.imports`。
- **7.3 Feign 配置未接入**：`ServerFeignConfiguration` 未被两个 ImportSelector 引入，全仓库无引用；`FeignResponseInterceptor` 是空实现且未注册；`X-Server` 头从未发送，`RequestSession.getServer()` 无调用方。
- **7.4 测试**：8 个测试类含长睡眠且没有 `@Tag`，而 `build.gradle` 默认排除 `slow` 标签：`ScheduleTaskPoolExecutorTest` 睡 1 小时、`ServerWorkTest`/`ClusterGroupTest` 各 20 分钟、`SpringPlanSchedulerTest` 约 17 分钟、`SchedulerUtilsTest` 循环睡眠、其余 7~60 秒；默认 `./gradlew test` 实际无法快速完成。缺少 Advisor 层与上下文层的测试。**（已处理：8 个测试类已补 `@Tag("slow")`，默认 `./gradlew test` 约 1 秒完成）**
- **7.5 文档**：README 一行；`doc/README.md` 是无关 SQL DDL 与依赖片段。

**待确认：** 7.4 的 `@Tag("slow")` 与 7.1/7.2 的低风险调整是否可以先做（不改变业务行为）。

---

## 建议的推进顺序

1. 第 2 项：`ServerContext` 补 `self().env = env;`（一行，零外部影响）。
2. 第 7.4 项：测试打 `slow` Tag（不动主代码），保证后续每步能快速跑 `./gradlew test`。
3. 第 1 项：确认 `limit=-1` 是否对外可用、上限值后，只改 `RequestPager`。
4. 第 3 项：先做 3A/3B/3C（不改变成功/错误信封契约），3D/3E 等平台契约确认后再谈。
5. 第 5、4、6、7 项逐项排期。
