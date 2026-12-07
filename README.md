# SVG Forge · 工业 SVG 三维渲染 Demo

把工控行业的二维 SVG 组态图（泵撬、储罐区、输送线、配电室）编译成可交互的 Three.js 三维场景。浏览器里可以直接旋转、缩放、拆分层高、查看管路流光、选择图层并导出画面。

> 前后端分离 Demo：**Spring Boot 负责解析 SVG 并生成 3D 场景描述，React + Ant Design + Three.js 负责渲染与交互。全程 JavaScript，不使用 TypeScript。**

![主泵撬装单元](docs/screenshot-pump.png)

## 这个 Demo 做了什么

```text
SVG 源码 / 内置工控样本
        │
        ▼
Spring Boot  ──  DOM 解析、transform 合成、path 曲线离散、孔洞识别
             ──  按 data-role / data-depth / data-elevation 推断三维层高
             ──  解析 data-bind-*，输出绑定关系与点值元数据
             ──  统一缩放到 30 单位场景、Y 轴向上、输出 SceneDocument JSON
        │
        ▼
React + AntD ──  图层列表 / SVG 源码编辑器 / 参数控制 / 点值控制台
Three.js     ──  Shape + ExtrudeGeometry 挤出、TubeGeometry 管路、
                 CSS2D 标注、环境反射、阴影、粒子流光、旋转部件
        ▲
        │  SSE /api/points/stream
PointService ──  内存点值总线 + REST 外部写入 + SSE 广播
        ▲
        │  POST /api/points/values
SCADA / 网关 / 脚本 / 其他服务
```

- **后端不是“转发器”**：真正解析 SVG 几何、分组、变换、路径与孔洞，并生成每个图元的世界坐标、挤出深度、层高、颜色和材质。
- **前端不是“贴图”**：每个 SVG 图元都被转换成真实的 3D 几何体，可单独选中、隐藏、抬升和改变厚度。
- **工业语义**：`data-role="device"`、`data-flow="true"`、`data-spin="true"` 等属性直接驱动三维表现。
- **点值联动**：SVG 元素通过 `data-bind-*` 绑定工控点，颜色、文字、显隐、状态、旋转、流动、液位高度都会实时同步到 3D。
- **外部点值接口**：REST 写入 + SSE 推送，SCADA / 网关 / 脚本 / Java 内部服务都能接入。
- **完整 Demo 界面**：样本切换、SVG 代码编辑、三视图、爆炸层高、图层显隐、管线粒子、点值控制台、截图导出。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 21 · Spring Boot 3.5 · Jackson · JUnit 5 |
| 前端 | React 18 · Ant Design 5 · Three.js r187 · Vite 6 |
| 语言 | JavaScript（无 TypeScript） |
| 构建 | Maven Wrapper + npm |

## 快速开始

环境要求：JDK 21+、Node.js 20+。Maven 不需要单独安装，仓库自带 `mvnw`。

### 方式 A：单 Jar 运行（推荐体验）

```powershell
.\scripts\build.cmd
.\scripts\run.cmd
```

打开 <http://127.0.0.1:8081>。

`build` 会做三件事：构建 Vite 前端 → 复制到 Spring Boot 静态目录 → 打包可执行 Jar。构建后的页面与 API 同源，只需要 8081 一个端口。

> 重新构建前请先停止正在运行的 Demo，否则 Windows 下 Jar 文件被占用会导致 Maven `repackage` 失败。

### 方式 B：前后端分离开发

终端 1：

```powershell
.\scripts\dev-backend.cmd
```

终端 2：

```powershell
.\scripts\dev-frontend.cmd
```

打开 <http://127.0.0.1:5173>。Vite 会把 `/api` 代理到 `127.0.0.1:8081`。

也可以直接执行：

```powershell
cd backend; .\mvnw.cmd spring-boot:run
cd frontend; npm install; npm run dev
```

## 四个内置工业场景

| 场景 | 看点 |
| --- | --- |
| **主泵撬装单元** `SKID-01` | 双泵 + 电机 + 阀门 + 集管 + 就地控制柜；叶轮旋转、管路流光 |
| **储罐区管廊** `TANK-02` | 储罐环形顶板（带孔洞）、盘梯、液位计、管廊与阀门组 |
| **输送分拣线** `CONV-03` | 16 个独立旋转滚筒、包裹、扫码龙门架、HMI 控制台 |
| **低压配电室** `PWR-04` | 5 台并排 MCC 柜、母排、桥架、变压器、操作台 |

| 储罐区 | 输送线 |
| --- | --- |
| ![](docs/screenshot-tank.png) | ![](docs/screenshot-conveyor.png) |

| 配电室 | 选中图层 |
| --- | --- |
| ![](docs/screenshot-power.png) | ![](docs/screenshot-selected-layer.png) |

## 主要功能

- **四套可切换的工控 SVG 样本**，切换后即时重新编译为 3D。
- **源码编辑器**：修改 / 粘贴 / 导入本地 `.svg`，`Ctrl + Enter` 或“编译为 3D”触发转换。
- **图层系统**：按 SVG 分组识别图层，支持显隐、选中高亮、包围盒、相机定位；点击 3D 模型也可以反选图层。
- **层高与厚度**：滑杆调整所有图元的三维抬升（爆炸视图）和挤出厚度，不重新解析。
- **视图工具**：等轴 / 俯视 / 正视 / 侧视、适配视图、全屏、PNG 导出。
- **运动元素**：`data-flow` 管路粒子流、`data-spin` 旋转部件、`data-status` 呼吸式状态灯。
- **工程化视觉**：环境反射金属、方向光阴影、接触阴影、CSS2D 标注、地表网格与极坐标环。
- **无 TS**：前端全部为 `.jsx` / `.js`。

## 点值联动（工控核心）

### 效果

点值变化不仅修改 SVG 数据，也会直接驱动 3D 场景。当前支持：

| 绑定能力 | 典型用途 | 3D 表现 |
| --- | --- | --- |
| `color` | 设备启停、告警状态 | 修改实体/管路的 top/side 材质颜色 |
| `text` | 压力、转速、液位、包数 | 更新 CSS2D 标注文本 |
| `visible` | 报警牌、故障标识 | 显示/隐藏整个 3D 图元 |
| `status` | 运行/告警/停止 | 呼吸式发光、颜色与标签状态类 |
| `spin` | 泵叶轮、输送滚筒 | 启动/停止旋转，数值点可影响转速 |
| `flow` | 管路流动 | 按管线显示/隐藏流动粒子 |
| `level` | 储罐液位、料位柱 | 沿挤出方向缩放高度（带范围映射） |
| `angle` | 阀门开度、指针 | 绕自身竖直轴旋转 |
| `opacity` | 半透明/淡出 | 修改 material opacity 与标签透明度 |

在 SVG 中声明绑定：

```xml
<!-- 泵体颜色：按 P101_STATUS 的值映射 -->
<circle cx="0" cy="0" r="92" fill="#6e8b9d"
        data-bind-color="P101_STATUS"
        data-color-map="running:#6e8b9d;stopped:#4b5965;warning:#d29a3d"
        data-default-value="running"
        data-point-label="P-101 状态" data-point-type="string"/>

<!-- 叶轮启停：P101_RUN 为 true 时旋转 -->
<g data-bind-spin="P101_RUN" data-default-value="true"
   data-point-label="P-101 运行" data-point-type="boolean">
  <path d="..." fill="#c3d6df"/>
</g>

<!-- 液位柱：0..100 映射到挤出高度，并按区间变色 -->
<rect x="350" y="372" width="18" height="36" rx="8" fill="#57e0c6"
      data-bind-level="T201_LEVEL" data-range="0,100" data-default-value="68"
      data-bind-color="T201_LEVEL"
      data-color-map="0..75:#57e0c6;75..90:#e9b44c;90..100:#ff7a6b"
      data-point-label="T-201 液位" data-point-unit="%" data-point-type="number"/>

<!-- 文本：出口压力实时刷新，也按区间变色 -->
<text x="1120" y="678" data-bind-text="DISCHARGE_PRESS"
      data-text-format="出口压力 {value} MPa" data-default-value="0.62"
      data-bind-color="DISCHARGE_PRESS"
      data-color-map="0..0.4:#ff7a6b;0.4..0.8:#57e0c6;0.8..1.2:#e9b44c">出口压力 0.62 MPa</text>
```

### 绑定属性

| 属性 | 说明 |
| --- | --- |
| `data-bind-color` | 绑定颜色，可配合 `data-color-map` |
| `data-bind-text` | 绑定标注文字，可配合 `data-text-format` / `data-text-map` |
| `data-bind-visible` | 绑定显隐，可配合 `data-visible-map` |
| `data-bind-status` | 绑定运行/告警/停止，可配合 `data-status-map` |
| `data-bind-spin` | 绑定旋转启停，数值可调节转速 |
| `data-bind-flow` | 绑定管路粒子流动 |
| `data-bind-level` | 绑定液位/高度，使用 `data-range` 定义输入范围 |
| `data-bind-angle` | 绑定旋转角度（度），可配合 `data-angle-map` |
| `data-bind-opacity` | 绑定透明度（0–100 或 0–1） |
| `data-color-map` | `状态:颜色`，如 `running:#57e0c6;stopped:#586b78`；支持区间 `0..75:#57e0c6` |
| `data-text-map` | `状态:文字`，如 `true:● RUNNING;false:● STOPPED` |
| `data-visible-map` | `状态:true/false` |
| `data-status-map` | `状态:running/warning/idle`，支持区间 |
| `data-text-format` | 文本模板：`{value}` `{unit}` `{tag}` `{quality}` |
| `data-range` | 输入范围，如 `0,100`；液位、颜色区间和滑杆都会使用 |
| `data-default-value` | 点值初始默认值；首次编译时写入点值总线 |
| `data-point-label` | 点值中文名，显示在点值控制台 |
| `data-point-unit` | 单位，如 `%`、`MPa`、`rpm` |
| `data-point-type` | `boolean` / `number` / `string` |
| `data-angle-map` | `状态:角度`，如 `open:90;closed:0` |

绑定会沿 SVG 分组继承：在一个 `<g data-bind-flow="...">` 上声明，内部所有管路都会生效；子元素可覆盖同名属性。

> 未写 `data-default-value` 时，布尔绑定默认 `false`，数值/文本/液位默认 `0`，透明度默认 `100`。

### 点值总线

后端 `PointService` 是一个内存点值总线：

- 编译 SVG 时，自动注册 `scene.points` 中声明的点值，并保留已有运行值（切换场景不会重置现场值）。
- 浏览器订阅 `GET /api/points/stream`（SSE），首次收到 `snapshot`，之后每个点变化收到 `point` 事件。
- 外部系统可用 `POST /api/points/values` 批量写入，或用 `PUT /api/points/{tag}` 单点写入。
- 写入未知 tag 会自动注册为 `string/number/boolean`，方便先接入数据、后补 SVG 绑定。
- Java 内部可直接注入 `PointService` 调用 `write(...)`，不经过 HTTP。

浏览器右侧的 **POINT BUS** 面板可以查看所有点值、质量码、来源和时间，并提供：

- 单点写入：布尔开关、数值滑杆、枚举下拉、字符串输入；
- 快捷预案：正常运行 / 故障告警 / 全部停止；
- 自动演示：每 1.6 秒通过真实 HTTP 写入接口更新数值点，验证 UI → API → SSE → 3D 的完整链路；
- 外部接入示例（HTTP / SSE）。

![点值联动](docs/screenshot-points.png)

![点值控制台](docs/screenshot-point-drawer.png)

| 故障告警：泵体/压力点驱动颜色与文字 | 高液位：液位绑定改变柱高与告警显隐 |
| --- | --- |
| ![](docs/screenshot-points-fault.png) | ![](docs/screenshot-points-tank.png) |

### 外部写入示例

```powershell
# 批量写入多个点
$body = @{
  values = @{
    T201_LEVEL      = 82
    P101_RUN        = $true
    P101_STATUS     = 'running'
    DISCHARGE_PRESS = 0.71
  }
  quality = 'GOOD'
  source  = 'scada-gateway'
} | ConvertTo-Json -Depth 4

Invoke-RestMethod -Method Post `
  -Uri http://127.0.0.1:8081/api/points/values `
  -ContentType 'application/json' `
  -Body $body

# 单点写入：value 支持 bool / number / string
Invoke-RestMethod -Method Put `
  -Uri http://127.0.0.1:8081/api/points/P101_RUN `
  -ContentType 'application/json' `
  -Body '{"value":false,"quality":"GOOD","source":"gateway"}'
```

SSE 事件示例：

```text
event: snapshot
data: {"values":{"P101_RUN":{"tag":"P101_RUN","value":true,"quality":"GOOD",...}}, "sequence":12}

event: point
data: {"tag":"P101_RUN","value":false,"quality":"GOOD","unit":"","timestamp":...,"source":"gateway","sequence":13}
```

## SVG 语义约定

后端支持常规 SVG 基础图元，并允许通过 `data-*` 为工控图元附加三维语义：

```xml
<g data-layer="pump-a"
   data-role="device"
   data-name="P-101 主泵"
   data-depth="2.15"
   data-elevation="0.62"
   data-material="metal">
  <circle cx="330" cy="470" r="92" fill="#6e8b9d"/>
</g>

<g data-layer="pipes" data-role="pipe" data-elevation="1.32">
  <path d="M138 198 H1062" fill="none" stroke="#8fb0c3" stroke-width="24"
        data-flow="true" data-name="入口集管"/>
</g>
```

| 属性 | 取值示例 | 作用 |
| --- | --- | --- |
| `data-layer` | `pump-a` | 显式声明一个可检查的图层 |
| `data-role` | `base` `frame` `pipe` `device` `tank` `valve` `detail` `accent` `glow` | 推断默认层高、厚度、材质与图例 |
| `data-depth` | `2.15` | 挤出厚度（场景单位，约 0–4） |
| `data-elevation` | `0.62` | 图元底部离地高度（场景单位） |
| `data-material` | `metal` `painted` `glass` `rubber` `emissive` | 前端材质预设 |
| `data-flow` | `true` / `false` | 管路添加流动粒子 |
| `data-spin` | `true` | 选中的图元绕自身竖直轴旋转 |
| `data-status` | `running` / `warning` | 呼吸式自发光效果 |
| `data-label` | `false` | 不把该 `<text>` 转成三维标注 |
| `data-color` | `#4fd6c2` | 图层强调色（用于检查器） |

支持的元素：`<g>`、`<rect>`（含圆角）、`<circle>`、`<ellipse>`、`<line>`、`<polyline>`、`<polygon>`、`<path>`、`<text>`。
路径命令支持完整的 `M L H V C S Q T A Z`（大小写相对/绝对），曲线会按精度离散成折线。
分组变换支持 `translate` / `scale` / `rotate` / `matrix` / `skewX` / `skewY`，会逐层合成。

## API

启动后访问：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/samples` | 样本列表（元数据 + 统计） |
| `GET` | `/api/samples/{id}` | 样本详情，含 SVG 源码 |
| `GET` | `/api/samples/{id}/image` | 原始 SVG 缩略图 |
| `POST` | `/api/scene` | `{ svg, name?, description? }` → `SceneDocument` |
| `POST` | `/api/scene/sample/{id}` | 直接编译内置样本 |
| `GET` | `/api/points` | 所有点值元数据 + 当前值 + 质量码 |
| `GET` | `/api/points/values` | 当前点值快照（含 sequence / serverTime） |
| `GET` | `/api/points/{tag}` | 单个点值 |
| `GET` | `/api/points/stream` | SSE 实时推送：`snapshot` / `point` / `heartbeat` |
| `PUT` | `/api/points/{tag}` | 单点写入（外部系统） |
| `POST` | `/api/points/values` | 批量写入（外部系统） |
| `GET` | `/api/health` | 健康检查 |
| `GET` | `/actuator/health` | Spring Actuator |

点值写入接口支持 quality：`GOOD` / `BAD` / `UNCERTAIN`。前端会跳过 `BAD` 质量值，便于保留最后一次有效画面。

示例：

```powershell
$svg = Get-Content .\backend\src\main\resources\samples\pump-skid.svg -Raw
$body = @{ svg = $svg; name = '我的泵撬' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8081/api/scene `
  -ContentType 'application/json' -Body $body
```

返回的 `SceneDocument` 已完成坐标归一化（最长边约 30 单位，原点居中，Y 向上）。前端直接使用这些坐标构建 `THREE.Shape`、`ExtrudeGeometry` 与 `TubeGeometry`。

## 目录结构

```text
svg2three/
├─ backend/
│  ├─ src/main/java/com/svg2three/
│  │  ├─ api/            REST 控制器、点值接口、错误处理
│  │  ├─ points/         PointService 内存点值总线、SSE、快照模型
│  │  ├─ scene/          样本目录、场景服务、SceneDocument
│  │  └─ svg/            SVG 解析、transform、path、颜色、绑定元数据
│  └─ src/main/resources/samples/   四个工控 SVG 样本
├─ frontend/
│  └─ src/
│     ├─ components/     Header / 样本 / 编辑器 / 图层 / 控制 / 点值抽屉
│     ├─ hooks/          usePointStream（SSE 订阅）
│     ├─ three/          SceneRenderer（挤出、材质、绑定更新、动画）
│     └─ App.jsx         页面状态与数据流
├─ scripts/              build / run / dev 脚本
└─ docs/                 截图
```

## 测试

```powershell
cd backend
.\mvnw.cmd test
```

覆盖 path 解析（含曲线/圆弧/相对命令）、SVG 分组/变换/孔洞/标签隐藏、点值绑定元数据、样本目录、REST API（编译、错误处理）、点值服务（场景注册、批量写入、未知 tag）。当前共 16 个测试。

点值链路建议这样验收：

```powershell
# 1. 浏览器打开 http://127.0.0.1:8081
# 2. 打开右上角 POINT BUS，点击“全部停止”
# 3. 泵叶轮停止、P-101/P-102 变灰、文字归零
# 4. 用 PowerShell 调 PUT /api/points/P101_RUN body {value:true}
# 5. 3D 场景应立即恢复旋转，无需刷新页面
```

前端构建与静态检查：

```powershell
cd frontend
npm run build
```

## 已知边界

这是一个演示项目，优先保证工业常见图元和视觉表现：

- 暂不解析 `<use>` 引用、`<image>` 位图、外部 CSS、`clipPath`、`mask`、`filter`、图案填充和渐变网格；渐变会取停止色的平均色。
- 文字不会挤出为几何体，而是以 CSS2D HTML 标签叠加在三维场景上；PNG 导出时会把标注同步绘制到画布上。
- 路径自相交多边形与复杂布尔运算未做专门处理。
- 样本采用“俯视 2D 工业图 → 垂直挤出”的策略，因此设备高度来自语义属性，而不是真实三维模型。
- CSS2D 标签带简单的屏幕空间防重叠与边界收拢，但不做完整标注引线布局。
- 点值绑定需要显式写在 SVG 的 `data-bind-*` 属性里；已有 SVG 需要加一层语义标注或适配器。
- 点值存储目前是单进程内存 Map，服务重启后恢复默认值；多实例部署需要换 Redis / 实时库，并用 Redis Pub/Sub、Kafka 或 WebSocket 做跨实例广播。
- 点值 API 没有鉴权和租户隔离；生产环境需要加网关鉴权、写入审计和 CORS 白名单。
- 目前没有报警确认、历史趋势、质量时间戳校验和写回 PLC 的能力。

## 下一步可以做什么

- 将 `PointService` 替换为 OPC UA / Modbus / MQTT / Kafka 采集服务，保留现有 SSE 契约即可无感接入。
- 增加点值历史、报警确认、趋势曲线，以及向 PLC 写回。
- 支持外部绑定配置（用 JSON 把 element id 映射到 tag），这样已有 SVG 可以不改源码接入。
- 增加文本几何（字体轮廓挤出）、管道弯头/法兰的标准件库。
- SVG 导出器：从数据模型生成工控 SVG，再走同一条解析渲染链路。
- 场景保存/分享、标注编辑、PNG/SVG 双导出。
- WebGL 后处理（SSAO / Bloom）与性能分级。
