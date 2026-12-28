# server-framework-sdk 问题清单（讨论稿）

- 基线：`2.6.11`（commit `9363bd2`）；2026-12-26 已同步至当前 `2.7.3` 之上的修复（见总览下方更新记录，待发版）。
- 用途：逐条确认「是否改 / 怎么改 / 影响哪些项目」，确认一条改一条，不再一次性铺开。
- 影响面统计来自本地 `github/server`（18 个 server 目录）、`github/web`（7 个前端工程）与 `github/sdk`。

## 总览

| 编号 | 问题 | 建议 | 状态 |
| --- | --- | --- | --- |
| 1 | HTTP `limit=-1` 触发全量查询（jdbc 侧存在有意设计的“不分页”能力） | 只收口 HTTP 边界，先确认是否有人依赖 | **已解决**：只改 `RequestPager`，非正数回退默认值，上限 1000 |
| 2 | `ServerContext.env` 未赋值导致 `SpringServer.property()` 必 NPE | 只补一行赋值，其余加固拆开 | **已解决**：`init` 补 `self().env = env;` |
| 3 | 响应包装与异常映射（类级注解、String 返回、`/error` 变成功、错误码/消息） | 分 5 个子项，先定平台 HTTP 契约 | 已解决：3A、3B、3C、3D、3F 按 3.4 实施；3E 搁置；ServerBeautify 线已按 3.5 清理 |
| 4 | 启动生命周期（异步 starter、500ms、吞异常、无关闭清理） | 拆成最小改动 | **搁置**（2026-12-28 用户确认暂缓） |
| 5 | 调度器：集群失租约、公共定时池、防重入、记录时机、本地锁、管理端点 | 逐项单列 | **已解决**：5.1 已实施；5.6 确认不改；5.2 三类三池已实施（2.8.0）；5.3/5.4/5.5/5.7 已实施；5.5 剩余 health-monitor 单节点（2026-12-28 确认单节点） |
| 6 | 请求解析：过滤操作符校验、IP 取值、参数异常风格 | 低优先级 | **已解决**：6.1、6.3 已改；6.2 已确认不改实现（网关 nginx `Request-Ip` 覆盖写入，与 getIp 实现匹配），仅补 Javadoc |
| 7 | 打包与测试：库内 `application.properties`、依赖边界、Feign 死配置、长睡眠测试 | 低风险，可先做测试 Tag | **已解决**：7.4 测试 Tag、7.5 文档、7.2 依赖边界定调（保持 implementation）；7.1 改 `ServerDefaultsEnvironmentPostProcessor` 默认属性；7.3 Feign 接入 selector（`@ConditionalOnClass` 保护）；另合并 `SpringStandardAutoConfiguration` 进 `SpringServerAutoConfiguration` |
| 8 | scheduler 重构（阶段一）：三类任务标准化命名 + 三类三池 | plan / 单机 work / 集群 group 分包改名，后续各类型独立线程池 | 阶段一命名完成并同步 16 个 server（SDK 2.7.0）；阶段二三类三池已实施并发布（2.8.0）；SafeWork 改名（2.8.0）；方法级重命名（2.9.0）；8.6.4 服务端 locker 类名统一完成 |

> **2026-12-26 更新**：已实施 5.3（单 plan 异常隔离、同名 15 秒锁短时防抖去重、提交成功即记录、提交异常吞掉记日志）、5.4（`plan not found: <name>` / 重名 fail-fast）、5.5（随 `lang-framework-sdk:0.11.0` 已改原子 `putIfAbsent`，仅剩 `health-monitor-server` 单节点确认）、5.7（builder 立即校验、不可变视图、`days`+`weeks` 互斥保护）、6.1（未知字段先丢弃、拒绝 `asc/desc/between`）、6.3（`required*` 改抛 `IllegalArgumentException("missing parameter: <key>")`、`RequestParamMap` 有序）、7.5（README/doc 清理）。6.2、7.1、7.2、7.3、4、8 剩余项仍待确认。
>
> **2026-12-28 更新**：7.2 依赖边界确认（顶级 SDK，`spring-*` 保持 `implementation`）；7.3 Feign 自动装配接入 selector（`@ConditionalOnClass` 保护、节点空值保护、删空实现）；7.1 改为 `ServerDefaultsEnvironmentPostProcessor` 提供默认属性（删库内 `application.properties`）；合并 `SpringStandardAutoConfiguration` 进 `SpringServerAutoConfiguration`。8.6.4 服务端 locker 类名统一（`RedisTaskLocker`→`RedisPlanLocker` ×3、`RedisWorkLocker`→`RedisClusterGroupLocker`、crypto-crawler 无引用 locker 删除）；方法级重命名（2.9.0：`subject()`→`name()`、`which()`→`owner()`、`play()`→`tick()`）；`SafeWorkSet.play()`→`start()`；6.2 已确认不改实现（网关 nginx `Request-Ip` 覆盖写入，与 `getIp` 实现匹配，仅补 Javadoc）；4 启动生命周期**搁置**；5.5 `health-monitor-server` 确认单节点部署；全部 17 个依赖 server 升 `server-framework-sdk:2.9.1`（2.9.1 已发版）。待处理：无（4 搁置）。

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
| **已确认不改** | 5.6 | 调度管理端点为运维用途、网关白名单放行；响应带 `server` 节点 id，多调用几次即可定位节点；`ExampleController` 保留 | 所有 server 自动注册；网关 `OAuthGuard.addWhite("**", "/<服务码>/actuator/**")` 全终端放行 |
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

  **5.2 讨论记录（2026-12-25）：**

  **A. 公共池定义与占用方（全仓库检索 `ScheduleTaskPoolExecutor`）**

  - 池：`lang-framework-sdk/.../ScheduleTaskPoolExecutor` → `ThreadPoolBuilder.schedule("schedule-task-thread")` → `Executors.newScheduledThreadPool(availableProcessors)`（daemon，线程数 = CPU 核数，无界队列）。
  - 占用该池的任务只有 5 类：
    1. `SpringPlanScheduler` 的 `SpringPlanTask` tick：每 60s 一次（14 个服务）。
    2. `ClusterGroupScheduler` tick：延迟 5s 后每 60s 一次（仅 `crypto-bridge-server`）。
    3. 每个 `ServerWork` 的 fixed-rate 任务（9 个服务；`crypto-bridge-server` 注册 10 个，单节点按 group 活跃 4~5 个）。
    4. `ServerWorkScheduler` 启动后延迟 2s 的一次性触发任务（执行完即结束）。
    5. `rabbit-event-sdk` 的 `EventPayloadTask`：consumer 未注册时的延迟重试（一次性、轻量）。
  - plan 本体不在这个池：`SpringPlanPoolExecutor` 是独立的 `ThreadPoolBuilder.half`（cores/2）线程池，`SpringPlanTask` 只负责每分钟筛选并提交任务。

  **B. `ServerWork` 的耗时与阻塞点（逐服务核对实现）**

  | 服务 | 节点活跃 work | 间隔 | 池线程上的阻塞调用 |
  | --- | --- | --- | --- |
  | crypto-bridge（Binance 组） | BinancePriceWork | 4.735s | HTTP 抓价（`AssetFetchers.price`） |
  | | BinanceKlineWork | 60s | 仅投递 `RateLimitedExecutor` 后立即返回 |
  | | BinanceSocketWork（一次性） | 100ms 后一次 | OkHttp 建连（connect 6s），之后心跳异步 |
  | crypto-bridge（OKX 组） | OkxPriceWork | 4.91s | HTTP 抓价 |
  | | OkxKlineWork | 60s | 投递后立即返回 |
  | | OkxSocketWork（一次性） | 100ms 后一次 | OkHttp 建连 |
  | crypto-bridge（Cex 组） | CurrencyFetchWork | 19s | 串行 3 个交易所 HTTP：Binance 钱包币种、OKX instruments、Upbit 币种 |
  | | AnnounceFetchWork | 9s | Binance + OKX 公告 HTTP，且每条新公告一次 Redis `lock` |
  | crypto-bridge（单机） | BinanceCookieWork / SpotRefreshWork | 1h / 12h | HTTP 刷新 cookie / 现货列表 |
  | crypto-crawler | CexAnnounceWork | 11s | 2 个交易所公告 HTTP |
  | | BinanceCookieWork | 1h | HTTP |
  | access-proxy | NewsItemCacheBuildWork | 30m | 遍历所有新闻频道逐个 HTTP 抓取 |
  | crypto-hedge | SignalProfileCacheWork | 19m | DB/cache init |
  | stock-monitor | SignalProfileCacheWork / AssetProfileCacheWork | 21m / 5h | DB/cache init |
  | stock-source | AssetProfileCacheWork | 5h | DB/cache init |
  | media-monitor | LexiconCacheWork | 7h | cache init |

  - HTTP 超时：`HttpBeautify` 默认 connect 5s / read 5s；websocket 的 OkHttp connect 6s / read 5s。串行多次调用的 work（CurrencyFetch 3 次、AnnounceFetch 2 个交易所 + N 次 Redis、NewsItemCacheBuild 遍历频道）单次 tick 最坏可占用线程 10~20s 以上，且没有单次执行超时限制。
  - `scheduleAtFixedRate` 不会让同一 work 并发，但单次执行超过间隔时下一次会在完成后立即开始，等于该线程被这一个 work 持续占用。例如 `AnnounceFetchWork` 间隔 9s，一次 Binance+OKX HTTP 超时（5s+5s）就超过 9s。

  **C. 当前代码下的失效路径**

  1. **plan tick 延迟跨分钟 → 该分钟计划被跳过**：`SpringPlanTask.handle()` 先 `Sleep.rand(1, 9)`（实际是 100~900ms，`Sleep.rand` 内部乘了 100），再取 `LocalDateTime.now()` 作为匹配时间。各服务 `secondAt` 为 0/5/10/13/15/20/27/30/33/35/43，正常执行在分钟内完成，不会跨分钟。若公共池线程被 work 占满导致 tick 排到 60s 之后（或长 GC/容器暂停），`now()` 已是下一分钟，被拖过的那一分钟不会执行。95 处 `TimeGroup` 配置中大多数是**指定分钟**（如 `minutes(43).hours(2)`、`minutes(14,44)`、`minutes(3,13,23,33,43,53)`），漏一次要等下一个匹配时间（数小时或次日），不是下一分钟就补。
     - `scheduleAtFixedRate` 在延迟后会立即补跑后续实例，但补跑实例读到的 `now()` 都是同一分钟；`SpringPlanKeygen` 的锁 key 只精确到分钟（`prefix:yyyy-MM-dd HH:mm`），`RedisPlanLocker`/`CachePlanLocker` 的锁 TTL 为 2~3 分钟，同一分钟重复执行会被锁挡掉。因此结果是“不会重复执行，但错过的分钟不会补”。
  2. **集群租约 tick 延迟 → 丢租约**：`ClusterGroupScheduler` tick 含 Redis 往返，续约周期 1min、TTL 2min；延迟超过 1 分钟就可能丢租约。5.1 已能自愈（`which==null` 占回，或失锁停 works 后重抢），但期间 works 会停/重启，或 group 被空闲节点接管。
  3. **work 相互拖累**：`crypto-bridge-server` Cex 节点在公共池上有 4 个常驻 work（CurrencyFetch 19s、AnnounceFetch 9s、Cookie 1h、Spot 12h）+ plan tick + cluster tick，共 6 个任务。若生产机为 2~4 核，高频网络 work 变慢时很容易占满线程：CurrencyFetch 慢会拖住 AnnounceFetch 的 9s 节奏，也会拖住 tick。其余服务每节点只有 1~2 个 work，风险低。

  **D. 可选方案**

  - **方案 A（推荐）：works 与 tick 全部独立调度域**
    - `ServerWorkFactory` 持有私有 `ScheduledThreadPoolExecutor`（daemon，大小 = 已注册 work 数，线程名前缀 `server-work-`）：`play()` 时创建并调度全部 work，`stop()` 时取消全部 future 并 `shutdownNow()` 释放线程；`ServerWork.schedule()` 改为使用该 executor（对外 `intervals()`/`handle()` API 不变）。池大小等于 work 数，固定速率任务同一时刻至多各一个在执行，等价于“每个 work 一条线程”，work 之间不再互相等待。
    - `SpringPlanScheduler` tick 与 `ClusterGroupScheduler` tick 各用一个独立单线程定时线程（`ThreadPoolBuilder.scheduleSingle`），互相不阻塞，也不受 work 影响。
    - 结果：`ScheduleTaskPoolExecutor` 只剩 rabbit 重试等轻量任务；work、plan tick、cluster tick 三类互不干扰。代价：每服务固定多 2 个 daemon 线程，每活跃 work 1 个 daemon 线程（crypto-bridge 每节点 4~5 个，其余服务 1~2 个）。
  - **方案 B（最小改动）：只把两个 tick 移出公共池**
    - 只改 `SpringPlanScheduler`、`ClusterGroupScheduler`（各用一个单线程定时线程），works 仍共用 CPU 核数池。
    - tick 不再被 work 阻塞，改动最小（2 个类）。但 work 之间仍会互相拖累（crypto-bridge Cex 节点、crypto-crawler），rabbit 重试也仍可能被 work 拖住。
  - **方案 C：只把 works 移出公共池**
    - 只改 `ServerWork`/`ServerWorkFactory`（私有池），tick 留公共池。公共池剩余只有两个很轻的 tick 与 rabbit 重试；但 plan tick 与 cluster tick 仍互相影响（Redis 慢时一个阻塞另一个），改动大于 B、安全性不如 A。
  - **不在本轮范围**：`ServerWork` 的执行节奏（fixed-rate 改成 fixed-delay 等）会改变所有 work 实际频率语义，建议本轮只做线程隔离、节奏保持不变。

  **E. 待确认**

  1. 生产机器 CPU 核数（用于评估现状风险）；是否实际观察到过 plan 漏跑（指定分钟未执行）？
  2. 选 A / B / C？（推荐 A，一次把三类任务隔离干净，改动集中在 4 个 SDK 类 + 测试）
  3. 方案 A 中“每 work 1 线程（由私有池大小 = work 数实现）”是否可接受？还是希望所有 work 共用一个固定大小的池（如 4 线程，慢 work 仍可能互相延迟）？

  **F. 已实施（2026-12-25，SDK 工作区，待发版）**

  用户确认线程配置：**CronPlan `1+2`、NodeWork `0+2`、ClusterGroup `1+2`**（tick 线程 + 业务执行线程）。

  - a `CronPlan`：`CronPlanScheduler` tick 改用独立单线程定时器 `cron-plan-tick`；`CronPlanPool` 由 `ThreadPoolBuilder.half`（2 核=1 线程）改为固定 2 线程 `cron-plan-task-1/2`。
  - b `NodeWork`：新增 `NodeWorkPool`（2 条定时线程 `node-work-task-1/2`，无独立 tick）；`Work.schedule(ScheduledExecutorService)` 由 `WorkSet` 传入所属类型池，不再调用公共 `ScheduleTaskPoolExecutor`；`NodeWorkScheduler` 启动延迟 2s 的一次性触发也改在 `NodeWorkPool` 上执行。
  - c `ClusterGroup`：新增 `ClusterGroupPool`（2 条定时线程 `cluster-group-task-1/2`，`setRemoveOnCancelPolicy(true)`，失锁取消的周期任务及时清理）；`ClusterGroupScheduler` tick 改用独立单线程定时器 `cluster-group-tick`；`ClusterGroup` 的 `WorkSet` 绑定 `ClusterGroupPool`。
  - `ScheduleTaskPoolExecutor` 不再被 scheduler 包使用（仅剩 rabbit-event-sdk 等外部用途）。
  - 测试：新增 `SchedulerPoolIsolationTest`（4 个用例），校验三个业务池线程名前缀、daemon、2 并发且互相独立；`./gradlew test --offline` **77 个用例全部通过**。
  - 未改：work 执行节奏（仍 fixed-rate）、plan 匹配逻辑（`CronPlanDispatcher` 仍用执行时 `LocalDateTime.now()`）、5.3 的队列/防重入等。
  - 待发布：需将 SDK 升版（`2.7.1` 或 `2.8.0`）并发布；随后 16 个 server 只需再升 `server-framework-sdk` 版本号，server 业务代码无需改动（服务器未直接调用 `Work.schedule()`/`WorkSet` 构造）。
- **5.3（P2）`SpringPlanPoolExecutor` / `SpringPlanTask`**：无界队列；无同计划防重入（计划执行超过 1 分钟时下一分钟 tick 重叠，手动 `run` 与 tick 可并发）；单个 `plan.create()` 异常会中断同批后续计划；执行记录在提交时写入（失败也显示已执行）；无优雅关闭。
- **5.4（P2）`SpringPlanFactory`**：以类简单名作 key，同名不同类静默覆盖（当前各服务未发现同名 plan，属防呆）；`required()` 用 `NPE(message=name)`，管理接口传未知名称时提示不明确（3D 改动后 NPE 会变成 101 SYSTEM_ERROR）。
- **5.5（P3）本地锁竞态/默认本地锁**：`CachePlanLocker` 使用 `lang-framework-sdk` 的 `SpringLocker.lock()`（`getIfPresent` 后再 `put`，非原子），但 `SpringPlanTask` 是单线程每分钟调用一次，进程内并发实际不触发；仅 `health-monitor-server` 使用 `SpringPlanScheduler.start()` 默认本地锁（2026-12-28 用户确认：单节点部署），其余 13 个服务均传 Redis 锁实现。
- **5.6（P1，运维确认）调度管理端点**：`SpringServerAutoConfiguration` 无条件注册 `SchedulerController`（`/actuator/scheduler/plans|detail|pause|play|run|print/{name}`），状态变更使用 GET；`ExampleController` 同样无条件注册。

  **5.6 确认与实测（2026-12-25）：**

  - 网关 `cloud-gateway-server/AccessStarter.init()`：`OAuthGuard.addWhite("**", "/cbs/actuator/**")`（以及 mms/cms/ces/chs/css/sms/shs/sss/ucs/pcs 的 `/actuator/**`、`/command/**`）按 terminal=`**` 放行，确认 `/actuator/**` 是给运维用的既定放行设计，不带 token 可访问。
  - `GET https://api.bytehonor.com/cbs/actuator/scheduler/plans`（无 token）实测返回：HTTP 200，`server: common-basic-server-30060`，`total: 5`；其中 `MessageAlarmConfigCachePlan`、`MessageCountStatsPlan`、`MessageHistoryRecordClearPlan` 的 `time=0, date=""`，`ResourceStoreAgainPlan` 为 `2026-12-25 21:44:15`，`TencentAccessTokenRefreshPlan` 为 `2026-12-25 20:58:15`，`paused` 均为 false。
  - `GET .../scheduler/detail/ResourceStoreAgainPlan` 正常；`GET .../actuator/example/hello` 也公开放行，返回 `Hello from the ExampleController!`。
  - 由此发现的实际问题：
    1. **暂停/播放/执行记录都是节点本地内存**：`SpringPlanPauseCache`、`SpringPlanRecordCache` 为进程内静态缓存。`plans/detail` 只反映被网关路由到的那个节点（否则会出现 `time=0/date=""`，不代表没跑）；`pause/play` 只作用于该节点，多节点下其他节点抢到 Redis 计划锁时仍会照常执行（暂停不可靠）。这是运维可用性的真实缺陷，需决定是否改为 Redis 共享状态（或明确仅单节点语义）。
    2. `run/{name}` 直接在本节点执行，不走 Redis 计划锁与 paused 判断；强制触发是运维本意，但重复/并发调用存在重叠风险（与 5.3 防重入相关）。
    3. `ExampleController` 为遗留示例端点，已公开可达，无业务价值，建议删除或加开关。
    4. 无鉴权 + GET 改状态：在网关白名单下任何知道 URL 的外部调用方都能 pause/play/run；后续是否在网关加 IP/秘密 header 限制或改 POST，取决于运维脚本能否调整，由用户确认。
  - **结论（2026-12-25，用户确认）：5.6 不改动。** `plans`/`detail` 响应中的 `server` 字段即节点 id，多调用几次即可知道命中了哪个节点；`ExampleController` 保留；无鉴权与 GET 改状态保持现状（运维用途，网关白名单放行）。
- **5.7（P3）`TimeGroup`**：`day` 与 `week` 同时配置是 AND（标准 cron 是 OR）；`day=31` 在 2 月静默不触发；`minutes/hours/days/weeks` 构建期不校验、到 `done()` 才报错；`getCrons()` 返回内部可变列表；`TimeCronBuilder` 与 `TimeGroupBuilder` 能力重复（server 全部使用 `TimeGroupBuilder`）。已核对现网配置：无服务同时配 day+week，day 取值 2/11/12/22，未触发缺陷。

**建议讨论与推进顺序：** 5.1（已实施）→ 5.2（调度线程隔离，讨论中，优先确认方案 A/B/C）→ 5.3/5.4 → 5.5/5.7；5.6 已确认不改。调度改动涉及线程与时序，每项单独评审、单独发布，并优先在 `crypto-bridge-server` 等有集群 work 的服务验证。

---

## 6. 请求解析其他项

- **6.1 `RequestFilter` 校验顺序与操作符**：当前先校验操作符再判断字段是否存在 → 请求里带未知参数且含 `__`（如 `utm__source=x`）会抛 400；`ValueOperator` 的 `asc`/`desc`/`between` 可通过 `codeOf` 进入过滤链路，`asc/desc` 在 SQL 渲染层抛 `no sql for operator`，`between` 渲染成单占位符非法 SQL。建议：字段不存在先丢弃；过滤场景显式拒绝 `asc/desc/between`。
- **6.2 `RequestSession.getIp`（2026-12-28 已确认，不改实现，仅补 Javadoc）**：优先读 `Request-Ip`，否则 `getRemoteAddr()`。已核对网关 nginx 配置（`cloud-gateway-server/nginx/api.bytehonor.com.conf`）：`proxy_set_header Request-Ip $remote_addr;`（覆盖客户端同名头，不可伪造）+ `X-Forwarded-For $proxy_add_x_forwarded_for`（值可被客户端污染，不使用）；gateway 透传请求头。实现与配置匹配，无需修改；安全前提：server / gateway 端口只对内网开放。已在 `RequestSession.getIp` 补 Javadoc 说明。
- **6.3 小项**：`RequestGetter.required()` 缺失时抛 `NullPointerException(key)`（被 `ErrorConverter` 变成 `message=参数名` 的 400）；`RequestGetter.map` 对同名多值参数只取第一个；`RequestParamMap` 用 `HashMap` 与注释“有序容器”不符；`RequestFilter` 丢弃空字符串过滤值（无法按空串查询）。

---

## 7. 打包、依赖与测试

- **7.1 库 jar 内含 `src/main/resources/application.properties`**（只有一行 `spring.web.resources.add-mappings=false`）：所有 server 都有自己的 `application.properties`（当前可能优先覆盖），但若应用用 yml/纯环境变量，Boot 会加载库内这份配置并全局关闭静态资源映射。
- **7.2 `build.gradle`**：`spring-webmvc`、`spring-boot-*`、`feign-core` 是 `implementation` 但出现在公开 API 签名中；版本硬编码无 BOM；`spring-boot-health`、`spring-boot-actuator`、`configuration-processor` 未见使用；`@AutoConfigureAfter` 对这些通过 ImportSelector 导入的普通 `@Configuration` 不生效；没有 `AutoConfiguration.imports`。
- **7.3 Feign 配置未接入**：`ServerFeignConfiguration` 未被两个 ImportSelector 引入，全仓库无引用；`FeignResponseInterceptor` 是空实现且未注册；`X-Server` 头从未发送，`RequestSession.getServer()` 无调用方。
- **7.4 测试**：8 个测试类含长睡眠且没有 `@Tag`，而 `build.gradle` 默认排除 `slow` 标签：`ScheduleTaskPoolExecutorTest` 睡 1 小时、`ServerWorkTest`/`ClusterGroupTest` 各 20 分钟、`SpringPlanSchedulerTest` 约 17 分钟、`SchedulerUtilsTest` 循环睡眠、其余 7~60 秒；默认 `./gradlew test` 实际无法快速完成。缺少 Advisor 层与上下文层的测试。**（已处理：8 个测试类已补 `@Tag("slow")`，默认 `./gradlew test` 约 1 秒完成）**
- **7.5 文档**：README 一行；`doc/README.md` 是无关 SQL DDL 与依赖片段。**（已处理：README / doc 已整理）**

**7.1 实施（2026-12-28）**：删除库内 `application.properties`，改为 `ServerDefaultsEnvironmentPostProcessor`（`META-INF/spring.factories` 注册，`addLast` 最低优先级默认属性 `spring.web.resources.add-mappings=false`，应用配置可覆盖）。原因：应用自己的 `application.properties` 会遮蔽 jar 内同名文件，库内配置实际不生效（17 个 server 都有自己的 application.properties）。新增 `ServerDefaultsEnvironmentPostProcessorTest`。

**7.2 结论（2026-12-28）**：`server-framework-sdk` 是顶级 SDK、不被其他 SDK 依赖，`spring-*` 保持 `implementation`、版本跟随 server 项目；版本硬编码、`@AutoConfigureAfter` 冗余保持现状（不引入 BOM）。

**7.3 实施（2026-12-28）**：`ServerStandardImportSelector` 引入 `ServerFeignConfiguration`；`ServerFeignConfiguration` 加 `@ConditionalOnClass(name = "feign.RequestInterceptor")`（未用 OpenFeign 的 server 自动跳过）并移除无效的 `@AutoConfigureAfter`；`FeignRequestInterceptor` 在 `ServerContext` 未初始化（id 为空）时不附加头；删除空实现 `FeignResponseInterceptor`。新增 `FeignRequestInterceptorTest`。

**7.6 自动装配合并（2026-12-28）**：`SpringStandardAutoConfiguration` 合并进 `SpringServerAutoConfiguration`（ServerBeautify 模式已删除，拆分理由不再存在）；`ServerStandardImportSelector` 只返回 `SpringServerAutoConfiguration` + `ServerFeignConfiguration`。

**待确认：** 无（7 节已全部处理，待发版验证）。

---

## 8. scheduler 重构（阶段一）：标准化命名

> 方向（2026-12-25，用户确认）：三类任务 = **plan**（集群内单节点执行）、**单机 work**（每个节点都执行）、**集群 group**（节点竞争持有，持有期间执行组内 work）；三类任务各自一个独立池，类型内共享、类型间隔离。重构从「按实际使用情况统一命名与分包」开始，命名定稿后再做三池改造与内部行为修正（5.2/5.3/5.4 等）。
> 生产机器规格：一般为 2 核 4G。

### 8.1 实际使用面（命名的事实依据）

| 类型 | 入口类（现名） | 使用它的 server | 相关实现类 | 服务端引用规模 |
| --- | --- | --- | --- | --- |
| a plan | `scheduler.SpringPlanScheduler` | 14 个（含 spring-demo） | 96 个 `AbstractSpringPlan` 子类；14 个 `SpringPlanLocker` 子类（`RedisPlanLocker` / `RedisTaskLocker`） | 96 个 plan 文件 + 14 个启动类 + 14 个 locker 类 |
| b 单机 work | `scheduler.ServerWorkScheduler` | 7 个：access-proxy、crypto-bridge、crypto-crawler、crypto-hedge、media-monitor、stock-monitor、stock-source | 18 个 `ServerWork` 子类（crypto-bridge 10 个） | 18 个 work/测试文件 + 9 个入口引用文件（7 启动类 + 2 测试） |
| c 集群 group | `scheduler.ClusterGroupScheduler` | 1 个：crypto-bridge（3 个 group：Binance/Okx/Cex，共 10 个 work） | 3 个 `ClusterGroup` 子类；`SpringWorkLocker` 服务端实现 2 处（crypto-bridge、crypto-crawler） | 3 个 group 类 + 2 个 locker 类 |

> 补充：crypto-crawler 的 `RedisPlanLocker` / `RedisWorkLocker` 在项目内无任何引用（其 `SchedulerStarter` 只用单机 work），属遗留代码。

### 8.2 命名问题（为什么需要规范）

1. **`Spring` 前缀泛滥且无信息量**：scheduler 包 26 个类中 15 个以 `Spring` 开头（`SpringPlanScheduler`、`SpringPlan`、`AbstractSpringPlan`、`SpringPlanFactory`、`SpringPlanTask`、`SpringPlanPoolExecutor`、`SpringPlanStatus`、`SpringPlanLocker`、`SpringPlanKeygen`、`SpringPlanUtils`、`SpringPlanPauseCache`、`SpringPlanRecordCache`、`SpringWorkLocker` 等），而单机/集群的类又不带，风格不统一。
2. **3 个 `*Factory` 都不是工厂**：
   - `SpringPlanFactory`：plan 注册表（add / list / required / optional / status）；
   - `ServerWorkFactory`：一组 work 的调度生命周期容器（add / play / stop，持有 future）；
   - `ClusterGroupFactory`：集群组租约协调器（竞争 / 续约 / 失锁释放）。
3. **`SpringPlanTask` 是每分钟的派发 tick**（随机睡 100~900ms → 抢分钟锁 → 筛选 plan → 提交执行），不是业务任务；**`SpringPlanPoolExecutor`** 是 plan 业务任务的执行池，不是调度池。`Task` / `PoolExecutor` 容易与定时线程池混淆。
4. **两个 Locker 语义不同**：`SpringPlanLocker` 是 plan 的分钟级互斥（`accept(ldt)` + `lock(key)`）；`SpringWorkLocker` 是 group 的租约（`lock(key,value,ttl)` / `which(key)` / `expireAt`，owner + 到期续约）。`CachePlanLocker` 实际是本地内存实现，对应服务端 `RedisPlanLocker`。
5. **`ServerWork` 概念重叠**：既是单机 work 的基类，也是集群 group 内的任务单元；`ServerWorkScheduler` 看不出「单机、每节点都执行」，容易与集群概念混。
6. **包边界不清**：`scheduler.work` 里混放了 `ClusterGroup`、`ClusterGroupFactory`、`SpringWorkLocker`，看不出属于哪种任务。
7. **方法名不直观**：`ClusterGroup.subject()` 实际是组名/租约 key；`SpringWorkLocker.which()` 返回 owner。
8. **遗留死代码**：`scheduler.constant.ServerEndpointConstants` 全仓库零引用（只有 `SCHEDULER_ENDPOINT = "scheduler"`）。

### 8.3 命名规范（约定）

1. **包按三类型划分，三个入口类保留在 `scheduler` 根包**（启动类只依赖三个入口，类型一眼可辨）：
   - `scheduler`：`PlanScheduler`、`WorkScheduler`、`ClusterGroupScheduler`；
   - `scheduler.plan`：plan 类型内部实现（保留 `cache` / `lock` / `time` / `util` 子包）；
   - `scheduler.work`：单机 work 类型内部实现 + `Work` 任务基类（被 group 复用）；
   - `scheduler.group`：集群 group 类型内部实现（从 `scheduler.work` 拆出）；
   - `scheduler.constant`：常量。
2. **类名前缀即类型**：`Plan*` / `Work*` / `ClusterGroup*`；跨类型共用的任务单元只保留 `Work` 一个类。
3. **禁用/避免**：无信息量的 `Spring` 前缀；名不符实的 `Factory`；表示 tick 的 `Task`。
4. **角色后缀固定**：
   - `*Scheduler`：对外入口（单例）；
   - `*Registry`：注册表；`*Manager`：运行时协调；`*Dispatcher`：定时扫描/派发；
   - `*Pool`：类型专属线程池（阶段二：`PlanPool` / `WorkPool` / `ClusterGroupPool`，一类型一个、类型内共享）；
   - `*Locker`：锁/租约存储抽象（服务端提供 Redis 实现）；
   - `*Status`：运维视图对象；`*Cache`：节点本地缓存；`Abstract*`：抽象基类。
5. **方法动词统一（建议）**：生命周期 `start()/stop()`（替代 `play()`）；租约查询 `owner()`（替代 `which()`）；加锁 `tryLock()`（替代 `lock()`）。

### 8.4 类名映射（最终定稿，阶段一已按此在 SDK 实施）

| 现名 | 新名 | 职责说明 | 服务端影响 |
| --- | --- | --- | --- |
| `scheduler.SpringPlanScheduler` | `scheduler.CronPlanScheduler` | a 类型入口；方法名不变（`start/add/plans/detail/pause/play/run/print`） | 14 个启动类 + SDK `SchedulerController` |
| `scheduler.ServerWorkScheduler` | `scheduler.NodeWorkScheduler` | b 类型入口（单机：每节点执行） | 7 个启动类 + 2 个测试 |
| `scheduler.ClusterGroupScheduler` | 不变（`scheduler` 根包） | c 类型入口 | 1 个启动类 |
| `plan.SpringPlan` | `plan.CronPlan` | plan 定义接口（`accept/create/print`） | 仅 SDK（实现类经 Abstract） |
| `plan.AbstractSpringPlan` | `plan.AbstractCronPlan` | plan 抽象基类（`group()`/`accept()`/`print()`） | 96 个 plan 类 |
| `plan.SpringPlanFactory` | `plan.CronPlanRegistry` | plan 注册表 + 状态组装 | 仅 SDK |
| `plan.SpringPlanTask` | `plan.CronPlanDispatcher` | 每分钟派发 tick | 仅 SDK |
| `plan.SpringPlanPoolExecutor` | `plan.CronPlanPool` | plan 业务执行池（阶段二成为 a 类型专属池） | 仅 SDK |
| `plan.SpringPlanStatus` | `plan.CronPlanStatus` | 运维视图（server/name/paused/time/date） | 仅 SDK |
| `plan.cache.SpringPlanPauseCache` | `plan.cache.CronPlanPauseCache` | 节点本地暂停集合 | 仅 SDK |
| `plan.cache.SpringPlanRecordCache` | `plan.cache.CronPlanRunRecordCache` | 节点本地最近执行时间 | 仅 SDK |
| `plan.lock.SpringPlanLocker` | `plan.lock.CronPlanLocker` | plan 分钟锁抽象 | 14 个服务端 locker 类 |
| `plan.lock.CachePlanLocker` | `plan.lock.LocalCronPlanLocker` | 本地内存实现（默认） | 仅 SDK |
| `plan.lock.SpringPlanKeygen` | `plan.lock.CronPlanLockKeys` | 锁 key 生成（`prefix:yyyy-MM-dd HH:mm`） | 仅 SDK |
| `plan.util.SpringPlanUtils` | `plan.util.CronPlanDelayUtils` | secondAt 对齐启动延迟计算 | 仅 SDK |
| `plan.time.*`（`TimeGroup`/`TimeCron`/`TimeGroupPrinter`/`TimeCronBuilder`） | 不变 | 时间规则；96 个 plan 通过 `TimeGroup group()` 实现，改名要连动字段与方法，收益低 | — |
| `work.ServerWork` | `work.SafeWork` | 周期任务单元（`intervals()`/`handle()`），单机与 group 共用；继承 SafeTask（异常仅记日志不抛出） | 18 个文件（7 个服务） |
| `work.ServerWorkFactory` | `work.SafeWorkSet` | 一组 SafeWork + 调度句柄的生命周期容器（`add/play/stop`） | 仅 SDK |
| `work.ClusterGroup` | `group.ClusterGroup` | c 类型组定义（名字 + work 列表 + start/stop） | 3 个 group 类（crypto-bridge） |
| `work.ClusterGroupFactory` | `group.ClusterGroupManager` | c 类型租约竞争 / 续约 / 失锁释放 | 仅 SDK |
| `work.lock.SpringWorkLocker` | `group.lock.ClusterGroupLocker` | c 类型租约存储抽象（owner/ttl） | 2 个服务端实现类 |
| `constant.ServerEndpointConstants` | 删除（零引用） | 仅一个无用的 `SCHEDULER_ENDPOINT` 常量 | 无 |

**阶段一明确不改（留待阶段二/后续）**：
- `TimeGroup` / `TimeCron` / `TimeGroupPrinter` / `TimeCronBuilder` 与 `plan.time` 包保持不变；
- 方法级命名不变：`ClusterGroup.subject()`、`ClusterGroupLocker.which()/lock()/expireAt()`、内部 `play()`；
- 服务端 locker 类名不变（`RedisPlanLocker` / `RedisTaskLocker` / `RedisWorkLocker` 仅改继承的基类/接口）；`RedisTaskLocker` 统一改名与 crypto-crawler 无引用 locker 的清理另议；
- `SchedulerController` 暂不改名（URL `/actuator/scheduler/**` 不变）。

**可选后续清理（2026-12-28 已完成）**：
- `RedisTaskLocker`（chain-monitor、media-monitor、user-center、spring-demo 共 4 处，实现与 `RedisPlanLocker` 完全相同）→ 统一为 `RedisPlanLocker`；
- `RedisWorkLocker`（crypto-bridge、crypto-crawler）→ `RedisClusterGroupLocker`；
- crypto-crawler 的 `RedisPlanLocker` / `RedisWorkLocker` 无引用，确认后可删除。

### 8.5 阶段二（三类三池）— 已实施（2026-12-25，SDK 工作区）

- 线程配置确认：`CronPlan` = 1 条 tick（`cron-plan-tick`）+ 2 条业务线程（`CronPlanPool`，`cron-plan-task-*`）；`NodeWork` = 0 条 tick + 2 条业务线程（`NodeWorkPool`，`node-work-task-*`）；`ClusterGroup` = 1 条 tick（`cluster-group-tick`）+ 2 条业务线程（`ClusterGroupPool`，`cluster-group-task-*`）。类型内共享、类型间隔离，全部 daemon 线程。
- 三个入口的 API 风格统一仍留待后续；`ScheduleTaskPoolExecutor` 不再被 scheduler 包使用。
- 详见 5.2 的 F 节实施记录。

### 8.6 待确认（阶段一已按最小改动处理，未确认项顺延）

1. `ServerWorkScheduler` → `NodeWorkScheduler`、`ServerWorkFactory` → `WorkSet`、`SpringPlanPoolExecutor` → `CronPlanPool`：**已确认并实施**（领域名 `CronPlan` / `NodeWork` / `ClusterGroup` 确定后按类型前缀统一）。
2. `TimeGroup` / `TimeCron` 及 `plan.time` 包不动：阶段一按此处理（未改）。
3. 方法级重命名：**2026-12-28 部分实施**：`ClusterGroup.subject()`→`name()`、`ClusterGroupLocker.which()`→`owner()`、`ClusterGroupManager.play()`→`tick()` 已改（SDK + crypto-bridge/crypto-crawler）；`lock()`→`tryLock()` 确认不改（保留 `lock`）；`SafeWorkSet.play()` / `CronPlanScheduler.play()` 保留。
4. 服务端 `RedisTaskLocker` → `RedisPlanLocker`、`RedisWorkLocker` → `RedisClusterGroupLocker`：**2026-12-28 已实施**：media-monitor / user-center / spring-demo 的 `RedisTaskLocker` → `RedisPlanLocker`；crypto-bridge 的 `RedisWorkLocker` → `RedisClusterGroupLocker`；crypto-crawler 无引用的 `RedisPlanLocker` / `RedisWorkLocker` 已删除。
5. `SchedulerController` 改名 `PlanAdminController`：暂不做。

### 8.7 实施记录与影响面

**阶段一 SDK 已实施（2026-12-25）**：
- `server-framework-sdk`：类重命名 + `scheduler.group` 拆包 + 删除 `ServerEndpointConstants`；内部引用与测试同步更新（测试类也按新名重命名/移包：`CronPlanSchedulerTest`、`NodeWorkSchedulerTest`、`CronPlanDelayUtilsTest`、`group.ClusterGroupManagerTest` 等）。
- 验证：`./gradlew test --offline` **73 个用例全部通过**（未提交）。
- 未做旧名兼容壳。

**待做：15 个 server 仓库机械替换（下一批）**（每个都是独立 git 仓库，需分别提交）：
- 96 个 plan 文件：`AbstractSpringPlan` → `AbstractCronPlan`（import + extends）；
- 14 个启动类：`SpringPlanScheduler` → `CronPlanScheduler`；
- 14 个 locker 类：`extends SpringPlanLocker` → `extends CronPlanLocker`；
- 7 个 work 服务：启动类 `ServerWorkScheduler` → `NodeWorkScheduler`，18 个文件 `ServerWork` → `Work`；
- crypto-bridge：3 个 group 类 `ClusterGroup` 包路径改为 `scheduler.group.ClusterGroup`，`RedisWorkLocker` 实现 `ClusterGroupLocker`；crypto-crawler 的 `RedisWorkLocker` 同步改接口 import。
- 依赖前提：server 目前依赖已发布的 `server-framework-sdk:2.6.11`；需先将改名后的 SDK 版本升级（建议 `2.7.0`）并发布到私有仓库或本地 maven，再逐个 server 改依赖版本 + 机械替换 + `compileJava --offline` 验证。

### 8.8 类型领域命名（2026-12-25 已确认）

用户提出的形态：**修饰词 + 领域词**（`XXXPlan`、`NodeWork`、`ClusterGroup`）。

**领域词评估（建议保留 Plan / Work / Group）**

| 领域词 | 结论 | 说明与备选 |
| --- | --- | --- |
| Plan | 保留 | 96 个服务端 plan 类已全部以 `Plan` 结尾；`Schedule` 与 Scheduler 概念重叠；`Job` 需改 96 个类名；`Task` 与业务 `SafeTask` / `XxxTask` 冲突 |
| Work | 保留 | 18 个服务端类以 `Work` 结尾，被单机与 group 复用；`Job` 可作备选但需改 18 个类名；`Task` 冲突；`Worker` 语义变成执行者 |
| Group | 保留 | `ClusterGroup` 准确表达“节点竞争持有的一组 work”；`Shard`/`Partition` 易理解为数据分片，`Slot`/`Pool` 不符合语义，`Lease` 只描述租约 |

**修饰词评估**

| 类型 | 推荐 | 备选 | 理由 |
| --- | --- | --- | --- |
| a 定时计划 | `CronPlan` | `TimedPlan`、`MinutePlan`、`ClusterPlan`、`ExclusivePlan` | `Cron` 对应 `TimeCron`/`TimeGroup`，直指“按时间规则触发”；`MinutePlan` 绑定当前分钟粒度，未来加秒级会过时；`ClusterPlan` 与 `ClusterGroup` 前缀相混，且集群互斥属于 scheduler/locker 的职责，不是 plan 对象本身；`TimedPlan` 偏泛；`ExclusivePlan` 强调互斥但稍隐晦 |
| b 单机 work | `NodeWork` | `LocalWork`、`StandaloneWork` | Node = 节点级、每节点各执行一份，与 Cluster 级对举；`LocalWork` 易与本地锁/本地缓存混淆；`StandaloneWork` 较长且与 Cluster 不成对 |
| c 集群 group | `ClusterGroup` | `ClusterShard`、`ClusterSlot`、`ClusterTeam` | 沿用现有概念，语义准确 |

**展开后的命名示例（若确认 `CronPlan` / `NodeWork` / `ClusterGroup`）**

- a：`CronPlanScheduler`、`CronPlan`（接口）、`AbstractCronPlan`、`CronPlanRegistry`、`CronPlanDispatcher`、`CronPlanPool`、`CronPlanStatus`、`CronPlanPauseCache`、`CronPlanRunRecordCache`、`CronPlanLocker`、`LocalCronPlanLocker`、`CronPlanLockKeys`、`CronPlanDelayUtils`；服务端业务类仍为 `XxxPlan`（`extends AbstractCronPlan`）。
- b：`NodeWorkScheduler`、`NodeWorkPool`；任务基类 `Work`（单机与 group 共用）、`WorkSet`（共用容器）。不建议把基类叫 `NodeWork`：group 内的 work 只在持有组的一个节点执行，不是每节点执行，语义会冲突。
- c：`ClusterGroupScheduler`、`ClusterGroup`、`ClusterGroupManager`、`ClusterGroupPool`、`ClusterGroupLocker`。

**确认（2026-12-25，用户）**：类型领域名确定为 `CronPlan`、`NodeWork`、`ClusterGroup`。

**任务基类 / 容器命名讨论（2026-12-25）**：用户提议基类 `Mission`、容器 `MissionSet`，避免 `Work` 重复出现。核查后建议仍用 `Work` / `WorkSet`，理由：
1. `Mission` 在该调度模块中已被占用：crypto-bridge 三个 group 的 `subject()` 分别是 `BinanceMission`、`OkxMission`、`CexMission`（Redis 租约 key）；业务侧还有 `AssetMissionRequestPlan/Task`、`MissionContext`、`AccountCheckMission` 等。再用 `Mission` 表示任务基类会出现一词两义。
2. 与已确认的 `NodeWork` 不同词根：`NodeWorkScheduler.add(Mission)` 读起来断层；用 `Work` 则是 `NodeWork`（节点级 work）与 `Work` 同根，`ClusterGroup` 的成员也是 `Work`。
3. 改造面：基类改 `Work` 时 18 个业务类 `XxxWork` 只改 `extends`，类名不变；若基类叫 `Mission`，要么 18 个类全改名 `XxxMission`（含启动类、group 类、测试引用，且与业务 Mission 类名难区分），要么出现 `XxxWork extends Mission` 后缀不一致。
4. 若坚持用新词避免 `Work` 重复，`Job` / `JobSet` 比 `Mission` 更合适（Java 定时任务通用词、无现有冲突），但同样需把 18 个业务类改名为 `XxxJob`。

**最终确认（2026-12-25，用户）**：任务基类/容器确定为 **`Work` / `WorkSet`**。

**2026-12-28 调整（用户确认）**：任务基类/容器改名为 **`SafeWork` / `SafeWorkSet`**：
- 动机：与 `SafeTask` 同词根，体现“继承 SafeTask、handle() 异常仅记录日志不向外抛出”的语义；`Safe` 无其他含义（不表示线程安全/幂等），已在 Javadoc 注明。
- 不用 `NodeWork` / `NodeWorkSet`：`NodeWork` 是 b 类领域名（每节点执行一份），而基类被单机与集群 group 共用（group 内 work 只在持租约节点执行），会与 `ClusterGroup` 语义冲突。
- 影响面：SDK 内部 8 个文件（含测试 `WorkTest` → `SafeWorkTest`）；服务端 7 个 server 共 18 个 `XxxWork` 类只改 `extends`/`import`，类名不变；SDK 版本 `2.8.0`。

**最终命名定稿**：
- 类型领域：`CronPlan`（a）、`NodeWork`（b）、`ClusterGroup`（c）；
- 任务单元/容器：`SafeWork` / `SafeWorkSet`；
- 三个入口：`CronPlanScheduler`、`NodeWorkScheduler`、`ClusterGroupScheduler`（均在 `scheduler` 根包）；
- 类型包：`scheduler.plan` / `scheduler.work` / `scheduler.group`，完整映射见 8.4。

---

## 建议的推进顺序

1. 第 2 项：`ServerContext` 补 `self().env = env;`（一行，零外部影响）。
2. 第 7.4 项：测试打 `slow` Tag（不动主代码），保证后续每步能快速跑 `./gradlew test`。
3. 第 1 项：确认 `limit=-1` 是否对外可用、上限值后，只改 `RequestPager`。
4. 第 3 项：先做 3A/3B/3C（不改变成功/错误信封契约），3D/3E 等平台契约确认后再谈。
5. 第 5、4、6、7 项逐项排期。
