# 实验四：软件测试材料

本目录只对应实验四 2.2 软件测试，不代表已完成 2.1 三工具分析或 2.3 至少三个缺陷修复。

## 测试源码

| 内容 | 位置 |
|---|---|
| 订单取消规则纯单元测试 | `backend/src/test/java/com/snx/takeaway/lab4/OrderCancellationUnitTest.java` |
| 七模块 HTTP 集成测试及崩溃输入回归 | `backend/src/test/java/com/snx/takeaway/lab4/FulfillmentIntegrationTest.java` |
| Jazzer 购物车输入模糊测试 | `backend/src/test/java/com/snx/takeaway/lab4/CartInputFuzzTest.java` |
| Jazzer 种子及崩溃输入 | `backend/src/test/resources/com/snx/takeaway/lab4/CartInputFuzzTestInputs/cartJson/` |
| HTTP 回归输入 | `backend/src/test/resources/lab4/cart-invalid-element.json` |
| 持续集成配置 | `.github/workflows/ci.yml` |

全部7个Java测试类统一位于 `backend/src/test/java/com/snx/takeaway/lab4/`，包括原有的 BusinessFlowTest、DemoInitializerTest、OrderRulesTest、SchemaMigrationTest；不修改 `src/main/java` 中的业务代码，不停止演示服务，不自动提交、推送或创建分支。

## 重新运行

在项目根目录执行（需要 Python 3、JDK 21 或更新版本、Maven、Node.js 24）：

```powershell
# 首次安装前端依赖时执行：npm.cmd --prefix frontend ci
python lab4/scripts/run_tests.py
python lab4/scripts/run_fuzz.py
python lab4/scripts/generate_report.py
```

`run_tests.py` 先单独运行 47 条规则用例并保存独立覆盖率，然后执行全部后端测试、前端类型生成和构建。
本地直接调用 `test`、`jacoco:report`、`jacoco:check@coverage-report`，不打包正在使用的 JAR。

`run_fuzz.py` 在正常代码上回归并限时模糊测试，然后在系统临时目录制作隔离源码副本，删除数组元素类型校验，运行 Jazzer 保存崩溃并复现，最后用正常代码回放。
植入代码不进入正式业务源码。两次植入版本 Maven 返回非零是预期证据，脚本检查必须出现 `ClassCastException`；正常版本失败会直接终止脚本。

普通 `mvn test` 不执行 Jazzer 模糊测试；Jazzer仅作为测试编译依赖。单独回放模糊测试语料：

```powershell
cd backend
mvn.cmd -s settings.xml "-Dtest=CartInputFuzzTest" "-Djacoco.skip=true" test
```

`generate_report.py` 依赖 Python `reportlab`、`pymupdf`，生成报告、用例表和 PDF；运行测试本身不需要这两个包。

## 结果与提交

> 按用户要求，生成的 HTML 覆盖率、JUnit XML、日志、PDF、临时图片及本机打包记录已清理。下文这些路径是重新运行脚本后的输出位置，当前不一定存在。需要实验提交证据时，先运行 run_tests.py 和 run_fuzz.py，再运行 generate_report.py。

- `软件测试报告.md`：可整合进实验报告的软件测试章节，包括完整 CI 配置。
- `output/pdf/实验四-软件测试报告.pdf`：排版后的软件测试报告。
- `test/unit/`：47 条用例、独立运行日志、JUnit XML、HTML/XML 覆盖率。
- `test/integration/`：全部后端测试日志、JUnit XML、逐请求预期/实际 HTTP 轨迹。
- `test/fuzz/`：工具执行日志、明确标注的植入补丁、崩溃文件、复现结果与散列值。
- `test/ci/`：CI 操作说明和本地前端检查日志；唯一工作流配置位于 `.github/workflows/ci.yml`。**尚无 GitHub Actions 成功截图。**
- `test/summary.json`：机器可读的本地测试汇总。

按用户要求没有推送。需要自行推送本次改动后，在 GitHub Actions 查看 `Lab 4 Software Tests` 工作流；确认两个任务和所有步骤通过，再保存同时显示工作流名称、触发事件、提交及绿色状态的真实截图。
截图建议放到 `lab4/test/ci/github-actions-success.png`。本地报告不冒充线上成功证据。

最终打包时，将源码放入实验要求的 `project/`，将本目录中的测试记录放入提交目录的 `test/`，将软件测试报告内容并入总实验报告 PDF。
