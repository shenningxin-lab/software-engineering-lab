# 吃了吗——项目启动与编译说明（助教版）

本项目采用 Vue 3 + TypeScript + Spring Boot + SQLite，提供顾客、商家、配送员、管理员四个角色。支付和退款为课程演示模拟功能。

提交包提供两种验证方式：直接运行已打包的程序，或从源码重新构建后运行。前端页面已打包进后端 JAR，两种方式最终都通过一个 Java 程序提供页面和接口服务。

## 一、提交目录

```text
./                             ← 项目根目录
├─ README.md
├─ build.ps1                        # 自动构建脚本
├─ contracts/
│  └─ openapi.yaml                  # 接口契约，构建时生成前端类型
├─ frontend/                        # 前端源码、配置及 package-lock.json
└─ backend/
   ├─ pom.xml                      # 后端依赖与构建配置
   ├─ settings.xml                 # Maven 仓库配置
   ├─ src/                         # 后端源码及资源
   ├─ target/
   │  └─ takeaway-1.0.0.jar         # 已构建的可执行程序
   └─ data/
      ├─ takeaway.db               # 业务数据库
      └─ token.key                 # 登录令牌签名密钥
```

## 二、方式一：直接运行提交的 JAR

### 1. 所需环境

- Java 21 或更新版本，推荐安装 JDK 21 LTS；开发环境已验证 JDK 24。
- 桌面本地浏览器，例如 Edge 或 Chrome。

此方式无需安装 Node.js、Maven、SQLite 服务、MySQL 或 Redis，也无需单独启动前端。所需程序依赖和前端资源已包含在 JAR 中。

先在 PowerShell 检查 Java：

```powershell
java -version
```

确认版本为 21 或更新版本，且系统可以找到 `java` 命令。

### 2. 启动命令

在解压后的文件夹内打开 PowerShell，执行：

```powershell
cd .\backend
java --enable-native-access=ALL-UNNAMED -jar target/takeaway-1.0.0.jar --spring.profiles.active=demo
```

`--enable-native-access=ALL-UNNAMED` 用于允许 SQLite 驱动加载本地库；使用 JDK 21 时也可省略该参数。`demo` 参数启用演示数据初始化。

运行时保持此终端窗口开启。程序启动后不会立即返回命令提示符，这是正常现象。

### 3. 如何确认启动成功

终端应出现以下关键日志，实际耗时可能不同：

```text
Tomcat started on port 8080 (http) with context path '/'
Started TakeawayApplication in ... seconds
```

随后在浏览器访问：

- 系统页面：[http://localhost:8080](http://localhost:8080)
- 接口文档：[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

能打开系统登录页，并使用下方演示账号登录、查看业务页面，即可验证前端页面和后端接口均可用。

若需留存运行证据，建议截图：启动命令及上述两行成功日志、带浏览器地址栏的登录页，以及登录后的业务页面。

### 4. 演示账号

| 角色 | 用户名 | 密码 |
|---|---|---|
| 顾客 | `customer_demo` | `123456` |
| 商家 | `merchant_demo` | `123456` |
| 配送员 | `courier_demo` | `123456` |
| 管理员 | `admin_demo` | `123456` |

顾客可查看店铺、选菜、结算及查看订单；商家可管理菜品、处理订单和派单；配送员可查看任务、确认取餐和送达；管理员可管理用户、查看全局订单及操作日志。

提交的 `backend/data/takeaway.db` 保存现有账号、店铺、菜品和订单等数据。若未携带数据库，首次启动会自动建库、建表，并在 `demo` 模式下创建演示账号、店铺和初始菜单；之前的订单不会自动恢复。

数据库默认路径为启动工作目录下的 `data/takeaway.db`，因此请按上述步骤先进入 `backend` 再启动，避免误用另一份新建数据库。搬迁现有数据前，应先在旧服务终端按 `Ctrl+C` 正常停止程序，再复制整个 `backend/data` 文件夹。

### 5. 停止程序

在运行 Java 的终端按 `Ctrl+C`，等待程序退出。普通重启不会清空数据库。

## 三、方式二：从源码编译验证后运行

### 1. 所需环境

| 工具 | 版本要求 | 用途 |
|---|---|---|
| JDK | 21 或更新版本 | 编译和运行后端 |
| Maven | 3.9 或更新版本 | 下载 Java 依赖、运行后端测试及打包 |
| Node.js | 22.12 或更新版本，建议 Node.js 24 LTS | 前端类型检查及构建 |
| npm | 随 Node.js 安装 | 安装前端依赖及执行构建命令 |
| PowerShell | Windows PowerShell 或 PowerShell 7 | 执行构建脚本 |

首次构建需要联网下载 npm 和 Maven 依赖。请确保上述工具已加入 `PATH`，在终端执行以下命令均能显示版本：

```powershell
java -version
javac -version
mvn.cmd -version
node -v
npm.cmd -v
```

### 2. 一键构建

如果之前已启动提交的 JAR，请先在对应终端按 `Ctrl+C` 停止，以免 Windows 文件锁阻止替换 JAR。

在根目录（能够看到 `build.ps1`、`frontend`、`backend` 和 `contracts` 的目录）下执行：

```powershell
.\build.ps1
```

脚本会依次完成：

1. 当 `frontend/node_modules` 不存在时，通过 `npm ci` 安装前端依赖。
2. 根据 `contracts/openapi.yaml` 生成前端接口类型。
3. 执行 TypeScript 类型检查与 Vite 前端构建。
4. 将前端构建产物及接口契约复制到后端静态资源目录。
5. 执行 Maven `package`，进行后端编译检查、自动化测试和 Spring Boot 可执行 JAR 打包。

脚本遇到构建或测试失败会终止，不会继续报告整体成功。没有源码变化时，Maven 可能显示 `Nothing to compile - all classes are up to date`，表示复用了最新的编译结果。

若 PowerShell 提示禁止运行脚本，可在当前终端临时允许本地脚本后重试；此设置仅作用于当前终端：

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\build.ps1
```

### 3. 如何确认构建成功

前端构建完成时应出现：

```text
✓ built in ...
```

后端测试汇总应显示 `Failures: 0`、`Errors: 0`，并出现：

```text
[INFO] BUILD SUCCESS
Build complete: backend/target/takeaway-1.0.0.jar
```

以上输出表示前端构建、后端测试和 JAR 打包均完成。建议分别截取前端构建完成输出、后端测试汇总及 `BUILD SUCCESS`，作为编译验证证据。

### 4. 启动刚编译的程序

构建脚本完成后不会自动启动服务。在同一终端执行：

```powershell
cd .\backend
java --enable-native-access=ALL-UNNAMED -jar target/takeaway-1.0.0.jar --spring.profiles.active=demo
```

访问 [http://localhost:8080](http://localhost:8080)，按“方式一”的成功日志与账号登录步骤验证即可。重新构建不会删除 `backend/data` 中的业务数据。

## 四、常见问题

| 现象 | 处理方法 |
|---|---|
| 找不到 `java`、`mvn` 或 `npm` 命令 | 安装相应工具并配置 `PATH`，重新打开 PowerShell 后检查版本。 |
| 提示 Java 类版本不兼容 | 使用 Java 21 或更新版本，检查 `java -version` 指向的实际版本。 |
| 提示找不到 JAR 文件 | 确认已进入 `snx-se/backend`，且 `target/takeaway-1.0.0.jar` 存在；缺少时先构建。 |
| 8080 端口被占用 | 停止此前启动的同一个项目，或在 Java 启动命令末尾追加 `--server.port=8081`，然后访问 `http://localhost:8081`。 |
| 下载依赖失败 | 检查网络连接后重试；首次源码构建需要访问 npm 和 Maven 仓库。 |
| 页面能打开，但似乎没有原来的订单 | 确认从 `backend` 启动，并携带提交的 `backend/data/takeaway.db`；新建演示库只包含初始数据。 |
| 四种角色账号无法使用 | 确认命令包含 `--spring.profiles.active=demo`；若数据库中的演示密码已被自行修改，使用修改后的密码。 |