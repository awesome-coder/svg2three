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
             ──  统一缩放到 30 单位场景、Y 轴向上、输出 SceneDocument JSON
        │
        ▼
React + AntD ──  图层列表 / SVG 源码编辑器 / 参数控制 / 选中与定位
Three.js     ──  Shape + ExtrudeGeometry 挤出、TubeGeometry 管路、
                 CSS2D 标注、环境反射、阴影、粒子流光、旋转部件
```

- **后端不是“转发器”**：真正解析 SVG 几何、分组、变换、路径与孔洞，并生成每个图元的世界坐标、挤出深度、层高、颜色和材质。
- **前端不是“贴图”**：每个 SVG 图元都被转换成真实的 3D 几何体，可单独选中、隐藏、抬升和改变厚度。
- **工业语义**：`data-role="device"`、`data-flow="true"`、`data-spin="true"` 等属性直接驱动三维表现。
- **完整 Demo 界面**：样本切换、SVG 代码编辑、三视图、爆炸层高、图层显隐、管线粒子、截图导出。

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

打开 <http://127.0.0.1:8080>。

`build` 会做三件事：构建 Vite 前端 → 复制到 Spring Boot 静态目录 → 打包可执行 Jar。构建后的页面与 API 同源，只需要 8080 一个端口。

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

打开 <http://127.0.0.1:5173>。Vite 会把 `/api` 代理到 `127.0.0.1:8080`。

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
| `GET` | `/api/health` | 健康检查 |
| `GET` | `/actuator/health` | Spring Actuator |

示例：

```powershell
$svg = Get-Content .\backend\src\main\resources\samples\pump-skid.svg -Raw
$body = @{ svg = $svg; name = '我的泵撬' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8080/api/scene `
  -ContentType 'application/json' -Body $body
```

返回的 `SceneDocument` 已完成坐标归一化（最长边约 30 单位，原点居中，Y 向上）。前端直接使用这些坐标构建 `THREE.Shape`、`ExtrudeGeometry` 与 `TubeGeometry`。

## 目录结构

```text
svg2three/
├─ backend/
│  ├─ src/main/java/com/svg2three/
│  │  ├─ api/            REST 控制器、请求/错误处理
│  │  ├─ scene/          样本目录、场景服务、SceneDocument
│  │  └─ svg/            SVG 解析、transform、path、颜色工具
│  └─ src/main/resources/samples/   四个工控 SVG 样本
├─ frontend/
│  └─ src/
│     ├─ components/     Header / 样本 / 编辑器 / 图层 / 控制 / 视口
│     ├─ three/          SceneRenderer（挤出、材质、光照、标签、动画）
│     └─ App.jsx         页面状态与数据流
├─ scripts/              build / run / dev 脚本
└─ docs/                 截图
```

## 测试

```powershell
cd backend
.\mvnw.cmd test
```

覆盖 path 解析（含曲线/圆弧/相对命令）、SVG 分组/变换/孔洞/标签隐藏、样本目录、REST API（编译、错误处理）。当前共 12 个测试。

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

## 下一步可以做什么

- 接入实时数据（OPC UA / Modbus / WebSocket），让压力、液位、状态驱动材质与动画。
- 增加文本几何（字体轮廓挤出）、管道弯头/法兰的标准件库。
- SVG 导出器：从数据模型生成工控 SVG，再走同一条解析渲染链路。
- 场景保存/分享、标注编辑、PNG/SVG 双导出。
- WebGL 后处理（SSAO / Bloom）与性能分级。
