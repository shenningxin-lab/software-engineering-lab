# 实验四软件分析与修复

修复前的提交为 `8516812`。本目录存放实验源码，默认 Maven 构建不编译这些文件。修复范围为 M02 至 M07。M01 是取消订单后的库存政策对照样例，未计入缺陷统计，保持原样。

## 业务源码变体

以下文件位于 `java/com/snx/takeaway/`。修复后，这三个文件与 `src/main/java` 下各自的正式实现一致。

| 编号 | 文件 | 修复做法 | 验证条件 |
| --- | --- | --- | --- |
| M02 | refund/RefundService.java | 在同一实例上同步整个 process 方法，先取得锁再查询待退款订单 | 两个线程对同一笔订单只调用一次模拟退款网关 |
| M03 | idempotency/IdempotencyService.java | 仅在缓存命中后访问记录 | 新键执行下单，重复请求复用原结果 |
| M04 | config/SchemaInitializer.java | 用 try-with-resources 管理连接和语句 | 连续初始化三次后无未关闭连接 |

验证时，在独立的后端副本中把以上三个文件复制到 `src/main/java` 的相同包路径，并使用临时 SQLite 数据库。保留正式版的 `order/OrderRules.java`。不要同时编译两个目录中的同名类。

## 订单回执回归检查

[OrderMemoryMocks.java](java/com/snx/takeaway/analysis/OrderMemoryMocks.java) 保留原有验证入口，使用局部 Java 对象，不连接业务服务。M05、M06 分别模拟引用滞留和重复归还，不涉及原生内存释放。

| 编号 | 验证入口 | 修复后的行为 |
| --- | --- | --- |
| M05 | memoryLeak | 取消时清除槽位中的回执引用 |
| M06 | doubleFree | 统一清理时只归还一次，校验归还成功且槽位为空 |
| M07 | nullDereference | 缺少回执时返回长度 0，正常回执返回实际长度 |

在项目根目录使用 PowerShell 运行。需要 JDK 21 或更高版本。

```powershell
$classes = "backend/target/lab4-memory-fixed/classes"
New-Item -ItemType Directory -Force -Path $classes | Out-Null
javac --release 21 -encoding UTF-8 -g -d $classes backend/src/analysis/java/com/snx/takeaway/analysis/OrderMemoryMocks.java
if ($LASTEXITCODE) { throw "Compilation failed" }
java -ea -Xmx32m -cp $classes com.snx.takeaway.analysis.OrderMemoryMocks
```

正常情况下，controls 和三项回归检查均输出 PASS。断言失败或意外异常会使程序以非零状态退出。JBMC 6.11.0 对回执入口使用展开上限 8，对 M03 的缓存未命中入口使用展开上限 16。
