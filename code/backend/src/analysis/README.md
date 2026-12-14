# 实验四软件分析样例

普通 Maven 构建只编译正式源码与测试源码。本目录独立于这两条编译路径。

## 订单回执模拟

[OrderMemoryMocks.java](java/com/snx/takeaway/analysis/OrderMemoryMocks.java) 使用局部对象模拟订单回执的生命周期。所有演示均在当前 Java 进程内完成，无需启动应用、数据库或网络服务。

| 编号 | 类型 | 模拟行为 | JBMC 检查结果 |
| --- | --- | --- | --- |
| M05 | Memory Leak · CWE-401 | 第 23 行跳过清理，订单取消时仍保留 16 字节回执。方法退出后对象可回收。 | 第 30 行的清理断言失败 |
| M06 | Double Free · CWE-415 | 第 35 行提前归还槽位，第 36 行再次归还。第二次请求被拒绝，全程只读写 Java 引用。 | 第 42 行的单次归还断言失败 |
| M07 | NULL Pointer Dereference · CWE-476 | 第 48 行读取空回执的长度。演示入口捕获预期空指针异常。 | 第 48 行的空指针检查失败 |

前两项分别验证引用清理和单次归还约束。模型没有分配本地内存，也没有调用原生释放函数。正常对照 controls 通过全部检查。

在项目根目录使用 PowerShell 运行，需 JDK 21 或更高版本。

```powershell
$classes = "backend/target/lab4-memory-mocks/classes"
New-Item -ItemType Directory -Force -Path $classes | Out-Null
javac --release 21 -encoding UTF-8 -g -d $classes backend/src/analysis/java/com/snx/takeaway/analysis/OrderMemoryMocks.java
java -ea -Xmx32m -cp $classes com.snx.takeaway.analysis.OrderMemoryMocks
```

演示入口按顺序运行正常对照和三个模拟场景。只有对照通过且三种现象均按预期复现时，进程才正常退出。JBMC 6.11.0 分别检查 controls、memoryLeak、doubleFree 和 nullDereference 四个无参入口，展开上限为 8。

## 业务源码变体

以下四个独立变体基于 19cac29。每次只在实验副本中用一个变体替换对应的同名文件。M01 仅保留实验记录，不计入本次分析结果。

| 编号 | 文件 | 模拟行为 |
| --- | --- | --- |
| M01 | order/OrderRules.java | 制作中取消也会返还库存 |
| M02 | refund/RefundService.java | 使用装箱的订单号加锁，并发处理时可能重复调用退款网关 |
| M03 | idempotency/IdempotencyService.java | 首次请求未命中缓存时访问空记录 |
| M04 | config/SchemaInitializer.java | 数据库连接未自动关闭 |

