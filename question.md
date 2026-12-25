# server-framework-sdk 问题清单（讨论稿）

- 基线：`2.6.11`（commit `9363bd2`），评审期间的 2.7.0 批量改动已全部回撤回基线（补丁临时备份在 `/tmp/server-framework-sdk-2.7.0-wip.patch`）。
- 用途：逐条确认「是否改 / 怎么改 / 影响哪些项目」，确认一条改一条，不再一次性铺开。
- 影响面统计来自本地 `github/server`（18 个 server 目录）、`github/web`（7 个前端工程）与 `github/sdk`。

## 总览

| 编号 | 问题 | 建议 | 状态 |
| --- | --- | --- | --- |
| 1 | HTTP `limit=-1` 触发全量查询（jdbc 侧存在有意设计的“不分页”能力） | 只收口 HTTP 边界，先确认是否有人依赖 | **已解决**：只改 `RequestPager`，非正数回退默认值，上限 1000 |
| 2 | `ServerContext.env` 未赋值导致 `SpringServer.property()` 必 NPE | 只补一行赋值，其余加固拆开 | **已解决**：`init` 补 `self().env = env;` |
| 3 | 响应包装与异常映射（类级注解、String 返回、`/error` 变成功、错误码/消息） | 分 5 个子项，先定平台 HTTP 契约 | 已解决：3A、3B、3C、3D、3F 按 3.4 实施；3E 搁置；ServerBeautify 线已按 3.5 清理 |
| 4 | 启动生命周期（异步 starter、500ms、吞异常、无关闭清理） | 拆成最小改动 | 待讨论 |
| 5 | 调度器：集群失租约、公共定时池、防重入、记录时机、本地锁、管理端点 | 逐项单列 | 讨论中：5.1 已实施；5.2/5.6 P1，5.3/5.4 P2，5.5/5.7 P3 待讨论 |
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

## 3. 响应包装与异常映射（讨论中）

### 3.1 已澄清 / 已定调

- **3A 类级注解**：`@ResponseNotWrap` / `@ResponseWrap` 仅方法级生效，按当前设计，不算缺陷。
  - 备注（可选，不改行为）：两个注解的 `@Target` 仍写着 `{TYPE, METHOD}`，容易误以为类上可写；可考虑去掉 `TYPE` 或在 Javadoc 说明，待定。
- **3E 强制 HTTP 200**：搁置，本轮不讨论（平台既有契约证据见 3.4）。

### 3.2 `String` 返回被包装：实际是 Accept 依赖，不是必然报错

用 MockMvc standalone 复现（`ResponseStandardAdvisor` + `GlobalExceptionAdvisor` + 一个与 `access-proxy-server/.../WechatController.java:18` 相同的 `@RestController` 方法 `public String login()` 返回 `"redirect:https://www.bytehonor.cn"`），同一路径不同 `Accept` 的结果：

| Accept | 选中媒体类型 | 结果 |
| --- | --- | --- |
| `text/html`（浏览器默认） | text/html | `beforeBodyWrite` 命中 `MediaType.TEXT_HTML.equals(selectedContentType)` 提前 `return body` → 原字符串正常返回 |
| `*/*`（curl 默认） | text/plain | 不命中 HTML 分支 → 包装成 `JsonResponse` → `StringHttpMessageConverter` 强转失败 → `ClassCastException` 被 `GlobalExceptionAdvisor` 兜住 → HTTP 200 + `{"code":400,"message":"class ...JsonResponse cannot be cast to class java.lang.String ..."}` |
| `text/plain` | text/plain | 同上，MockMvc 直接抛 `ServletException: Request processing failed: ClassCastException...` |
| 浏览器完整 Accept（`text/html,application/xhtml+xml,...,*/*;q=0.8`） | text/html | 同第一行，正常返回原字符串 |

- 结论：浏览器访问返回字符串、`Accept: */*` 触发 `ClassCastException`，两种情况同时成立；上一轮“必然 CCE”的表述不准确，已更正。

**线上调用验证（2026-12-25，curl 实测）：**

- `GET https://proxy.bytehonor.com/wechat/login`（`WechatController.loginCallback`）：
  - `Accept: text/html` → HTTP 200，`Content-Type: text/html;charset=UTF-8`，body：`redirect:https://www.bytehonor.cn`
  - `Accept: */*` → HTTP 200，`Content-Type: application/json`，body：`{"code":400,"data":null,"message":"class com.bytehonor.sdk.concept.applet.response.JsonResponse cannot be cast to class java.lang.String ( ... LaunchedClassLoader @279f2327 ...)"}`（异常原文、类加载器信息泄露给调用方）
  - `Accept: application/json` → 同上
  - `Accept: text/plain` → HTTP 406，响应头 `Accept: application/json, application/*+json`
- `POST https://api.bytehonor.com/cbs/aliyun/oss/callback?token=***`（`common-basic-server/AliyunOssController.actionCallback`，未带 OSS 签名头，因此走异常分支，未到达 `return tip` 的 String 成功路径）：
  - `Accept: */*` → HTTP 200，`{"code":400,"data":null,"message":"done"}`（源码 `throw new CommonBasicServerException(0, "done")`，业务 code=0 被丢弃、统一成 400，正好印证 3D 的问题）
  - `Accept: text/html` → HTTP 500 Whitelabel HTML 页（异常处理器返回 `JsonResponse` 但 `Accept: text/html` 无法匹配 Jackson 写出，兜底落到 `/error`，见 3F）
  - 该接口成功分支返回 `String`，若 OSS 回调的 Accept 为 `*/*`，按 `WechatController` 同样路径会触发 String 强转失败，因此 3B 对该接口同样适用。
- 命中点（`@RestController` 返回 `String` 且未标注 `@ResponseNotWrap`）：`access-proxy-server/.../WechatController.java:18`、`common-basic-server/.../AliyunOssController.java:46`。
- 附带观察（与 SDK 无关）：`WechatController.loginCallback` 在 `@RestController` 中返回 `"redirect:..."` 只会输出纯文本，不会产生 HTTP 重定向。
- **待确认（3B）**：修哪一层？
  - A（SDK 层）：`ResponseStandardAdvisor` / `ResponseBeautifyAdvisor` 跳过非 JSON 能力的转换器（或跳过 `String` / `byte[]` / `Resource` 返回类型），不再包装。
  - B（业务层）：只给上述两个方法补 `@ResponseNotWrap`，不改 SDK。
  - C：A + B。
  - 不做 A 的话，任何新增返回 `String` 的 `@RestController` 在 `Accept: */*` 下都会复现，并把 `ClassCastException` 原文返回客户端。

### 3.3 仍待讨论

- **3C**：`/error`、`ResponseEntity` 4xx/5xx 被 `ResponseStandardAdvisor` 强制改成 200 并包成 `code=0, message=success, data=错误详情`。建议无论信封契约如何都修：错误响应至少不包装成成功；需确认影响面。
- **3D**：`ErrorConverter` 对未预期异常透传 `ex.getMessage()`、丢弃 `StandardException.code`；`GlobalExceptionAdvisor` 对所有 4xx 打 error 堆栈。若 3E 搁置，只改响应体 `message`/`code` 与日志级别，不改 HTTP 状态；需要确认前端与 Feign 调用方是否依赖当前 `message`/`code`。
- **3E（搁置）**：强制 HTTP 200。相关证据：`cloud-gateway-server/.../GatewayControllerAdvisor.java` 使用 `@ResponseStatus(HttpStatus.OK)`；前端 `web/hertz-web-app/src/util/request.js` 只在 2xx 分支读取 `body.code`（`code !== 0` reject message，`code === 1001` 触发过期）；13 个 server 使用 OpenFeign，`JsonResponse<` 172 处、`JsonResponse.safeGet` 20 处、无自定义 `ErrorDecoder`。
- **3F（新发现，随 3D 一起讨论）**：异常处理器只输出 `JsonResponse`，当请求 `Accept: text/html` 时内容协商失败，最终返回 HTTP 500 Whitelabel HTML 页（线上 `actionCallback` 已复现）。需要决定：给 `GlobalExceptionAdvisor` 指定 `produces = application/json` 强制响应类型，或接受该行为（浏览器直接访问错误接口时表现为 500 页面）。

### 3.4 修改建议（基于实测，待确认后分三批实施）

> 状态：已按以下方案实施并验证（`./gradlew test --offline` 70 个用例全部通过）。
> 改动文件：`AdvisorSupport`（新增）、`ResponseStandardAdvisor`、`ResponseBeautifyAdvisor`、`ErrorConverter`、`GlobalExceptionAdvisor`、`ResponseNotWrap`、`ResponseWrap`，以及对应单元测试；未改任何 server 项目代码。
> 实施差异：3A 改为 `@Target(ElementType.METHOD)` 并补充 Javadoc 说明。

原则：维持“业务响应 HTTP 200 + JsonResponse 信封”的既有契约（3E 搁置），不改前端与 Feign；只修 SDK 对非 JSON 响应、既有错误响应、异常信息的错误处理。

1. **3B（String / 原始响应）— 方案 A，只改 SDK**
   - `ResponseStandardAdvisor` / `ResponseBeautifyAdvisor` 的 `supports` 增加转换器能力判断：仅当 `converterType` 是能写任意对象的转换器（Spring 7 中 `SmartHttpMessageConverter` 或 `GenericHttpMessageConverter` 的实现，如 Jackson）才包装；`StringHttpMessageConverter` 等只继承 `AbstractHttpMessageConverter` 的转换器直接 `supports=false`，`beforeBodyWrite` 不再执行。
   - 不改 `WechatController` / `AliyunOssController`，两个方法在任意 `Accept` 下都直接返回原始 `String`（`text/html` 与 `*/*` 行为一致，`text/plain` 不再 406）。
   - 可选：再给这两个方法补 `@ResponseNotWrap` 明确意图（非必需）。
2. **3C（`/error`、`ResponseEntity` 错误被改成功）**
   - 两个 Advisor 的 `beforeBodyWrite` 开头加守卫：当前响应状态码 `>= 400` 时直接 `return body`，不包装、不改状态码；其余逻辑保持不变（`GlobalExceptionAdvisor` 的 HTTP 200 信封不受影响，3E 仍搁置）。
   - 实测当前：`ResponseEntity.status(404).body(map)` 会变成 HTTP 200 + `{"code":0,"message":"success","data":{"status":404,...}}`；加守卫后应保持原 404 与原始 body。
   - 影响：未映射路径、容器级错误不再是 HTTP 200 成功信封，而是真实 404/500 + Boot 默认错误体。18 个 server 中未发现 `ResponseEntity` 与 `@ResponseStatus` 用法（除 gateway 自己的 advisor），影响仅在框架默认错误响应。
3. **3D + 3F（异常映射、消息泄露、`Accept: text/html`）**
   - `ErrorConverter` 分类：
     - `StandardException`：保留业务 `code` 与业务 `message`；`code <= 0` 时归一为 `400`（防止线上 `CommonBasicServerException(0, "done")` 被当成成功）。
     - `IllegalArgumentException` / `SpringServerException`：`400` + 原校验消息。
     - Spring MVC `ErrorResponse` / `HttpMessageNotReadableException` / `TypeMismatchException` / `ServletRequestBindingException`：对应状态码（400/404/405/415…）+ 状态短语，不透传底层异常细节。
     - 其他未预期异常：`101 FRAMEWORK_ERROR` + `"SYSTEM_ERROR"`（复用现有 `ErrorConverter.error()` 约定，不透传 `ex.getMessage()`）。
   - `GlobalExceptionAdvisor`：返回 `ResponseEntity`，显式 `.contentType(MediaType.APPLICATION_JSON)`，HTTP 状态保持 200；4xx/业务异常按 `warn` 只记消息不打印堆栈，未预期异常按 `error` 打堆栈。
   - 实测验证：`ResponseEntity.ok().contentType(APPLICATION_JSON).body(...)` 在 `Accept: text/html` / `*/*` / `application/json` 下均返回 200 + `application/json` 信封，`text/html` 不再出现 500 Whitelabel。
   - 影响：前端 `request.js` 只判断 `code !== 0` 与 `code === 1001`，未发现按 `code === 400` 判断的逻辑；Feign `JsonResponse.safeGet` 对任意非 0 均抛错，行为兼容。未预期异常消息变为 `SYSTEM_ERROR`，不再泄露内部信息。
   - 业务侧遗留（本次 SDK 不改，建议另开）：`common-basic-server` 的 `AliyunOssController.actionCallback` 失败时 `code` 初始为 0 且 `tip="done"` 语义混乱，`CallbackHandler.process` 直接 `Integer.parseInt(request.getHeader("content-length"))` 也可能 NPE/NFE，属“年久失修”的 Controller 代码。
4. **3A（可选）**：`@ResponseNotWrap` / `@ResponseWrap` 的 `@Target` 从 `{TYPE, METHOD}` 改为 `METHOD`（或 Javadoc 注明仅方法级生效），不改行为。

建议按 `3B → 3C → 3D+3F` 分三批提交，每批只动 2~3 个 SDK 文件 + 对应单元测试。

### 3.5 ServerBeautify 线清理（已实施）

确认结果：

- `@ServerBeautify` 全仓库 **0 处**使用；`SpringBeautifyAutoConfiguration` / `ServerBeautifyImportSelector` 只被 `ServerBeautify` 注解引用。
- `ResponseBeautifyAdvisor` 只被 `SpringBeautifyAutoConfiguration` 引用。
- `@ResponseWrap` 只被 `spring-demo/spring-server-demo/.../UserProfileController.java` 的 4 个方法引用；而该应用启动类标注的是 `@ServerStandard`，`@ResponseWrap` 实际不生效（删除前后行为一致）。
- 新网关 `cloud-gateway-server` 基于 WebFlux（`spring-boot-starter-webflux` + `spring-cloud-starter-gateway-server-webflux`），`build.gradle` 不依赖 `server-framework-sdk`，仅 `@SpringBootApplication`，未使用该模式。

清理内容：

- 删除 SDK 文件：`annotation/ServerBeautify.java`、`annotation/ResponseWrap.java`、`web/selector/ServerBeautifyImportSelector.java`、`web/selector/SpringBeautifyAutoConfiguration.java`、`web/advisor/ResponseBeautifyAdvisor.java`。
- 清理 `server/spring-demo/spring-server-demo/.../UserProfileController.java` 中的 `@ResponseWrap` import 与 4 处注解（无行为变化）。
- 清理 `ResponseStandardAdvisorTest` 中与 Beautify 相关的测试与内部类。

---

## 4. 启动生命周期

- `ApplicationReadyHandler.handle(context)`：在 `ApplicationReadyEvent` 阶段把 starter 丢进 `SpringTaskPoolExecutor`（静态池），先 `Sleep.millis(500)` 再执行 `SpringStarter.start()`。
- `SpringServer.bean(SpringStarter.class)` 在应用没有 `SpringStarter` Bean 时直接抛 `NoSuchBeanDefinitionException`，后面的 null 判断是死代码；17 个 server 实现了 `SpringStarter`。
- starter 抛错只被 `SafeTask` 记录日志，应用继续健康上报。
- `SpringServer.init` 在 `ApplicationReadyEvent` 才写入静态持有者，启动期间（Web 容器已随 `finishRefresh` 启动，到 ready 之间）Bean 调用 `SpringServer.bean/id()` 可能读到空上下文。
- 没有 `ContextClosedEvent` 清理：调度任务、静态持有者不会随上下文关闭停止/清理。

**待确认：** 是否改为同步执行（去掉线程池和 500ms）？starter 异常是否应当阻断启动（会影响 17 个服务，需要确认启动逻辑无瞬时失败依赖）？关闭清理是否单独做？

---

## 5. 调度器（逐项拆分，prod 正在运行）

**优先级总览（按“现网影响 × 触发概率 × 修复风险”排序）**

| 优先级 | 项 | 摘要 | 使用/影响面 |
| --- | --- | --- | --- |
| **P0** | 5.1 | 集群租约失锁后旧节点不停止、新节点接管 → work 重复执行且旧节点不会自愈 | `crypto-bridge-server`（3 个 group / 10 个 ServerWork） |
| **P1** | 5.2 | `ServerWork` 阻塞公共定时池，计划 tick 延迟跨分钟会漏执行 | 9 个 server 使用 `ServerWorkScheduler`；与 14 个使用 Plan 的服务共用 `ScheduleTaskPoolExecutor` |
| **P1（安全，先确认）** | 5.6 | 调度管理端点默认暴露、GET 改状态、无鉴权 | 所有 server 自动注册；仓库内未搜到调用方，需确认运维脚本/网关暴露 |
| **P2** | 5.3 | Plan 执行池无防重入、单 plan 异常中断同批 tick、记录在提交时写入、无界队列 | 14 个 server 使用 `SpringPlanScheduler` |
| **P2** | 5.4 | Plan 以简单类名作 key、`required()` 抛 NPE | 全量；已核对当前 14 个有 plan 的 server 无同名 plan |
| **P3** | 5.5 | 本地锁非原子；默认本地锁仅在 1 个服务使用 | 仅 `health-monitor-server`（默认本地锁，1 个 plan）；其余 13 个均传 Redis 锁 |
| **P3** | 5.7 | TimeGroup 语义/校验/可变视图，`TimeCronBuilder` 重复 API | 当前无服务同时配 day+week；day 取值为 2/11/12/22；`TimeCronBuilder` 无服务使用 |

**逐项明细：**

- **5.1（P0）集群租约失锁不恢复**：`ClusterGroupFactory.keepAlive()` 发现 `which(subject) != server` 只记日志，不清 `subject`、不停止已调度的 `ServerWork`，也不允许重新竞争 → 旧节点继续执行、新持有者同时执行且旧节点永不自愈。使用 `ClusterGroupScheduler` 的只有 `crypto-bridge-server`（Binance/OKX/Cex 3 个 group，共 10 个 `ServerWork`）。触发场景：Redis 重启/闪断丢 key、续约失败（GC/网络抖动）、多节点滚动期间。另：租约 TTL=2 分钟、续约周期=1 分钟，节点宕机后最多 2 分钟才被接管，需确认交易/资产类任务能否接受。

  **5.1 讨论记录（2026-12-25）：**

  - 三种调度模式定位确认：a) **plan**：集群内随机一个节点执行某项工作（`SpringPlanScheduler` + RedisPlanLocker）；b) **单机任务**：集群每个节点都执行（`ServerWorkScheduler`，无集群互斥）；c) **集群组任务**：每个节点竞争一个 group，持有期间持续执行（`ClusterGroupScheduler`）。
  - 节点标识：`ClusterGroupScheduler.starter(SpringServer.id(), ...)`，`id = spring.application.name + "-" + 实际端口`；crypto-bridge `shell/start.sh` 按机器分配不同端口（server001→45010、server005→45050…），因此同服务不同节点 id 唯一，同机器同端口重启后 id 不变。
  - 线上 `crypto-bridge-server`：**3 个节点 / 3 个 group**（此前 4 个节点时有 1 个空闲节点）；用户确认“失锁后等下一轮自由竞争，部署快时原节点继续持有，4 节点启动慢被抢走属正常”。
  - 现状问题细化：
    1. `findWork()` 仅调用 `lock()`（`setIfAbsent`），key 未过期必失败。同 id 节点重启后即使 Redis 中仍是自己的 id，也要等 TTL 过期后的下一次 tick 才能重新拿到 group（等待约 1~2 分钟，期间该 group 的 works 不执行），“操作快时原服务继续持有”目前并无无缝接管。
    2. `keepAlive()` 发现 `which != server` 只记日志，不停止 works、不清 `subject`，旧节点永久继续执行且不再参与竞争 → 与新持有者重复执行。
    3. 若 key 恰好过期（`which == null`）但无其他节点持有，当前 `keepAlive` 不会重新续约；若简单实现为“失锁即停止”，会误伤本节点（可立即 `lock` 占回，无需停 works）。
    4. **3 节点 / 3 group 没有空闲节点**：每个节点 `subject` 非空后 `findWork` 直接 return，任一节点宕机后其 group 无人接管（4 节点时的空闲节点才会接管）。
  - 拟议语义（待确认）：
    - `findWork`：`lock` 失败时若 `which(key) == server` → 视为本节点重启遗留租约，直接接管（设 subject、start works、续约），实现快速重启无缝续持。
    - `keepAlive`：`which == server` → 续约；`which == null` → 当场 `lock` 重新占回并续约（不停止 works）；`which` 为其他节点 → 停止本地 works（`cancel(false)`，在途一次执行完）、清空 `subject`，下一轮 tick 自由竞争。
    - **设计约束（用户确认）**：一个节点只能持有一个 group；部署节点数必然 `>= group 数`（当前为省成本，节点数 `== group 数`）。因此不引入单节点多 group；节点数等于 group 数时单节点宕机其 group 无人接管属预期，需要备用接管时通过扩容节点数 `> group 数` 实现（空闲节点 `subject` 为空，会在 TTL 过期后竞争接管）。
    - 补充说明（`which == null` 是否可能）：`keepAlive()` 只在本地 `subject` 非空时执行，本地持有不变式成立；但 Redis 侧不保证 key 一定存在，`which(subject)` 可能返回 `null`：① Redis 重启/主从切换丢 key、驱逐或人工删除；② tick 延迟（公共调度池线程被 work 占满、长 GC、容器暂停）或上次续约失败导致 TTL 过期（TTL=2min、续约周期=1min）；③ `expireAt` 为 void，key 恰在 `which` 与 `expireAt` 之间过期时续约静默失败，下一 tick 即读到 null；④ 应用与 Redis 时钟偏差会让绝对时间 `expireAt(now+locks)` 实际 TTL 变短。因此 `which == null` 是真实可达分支：先尝试 `lock` 原子占回，成功则继续持有（不停止 works，仅告警），失败则说明检查与抢锁之间已被其他节点抢走，按失锁处理（停止本地 works、清空 subject）。
  - **已实施（2026-12-25）**：
    - `ServerWork.schedule()` 返回 `ScheduledFuture<?>`；`ServerWorkFactory` 记录调度句柄并新增 `stop()`（`cancel(false)`，在途一次执行完），`play()` 先停旧句柄再调度且单 work 失败不影响其余；`ClusterGroup.stop()` 委托取消。
    - `ClusterGroupFactory.findWork()`：`lock` 失败且 `which == server` 时接管重启遗留租约并 `expireAt` 续约。
    - `ClusterGroupFactory.keepAlive()`：`which == server` 续约；`which == null` 先尝试 `lock` 原子占回（成功不停止 works）；其余情况（其他节点持有或占回失败）调用 `release`：停止本地 works、清空 `subject`，下一轮 tick 自由竞争。
    - 单测 `ClusterGroupFactoryTest` 覆盖 4 个分支：重启接管、被抢后停 works 并可重新竞争、key 过期占回不断流、判空后被抢走则释放。
    - 本轮未做（后续可选加固）：`which` 与 `expireAt` 非原子的极小概率竞态（需改 `SpringWorkLocker.expireAt` 返回结果或 Lua 脚本）。
- **5.2（P1）`ServerWork` 占用公共定时池**：`ServerWork` 直接 `scheduleAtFixedRate` 到 `ScheduleTaskPoolExecutor`（线程数=CPU 核数），与每分钟的 `SpringPlanTask`、`ClusterGroupScheduler` tick 共用线程；阻塞型 work（HTTP/DB）可能拖住计划 tick。`SpringPlanTask` 用执行时的 `LocalDateTime.now()` 匹配，延迟跨分钟会直接跳过该分钟计划。使用 `ServerWorkScheduler` 的 9 个 server（work 最多的是 `crypto-bridge-server` 10 个）；14 个使用 `SpringPlanScheduler` 的服务（`media-monitor-server` 24 个 plan、`stock-source-server` 19 个、`user-center-server` 12 个、`chain-monitor-server` 11 个等）都受影响。
- **5.3（P2）`SpringPlanPoolExecutor` / `SpringPlanTask`**：无界队列；无同计划防重入（计划执行超过 1 分钟时下一分钟 tick 重叠，手动 `run` 与 tick 可并发）；单个 `plan.create()` 异常会中断同批后续计划；执行记录在提交时写入（失败也显示已执行）；无优雅关闭。
- **5.4（P2）`SpringPlanFactory`**：以类简单名作 key，同名不同类静默覆盖（当前各服务未发现同名 plan，属防呆）；`required()` 用 `NPE(message=name)`，管理接口传未知名称时提示不明确（3D 改动后 NPE 会变成 101 SYSTEM_ERROR）。
- **5.5（P3）本地锁竞态/默认本地锁**：`CachePlanLocker` 使用 `lang-framework-sdk` 的 `SpringLocker.lock()`（`getIfPresent` 后再 `put`，非原子），但 `SpringPlanTask` 是单线程每分钟调用一次，进程内并发实际不触发；仅 `health-monitor-server` 使用 `SpringPlanScheduler.start()` 默认本地锁（需确认是否单节点部署），其余 13 个服务均传 Redis 锁实现。
- **5.6（P1，安全，先确认）调度管理端点**：`SpringServerAutoConfiguration` 无条件注册 `SchedulerController`（`/actuator/scheduler/plans|detail|pause|play|run|print/{name}`），状态变更使用 GET、无鉴权；`run` 不走集群锁与暂停标记；`ExampleController` 同样无条件注册。仓库内未搜到 `/actuator/scheduler` 的调用方，需确认是否有运维手工脚本、以及经由网关是否对外可达。
- **5.7（P3）`TimeGroup`**：`day` 与 `week` 同时配置是 AND（标准 cron 是 OR）；`day=31` 在 2 月静默不触发；`minutes/hours/days/weeks` 构建期不校验、到 `done()` 才报错；`getCrons()` 返回内部可变列表；`TimeCronBuilder` 与 `TimeGroupBuilder` 能力重复（server 全部使用 `TimeGroupBuilder`）。已核对现网配置：无服务同时配 day+week，day 取值 2/11/12/22，未触发缺陷。

**建议讨论与推进顺序：** 5.1（先定失锁后行为与接管时长）→ 5.2（独立执行池 + 防重入）→ 5.6（先确认运维/网关情况再决定开关与 POST）→ 5.3/5.4 → 5.5/5.7。调度改动涉及线程与时序，每项单独评审、单独发布，并优先在 `crypto-bridge-server` 等有集群 work 的服务验证。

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
