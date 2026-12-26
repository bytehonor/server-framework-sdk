# server-framework-sdk

服务端公共框架 SDK，基于 Spring Boot 4.x / Spring Framework 7.x，为 bytehonor 各 server 提供统一的基础设施封装。

## 依赖基线

- Java 17
- `lang-framework-sdk`（本地缓存、线程池、工具类）
- Spring Boot 4.2.1、Spring Framework 7.1.1

## 模块概览

| 包 | 职责 |
| --- | --- |
| `context` | `SpringServer` 门面与 `ServerContext`（节点 id / ip / name / port / env） |
| `listener` | `ApplicationReadyListener` 启动回调与 `SpringStarter` 扩展点 |
| `web.response` | 统一响应包装；`@ResponseNotWrap` 标记跳过包装的方法 |
| `web.advisor` | 全局异常处理与标准响应包装 |
| `web.request` | 请求参数读取（`RequestGetter`）、分页归一化（`RequestPager`）、过滤条件装配（`RequestFilter`） |
| `web.feign` | Feign 请求拦截扩展 |
| `scheduler` | 分钟级 `CronPlan` 调度、注册表、执行池与集群组租约 |
| `exception` | `SpringServerException` 与统一异常转换 `ErrorConverter` |

## 约定摘要

- **参数缺失**：`RequestGetter.required*` 抛 `IllegalArgumentException("missing parameter: <name>")`，经 `ErrorConverter` 映射为 400。
- **过滤参数**：`RequestFilter` 只接受实体字段与过滤类操作符，未知字段直接丢弃；`asc/desc/between` 不属于过滤操作符。
- **分页参数**：HTTP 层 `limit` 归一化到合法区间，不允许“不限条数”。
- **调度计划**：`CronPlanRegistry` 以 plan 类简名注册，重名直接报错；未知 plan 报 `plan not found: <name>`；同名 plan 执行中再次触发会被跳过。

## 构建与测试

```bash
./gradlew test
./gradlew publish
```
