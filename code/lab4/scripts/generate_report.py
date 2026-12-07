"""Build reviewable lab evidence and a PDF from actual JUnit/JaCoCo/Jazzer outputs."""
from pathlib import Path
import csv
import datetime
import html
import json
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
LAB = ROOT / "lab4"
SUMMARY = json.loads((LAB / "test/summary.json").read_text(encoding="utf-8"))
FUZZ = json.loads((LAB / "test/fuzz/summary.json").read_text(encoding="utf-8"))
TRACE = json.loads((LAB / "test/integration/http-trace.json").read_text(encoding="utf-8"))
SUITE = ET.parse(LAB / "test/unit/junit.xml").getroot()
NAMES = {c.attrib["name"]: c for c in SUITE.findall("testcase")}
STATES = ["PENDING_PAYMENT", "PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY", "DELIVERING", "COMPLETED", "CANCELLED"]
ALLOWED = {"CUSTOMER": {"PENDING_PAYMENT", "PENDING_ACCEPT"},
           "MERCHANT": {"PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY"},
           "ADMIN": {"PENDING_DELIVERY"}, "COURIER": set()}
CASES = []


def case(method, description, expected, index=None):
    suffix = "" if index is None else f"[{index}]"
    matches = [value for name, value in NAMES.items()
               if name.startswith(method + "(") and name.endswith(suffix)]
    if index is None:
        matches = [value for name, value in NAMES.items() if name == method or name == method + "()"] or matches
    if len(matches) != 1:
        raise RuntimeError(f"Cannot match actual JUnit evidence for {method}{suffix}")
    passed = not any(matches[0].find(x) is not None for x in ("failure", "error", "skipped"))
    CASES.append([f"U{len(CASES)+1:02}", description, expected,
                  "与预期一致" if passed else "失败", "PASS" if passed else "FAIL", matches[0].attrib["name"]])


for role in ALLOWED:
    for state in STATES:
        i = list(ALLOWED).index(role) * len(STATES) + STATES.index(state) + 1
        expected = "允许取消" if state in ALLOWED[role] else ("403 FORBIDDEN" if role == "COURIER" else "409 ORDER_STATE_CONFLICT")
        case("cancellationRoleStateMatrix", f"{role} 取消 {state}，订单归属合法", expected, i)
for i, owner in enumerate([1, 100, 102, 9223372036854775807], 1):
    case("customerCannotCancelAnotherOwnersOrder", f"顾客101取消归属{owner}的订单", "403 FORBIDDEN", i)
for i, shop in enumerate([1, 200, 202, 9223372036854775807], 1):
    case("merchantCannotCancelAnotherShopsOrder", f"店铺201商家取消店铺{shop}订单", "403 FORBIDDEN", i)
case("merchantWithoutShopIsRejected", "商家缺少绑定店铺", "403 FORBIDDEN")
case("administratorCanCancelForeignOrderInPendingDelivery", "管理员取消他人待配送订单", "允许取消")
for i, state in enumerate(STATES, 1):
    case("inventoryRestorationBoundary", f"{state} 的库存恢复判断", str(state in STATES[:2]).lower(), i)
case("matchingStateIsAccepted", "预期与实际均为COOKING", "校验通过")
case("mismatchingStateIsConflict", "实际COMPLETED，预期COOKING", "409 ORDER_STATE_CONFLICT")
assert len(CASES) == int(SUITE.attrib["tests"]) == 47
with (LAB / "test/unit/cases.csv").open("w", encoding="utf-8-sig", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["编号", "输入/场景", "预期输出", "实际输出", "结果", "JUnit用例名称"])
    writer.writerows(CASES)

cov = SUMMARY["unit_coverage"]
fuzzlog = (LAB / "test/fuzz/02-original-fuzz.log").read_text(encoding="utf-8", errors="replace")
runs = re.search(r"Done (\d+) runs in (\d+) second", fuzzlog)
run_text = f"{int(runs[1]):,} 次执行，{runs[2]} 秒" if runs else "见原始日志"
ci = (ROOT / ".github/workflows/ci.yml").read_text(encoding="utf-8")
integration_rows = []
for i, t in enumerate(TRACE, 1):
    response = t["response"]
    fact = response.get("status", response.get("code", "")) if isinstance(response, dict) else f"数组{len(response)}项"
    if t["path"].endswith("turnover"):
        fact = f"订单数={response['orderCount']}，营业额={response['totalAmount']}"
    integration_rows.append([f"I{i:02}", t["method"] + " " + t["path"], str(t["expectedStatus"]), str(t["actualStatus"]), str(fact)])
with (LAB / "test/integration/steps.csv").open("w", encoding="utf-8-sig", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["步骤", "请求", "预期HTTP状态", "实际HTTP状态", "实际状态/数据"])
    writer.writerows(integration_rows)

now = datetime.datetime.fromisoformat(SUMMARY["time_utc"]).astimezone(datetime.timezone(datetime.timedelta(hours=8)))
crash = FUZZ["crashes"][0]
md = f"""# 实验四：软件测试报告

项目：吃了吗·外卖点餐与配送系统（snx-se）  
本地验证时间：{now:%Y-%m-%d %H:%M:%S}，北京时间  
本报告只覆盖实验四 2.2 软件测试。实际业务源码未改动；植入缺陷仅存在于隔离临时副本。

## 1. 要求与完成情况

| 要求 | 实际完成情况 | 证据 |
|---|---|---|
| 一个子功能，覆盖率80%以上或用例10条以上 | 订单取消规则47条；独立行覆盖率{cov['LINE']['percent']}%，分支覆盖率{cov['BRANCH']['percent']}% | test/unit/ |
| 一组至少5模块集成测试 | 一组贯穿认证、菜单、购物车、订单、库存、配送、统计的七模块测试通过 | test/integration/ |
| 模糊测试，保存并复现崩溃 | Jazzer正常代码限时测试；隔离植入缺陷产生ClassCastException，保存输入，复现失败，正常代码回放通过 | test/fuzz/ |
| 推送后自动执行全部单元测试 | GitHub Actions配置已完成；本地相应测试和前端检查通过 | .github/workflows/ci.yml |
| CI成功截图 | 尚未完成。按用户要求未提交、未推送、未在线触发；不得把本地结果作为线上成功截图 | 待用户推送后补充 |

## 2. 环境与范围

Windows 11；本地JDK 24.0.1（编译目标Java 21）；Maven 3.9.13；Spring Boot 3.5.7；SQLite JDBC 3.50.3.0；JUnit 5（Spring Boot管理版本）；JaCoCo 0.8.14；Jazzer 0.30.0；Node.js 24.12.0。
后端集成测试使用独立临时SQLite文件，关闭定时任务；不连接正式业务数据库，不依赖外部支付、地图或短信服务。
CI固定Ubuntu、Temurin JDK 21、Node.js 24；目前仅完成配置及本地命令验证，未在Ubuntu线上实际执行。

## 3. 单元测试与覆盖率

目的：验证角色权限、订单归属、取消状态边界及库存恢复条件。对象：真实OrderRules类的cancel、access、status、restore方法。
方法：JUnit 5参数化测试；依据业务规则表设计等价类与边界输入。测试不启动Spring，不访问数据库，不替换正式规则。
用例构成：角色×七状态28条、跨顾客4条、跨店铺4条、未绑定店铺1条、管理员跨归属1条、库存恢复七状态7条、状态一致/不一致2条，共47条，全部通过。

| 覆盖率类型 | 覆盖/总数 | 结果 |
|---|---|---|
| 行覆盖 | {cov['LINE']['covered']}/{cov['LINE']['covered']+cov['LINE']['missed']} | {cov['LINE']['percent']}% |
| 分支覆盖 | {cov['BRANCH']['covered']}/{cov['BRANCH']['covered']+cov['BRANCH']['missed']} | {cov['BRANCH']['percent']}% |
| 方法覆盖 | {cov['METHOD']['covered']}/{cov['METHOD']['covered']+cov['METHOD']['missed']} | {cov['METHOD']['percent']}% |

覆盖率先删除上次JaCoCo执行数据，只运行新单元测试类，再保存独立报告；未混入集成测试覆盖率。未覆盖的switch兜底路径受前置角色校验限制；不通过破坏角色上下文强行凑100%。
全部47条的输入、预期、实际及JUnit名称见test/unit/cases.csv；HTML报告见test/unit/coverage/index.html，原始XML见test/unit/junit.xml。

## 4. 集成测试

目的：验证业务模块通过真实HTTP处理链和数据库配合完成一单履约。
方法：基于业务流程的集成测试（实验允许的其他集成方法）。使用MockMvc经过真实控制器、认证过滤器、服务和Repository，实际读写独立SQLite；不启动浏览器或真实TCP监听端口，不将其称为浏览器端到端测试。

| 业务模块 | 测试交互与断言 |
|---|---|
| 认证 | 四角色真实登录，使用返回令牌访问受限接口 |
| 菜单 | 顾客读取本店菜品及口味 |
| 购物车 | 加购2份，校验份数；非法数组输入400且原购物车不变 |
| 订单 | 报价、下单、幂等重放、付款、接单、制作、完成；按菜单单价×2+配置配送费独立计算预期金额 |
| 库存 | 下单后减少2份；幂等重放不重复扣减，后续履约不再扣减 |
| 配送 | 派单ASSIGNED、取餐DELIVERING、送达COMPLETED |
| 统计 | 完成订单数1，营业额等于订单应付金额 |

关键状态顺序：PENDING_PAYMENT → PENDING_ACCEPT → COOKING → PENDING_DELIVERY → DELIVERING → COMPLETED。
额外断言：订单明细正确、下单后购物车清空、管理员可查完成订单、完成后再次付款返回409且库存不变。
崩溃输入{{\"items\":[0]}}在正常HTTP接口返回400 INVALID_ARGUMENT，购物车保持原值。
逐请求预期与实际共{len(TRACE)}步见test/integration/steps.csv和http-trace.json。HTTP轨迹去除登录令牌，不保存请求Authorization。

全部后端常规测试共{SUMMARY['total_tests']}项，失败{SUMMARY['total_failures']}、错误{SUMMARY['total_errors']}。保留原有业务流程28项、初始化1项、迁移1项、规则/金额3项，新增规则47项与HTTP集成1项。

## 5. 模糊测试与崩溃复现

工具：Jazzer 0.30.0，JVM覆盖率引导模糊测试，JUnit集成。入口CartInputFuzzTest.cartJson(byte[])解析JSON后调用真实CartService.replace。
种子包括空购物车、正常商品、非法数组元素、零数量和null元素；明确包含已知恶意形状，不宣称首次发现未知缺陷。长度限制8192字节，实际工具生成长度上限见日志。
测试替身仅用于持久化和事务边界：固定合法菜品、库存和口味，执行真实购物车与Inputs校验。此项验证输入健壮性，不涵盖数据库并发或HTTP服务器稳定性。
非法JSON在解析阶段拒绝；BusinessException的4xx是预期拒绝，其余未处理异常直接交由Jazzer报告。

正常代码：{run_text}，本轮未发现未处理异常。有限时间和语料下没有发现不代表不存在缺陷。
植入：只在系统临时源码副本删除Inputs.items的逐元素Map类型校验，保留数组类型校验。补丁见test/fuzz/injected-defect.patch。
崩溃：非法元素进入CartService循环，Integer被转为Map，引发ClassCastException。这里的崩溃指Java测试入口的未捕获异常，不是JVM原生进程崩溃。

| 证据项 | 结果 |
|---|---|
| Jazzer保存的输入 | {{\"items\":[0]}}，13字节 |
| 文件名 | {crash['file']} |
| SHA-256 | {crash['sha256']} |
| 植入版本模糊测试 | Maven非零退出，记录ClassCastException |
| 同一输入回放植入版本 | 再次出现ClassCastException，可复现 |
| 同一输入回放原始版本 | 全部种子与崩溃语料回放通过，返回业务拒绝 |
| 正常HTTP回归 | 400 INVALID_ARGUMENT，无购物车副作用 |

五阶段日志01～05、工具汇总summary.json和原始崩溃文件均在test/fuzz/。本项不算已经完成实验2.3要求的至少三个真实缺陷修复。

## 6. 持续集成配置与待补证据

工作流名Lab 4 Software Tests。每次push、pull_request及手动触发均运行；后端执行全部JUnit测试并检查OrderRules行/分支覆盖率≥80%，失败使工作流失败；前端按锁文件安装依赖、生成类型并构建。SQLite无需外部服务或个人凭据。
测试失败时也尝试上传Surefire、JaCoCo与HTTP轨迹，保留30天。本地测试脚本避免重打包运行中的JAR；线上使用干净检出执行clean verify。
用户明确要求不创建分支、不提交、不推送，故尚无线上运行结果。须自行推送后获取工作流名称、触发事件和全部步骤绿色对勾的真实截图，保存至test/ci/github-actions-success.png。该项未补齐前，不能声称软件测试所有提交要求均已完成。

工作流完整内容如下：

```yaml
{ci.rstrip()}
```

## 7. 复现命令与材料位置

项目根目录执行：

```powershell
python lab4/scripts/run_tests.py
python lab4/scripts/run_fuzz.py
python lab4/scripts/generate_report.py
```

全部7个Java测试类统一位于backend/src/test/java/com/snx/takeaway/lab4/，lab4/test保存证据而不维护重复源码。
本次大模型辅助内容为测试设计、脚本及报告整理；所有数字来自实际执行的JUnit、JaCoCo、Jazzer与前端构建日志，未生成虚构CI截图。
"""
(LAB / "软件测试报告.md").write_text(md, encoding="utf-8")

# Render a standalone PDF with source-relative paths and full workflow appendix.
from reportlab.lib import colors
from reportlab.lib.enums import TA_LEFT
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, XPreformatted

fontfile = Path("C:/Windows/Fonts/simhei.ttf")
if not fontfile.exists():
    raise RuntimeError("PDF Chinese font not found; supply a CJK TrueType font")
pdfmetrics.registerFont(TTFont("CJK", str(fontfile)))
styles = getSampleStyleSheet()
body = ParagraphStyle("CJKBody", fontName="CJK", fontSize=9, leading=15, spaceAfter=7, wordWrap="CJK")
head = ParagraphStyle("CJKHead", parent=body, fontSize=13, leading=19, spaceBefore=12, spaceAfter=7, keepWithNext=True, textColor=colors.HexColor("#164054"))
title = ParagraphStyle("CJKTitle", parent=body, fontSize=20, leading=27, spaceAfter=16)
cell = ParagraphStyle("CJKCell", parent=body, fontSize=8, leading=12, spaceAfter=0)
code = ParagraphStyle("Code", fontName="CJK", fontSize=7.2, leading=10, leftIndent=6, rightIndent=6, spaceAfter=7)
pdfdir = LAB / "output/pdf"
pdfdir.mkdir(parents=True, exist_ok=True)
pdf = pdfdir / "实验四-软件测试报告.pdf"
doc = SimpleDocTemplate(str(pdf), pagesize=(210*mm, 297*mm), rightMargin=17*mm, leftMargin=17*mm,
                        topMargin=17*mm, bottomMargin=17*mm, title="实验四：软件测试报告", author="snx-se")
story = []
lines = md.splitlines()
i = 0


def formatted(text):
    return html.escape(text).replace("`", "")


while i < len(lines):
    line = lines[i]
    if line.startswith("```"):
        block = []; i += 1
        while i < len(lines) and not lines[i].startswith("```"):
            value = lines[i]
            # Wrap long source lines without losing their content in the Markdown source.
            while len(value) > 98:
                block.append(value[:98]); value = "    " + value[98:]
            block.append(value); i += 1
        story.append(XPreformatted(html.escape("\n".join(block)), code))
    elif line.startswith("| "):
        rows = []
        while i < len(lines) and lines[i].startswith("|"):
            parts = [x.strip() for x in lines[i].strip("|").split("|")]
            if not all(re.fullmatch(r":?-+:?", x) for x in parts):
                rows.append(parts)
            i += 1
        n = len(rows[0])
        widths = ([38, 96, 42] if n == 3 else [45, 131])
        table = Table([[Paragraph(formatted(x), cell) for x in row] for row in rows],
                      colWidths=[x*mm for x in widths], repeatRows=1, hAlign="LEFT")
        table.setStyle(TableStyle([
            ("BACKGROUND", (0,0), (-1,0), colors.HexColor("#e6eff2")),
            ("GRID", (0,0), (-1,-1), .35, colors.HexColor("#b8c8cf")),
            ("VALIGN", (0,0), (-1,-1), "TOP"),
            ("LEFTPADDING", (0,0), (-1,-1), 6), ("RIGHTPADDING", (0,0), (-1,-1), 6),
            ("TOPPADDING", (0,0), (-1,-1), 5), ("BOTTOMPADDING", (0,0), (-1,-1), 5)]))
        story.extend([table, Spacer(1, 7)]); continue
    elif line.startswith("# "):
        story.append(Paragraph(formatted(line[2:]), title))
    elif line.startswith("## "):
        story.append(Paragraph(formatted(line[3:]), head))
    elif line.strip():
        story.append(Paragraph(formatted(line), body))
    i += 1


def footer(canvas, document):
    canvas.setFont("CJK", 8)
    canvas.setFillColor(colors.HexColor("#546773"))
    canvas.drawString(17*mm, 10*mm, "snx-se / 实验四软件测试 / 本地证据；CI截图待补")
    canvas.drawRightString(193*mm, 10*mm, str(document.page))


doc.build(story, onFirstPage=footer, onLaterPages=footer)
import pymupdf
render = LAB / "tmp/pdfs"
render.mkdir(parents=True, exist_ok=True)
with pymupdf.open(pdf) as document:
    for page in document:
        page.get_pixmap(matrix=pymupdf.Matrix(1.2, 1.2)).save(render / f"page-{page.number+1}.png")
    print(f"PDF: {pdf}; pages: {len(document)}")
print("JUnit cases:", len(CASES), "HTTP steps:", len(TRACE), "fuzz:", run_text)
