import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { App as AntApp, ConfigProvider, Drawer, theme } from 'antd';
import HeaderBar from './components/HeaderBar.jsx';
import SampleRail from './components/SampleRail.jsx';
import SourceEditor from './components/SourceEditor.jsx';
import SceneViewport from './components/SceneViewport.jsx';
import LayerPanel from './components/LayerPanel.jsx';
import ControlsPanel from './components/ControlsPanel.jsx';
import PointsDrawer from './components/PointsDrawer.jsx';
import { usePointStream } from './hooks/usePointStream.js';
import { api, API_BASE } from './api.js';
import { DEFAULT_VIEW_SETTINGS } from './constants.js';

function Workspace() {
  const { message, modal } = AntApp.useApp();
  const [samples, setSamples] = useState([]);
  const [samplesLoading, setSamplesLoading] = useState(true);
  const [activeSampleId, setActiveSampleId] = useState(null);
  const [sampleDetail, setSampleDetail] = useState(null);
  const [scene, setScene] = useState(null);
  const [svgSource, setSvgSource] = useState('');
  const [baselineSvg, setBaselineSvg] = useState('');
  const [compiledSvg, setCompiledSvg] = useState('');
  const [sourceFileName, setSourceFileName] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [settings, setSettings] = useState(DEFAULT_VIEW_SETTINGS);
  const [hiddenLayers, setHiddenLayers] = useState(new Set());
  const [selectedLayerId, setSelectedLayerId] = useState(null);
  const [metrics, setMetrics] = useState(null);
  const [pointsOpen, setPointsOpen] = useState(false);
  const {
    values: pointValues,
    connected: pointsConnected,
    lastEventAt,
    reload: reloadPoints,
  } = usePointStream();
  const rendererRef = useRef(null);
  const requestRef = useRef(0);
  const bootedRef = useRef(false);

  const activeSample = sampleDetail?.summary || null;
  const dirty = Boolean(svgSource) && svgSource !== compiledSvg;
  const online = samples.length > 0 || Boolean(scene);
  const scenePoints = scene?.points || [];
  const effectivePointValues = useMemo(() => {
    const defaults = {};
    for (const spec of scenePoints) {
      defaults[spec.tag] = {
        tag: spec.tag,
        value: spec.defaultValue,
        quality: 'GOOD',
        unit: spec.unit || '',
        timestamp: 0,
        source: 'scene-default',
      };
    }
    return { ...defaults, ...pointValues };
  }, [scenePoints, pointValues]);

  const loadSample = useCallback(
    async (id) => {
      const requestId = requestRef.current + 1;
      requestRef.current = requestId;
      setActiveSampleId(id);
      setLoading(true);
      setError(null);
      setMetrics(null);
      setHiddenLayers(new Set());
      setSelectedLayerId(null);
      try {
        const detail = await api.sample(id);
        if (requestRef.current !== requestId) return;
        setSampleDetail(detail);
        setSvgSource(detail.svg);
        setBaselineSvg(detail.svg);
        setCompiledSvg(detail.svg);
        setSourceFileName(`${id}.svg`);

        const nextScene = await api.compileSample(id);
        if (requestRef.current !== requestId) return;
        setScene(nextScene);
        reloadPoints();
      } catch (err) {
        if (requestRef.current !== requestId) return;
        setError(err.message || '场景加载失败');
        message.error(err.message || '场景加载失败');
      } finally {
        if (requestRef.current === requestId) setLoading(false);
      }
    },
    [message, reloadPoints]
  );

  useEffect(() => {
    if (bootedRef.current) return;
    bootedRef.current = true;
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const list = await api.samples();
        if (cancelled) return;
        setSamples(list);
        if (list.length > 0) {
          await loadSample(list[0].id);
        } else {
          setLoading(false);
        }
      } catch (err) {
        if (cancelled) return;
        setError(err.message || '无法连接后端 API');
        setLoading(false);
        message.error(err.message || '无法连接后端 API');
      } finally {
        if (!cancelled) setSamplesLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [loadSample, message]);

  const compileSvg = useCallback(
    async (svg, fileName = sourceFileName) => {
      const requestId = requestRef.current + 1;
      requestRef.current = requestId;
      setLoading(true);
      setError(null);
      try {
        const sceneName = activeSample?.name || fileName?.replace(/\.svg$/i, '') || '自定义工业场景';
        const nextScene = await api.compileScene({
          svg,
          name: sceneName,
          description: '来自 SVG 源码编译器 · 图层语义由 data-role / data-depth 推断',
        });
        if (requestRef.current !== requestId) return;
        setScene(nextScene);
        setCompiledSvg(svg);
        setSelectedLayerId(null);
        setHiddenLayers(new Set());
        if (svg !== baselineSvg) {
          setActiveSampleId(null);
          setSampleDetail(null);
          setSourceFileName((current) => {
            const base = (current || 'custom-scene.svg').replace(/-custom\.svg$/i, '').replace(/\.svg$/i, '');
            return `${base}-custom.svg`;
          });
        }
        if (nextScene.warnings?.length) {
          message.warning(`编译完成，包含 ${nextScene.warnings.length} 条解析提示`);
        } else {
          message.success(
            `SVG → 3D 编译完成 · ${nextScene.stats.totalElements} 个图元 / ${nextScene.stats.layers} 个图层`
          );
        }
        reloadPoints();
      } catch (err) {
        if (requestRef.current !== requestId) return;
        setError(err.message || 'SVG 编译失败');
        message.error(err.message || 'SVG 编译失败');
      } finally {
        if (requestRef.current === requestId) setLoading(false);
      }
    },
    [activeSample?.name, activeSampleId, baselineSvg, message, reloadPoints, sourceFileName]
  );

  const handleCompile = useCallback(() => {
    if (!svgSource.trim()) {
      message.warning('请先输入或导入 SVG 源码');
      return;
    }
    compileSvg(svgSource, sourceFileName);
  }, [compileSvg, message, sourceFileName, svgSource]);

  const handleSelectSample = useCallback(
    (id) => {
      if (id === activeSampleId && !dirty) return;
      if (dirty) {
        modal.confirm({
          title: '放弃未编译的修改？',
          content: '当前 SVG 源码有尚未编译的修改，切换样本后将重新载入。',
          okText: '切换样本',
          cancelText: '继续编辑',
          centered: true,
          onOk: () => loadSample(id),
        });
        return;
      }
      loadSample(id);
    },
    [activeSampleId, dirty, loadSample, modal]
  );

  const handleUpload = useCallback(
    (svg, fileName) => {
      setSvgSource(svg);
      setBaselineSvg(svg);
      setCompiledSvg('');
      setSourceFileName(fileName || 'custom-scene.svg');
      setActiveSampleId(null);
      setSampleDetail(null);
      setSelectedLayerId(null);
      setHiddenLayers(new Set());
      message.success(`已导入 ${fileName || 'SVG'}，正在编译`);
      compileSvg(svg, fileName);
    },
    [compileSvg, message]
  );

  const handleResetSource = useCallback(() => {
    if (activeSampleId) {
      loadSample(activeSampleId);
    } else {
      setSvgSource(baselineSvg);
      message.info('已恢复到导入内容');
    }
  }, [activeSampleId, baselineSvg, loadSample, message]);

  const updateSettings = useCallback((patch) => {
    setSettings((current) => ({ ...current, ...patch }));
  }, []);

  const resetSettings = useCallback(() => setSettings(DEFAULT_VIEW_SETTINGS), []);

  const handleWritePoint = useCallback(
    async (tag, value, options = {}) => {
      try {
        await api.writePoint(tag, value, options);
        if (!pointsConnected) reloadPoints();
      } catch (err) {
        message.error(err.message || `点值 ${tag} 写入失败`);
      }
    },
    [message, pointsConnected, reloadPoints]
  );

  const handleWritePoints = useCallback(
    async (values, options = {}) => {
      try {
        await api.writePoints(values, options);
        if (!pointsConnected) reloadPoints();
      } catch (err) {
        message.error(err.message || '批量点值写入失败');
      }
    },
    [message, pointsConnected, reloadPoints]
  );

  const handleToggleLayer = useCallback(
    (layerId) => {
      setHiddenLayers((current) => {
        const next = new Set(current);
        if (next.has(layerId)) {
          next.delete(layerId);
        } else {
          next.add(layerId);
          if (selectedLayerId === layerId) setSelectedLayerId(null);
        }
        return next;
      });
    },
    [selectedLayerId]
  );

  const handleSelectLayer = useCallback((layerId) => {
    setSelectedLayerId(layerId || null);
  }, []);

  const handleFocusLayer = useCallback((layerId) => {
    rendererRef.current?.focusLayer(layerId);
  }, []);

  const handleReady = useCallback((renderer) => {
    rendererRef.current = renderer;
  }, []);

  const handleMetrics = useCallback((nextMetrics) => {
    setMetrics(nextMetrics);
  }, []);

  return (
    <div className="app-shell">
      <HeaderBar
        online={online}
        activeName={scene?.name}
        pointConnected={pointsConnected}
        pointCount={scenePoints.length}
        onOpenPoints={() => setPointsOpen(true)}
      />

      <main className="workspace">
        <aside className="left-rail">
          <SampleRail
            samples={samples}
            activeId={activeSampleId}
            loading={samplesLoading}
            onSelect={handleSelectSample}
          />
          <SourceEditor
            svg={svgSource}
            code={sourceFileName}
            dirty={dirty}
            loading={loading}
            onChange={setSvgSource}
            onCompile={handleCompile}
            onReset={handleResetSource}
            onUpload={handleUpload}
          />
        </aside>

        <SceneViewport
          scene={scene}
          sample={activeSample}
          loading={loading}
          error={error}
          settings={settings}
          selectedLayerId={selectedLayerId}
          hiddenLayers={hiddenLayers}
          metrics={metrics}
          pointValues={effectivePointValues}
          pointsConnected={pointsConnected}
          pointsCount={scenePoints.length}
          onOpenPoints={() => setPointsOpen(true)}
          onSelectLayer={handleSelectLayer}
          onMetrics={handleMetrics}
          onReady={handleReady}
        />

        <aside className="right-rail">
          <LayerPanel
            layers={scene?.layers || []}
            selectedLayerId={selectedLayerId}
            hiddenLayers={hiddenLayers}
            onSelectLayer={handleSelectLayer}
            onToggleLayer={handleToggleLayer}
            onShowAll={() => setHiddenLayers(new Set())}
            onFocusLayer={handleFocusLayer}
          />
          <ControlsPanel
            settings={settings}
            metrics={metrics}
            scene={scene}
            onChange={updateSettings}
            onReset={resetSettings}
          />
        </aside>
      </main>

      <footer className="statusbar">
        <div className="statusbar-left">
          <span className={`status-light${online ? ' is-online' : ''}`} />
          <span>{online ? 'READY' : 'CONNECTING'}</span>
          <span className="statusbar-sep">/</span>
          <span>SVG PARSER 0.1</span>
          <span className="statusbar-sep">/</span>
          <span>{scene?.warnings?.length ? `${scene.warnings.length} PARSER NOTES` : 'CLEAN PARSE'}</span>
        </div>
        <div className="statusbar-center">
          <span>API</span>
          <b>{API_BASE === '/api' ? '127.0.0.1:8081' : API_BASE}</b>
          <span className="statusbar-sep">·</span>
          <span>SPRING BOOT 3.5 / JAVA 21</span>
          <span className="statusbar-sep">·</span>
          <span className={pointsConnected ? 'footer-points is-live' : 'footer-points'}>
            POINTS {scenePoints.length}
          </span>
        </div>
        <div className="statusbar-right">
          <span>REACT 18</span>
          <span className="statusbar-sep">/</span>
          <span>ANT DESIGN 5</span>
          <span className="statusbar-sep">/</span>
          <span>THREE.JS r187</span>
        </div>
      </footer>

      <Drawer
        open={pointsOpen}
        onClose={() => setPointsOpen(false)}
        width={456}
        className="points-drawer-content"
        rootClassName="points-drawer"
        title={
          <span className="points-drawer-title">
            <span className={`point-bus-dot${pointsConnected ? ' is-live' : ''}`} />
            POINT BUS / 实时点值
          </span>
        }
        styles={{ body: { padding: 0 } }}
      >
        <PointsDrawer
          open={pointsOpen}
          onClose={() => setPointsOpen(false)}
          points={scenePoints}
          values={effectivePointValues}
          connected={pointsConnected}
          lastEventAt={lastEventAt}
          onWrite={handleWritePoint}
          onWriteMany={handleWritePoints}
          onRefresh={reloadPoints}
        />
      </Drawer>
    </div>
  );
}

const themeConfig = {
  algorithm: theme.darkAlgorithm,
  token: {
    colorPrimary: '#4fd6c2',
    colorInfo: '#4fd6c2',
    colorSuccess: '#57e0c6',
    colorWarning: '#e9b44c',
    colorError: '#ff7a6b',
    colorBgBase: '#070d13',
    colorBgContainer: '#0d161e',
    colorBgElevated: '#111d26',
    colorBorder: '#20313c',
    colorBorderSecondary: '#182732',
    colorText: '#dbe7ee',
    colorTextSecondary: '#8ba0af',
    colorTextTertiary: '#617887',
    borderRadius: 5,
    fontFamily:
      '"Bahnschrift", "DIN Alternate", "Segoe UI", "Microsoft YaHei", "PingFang SC", sans-serif',
    fontSize: 13,
    controlHeight: 32,
    wireframe: false,
  },
  components: {
    Button: {
      borderRadius: 4,
      controlHeight: 34,
      primaryShadow: '0 0 0 1px rgba(79,214,194,.25)',
    },
    Slider: {
      railBg: '#1b2c36',
      railHoverBg: '#243b47',
      trackBg: '#4fd6c2',
      trackHoverBg: '#6ce4d2',
      handleColor: '#4fd6c2',
      handleActiveColor: '#8ff0e1',
      dotBorderColor: '#314a57',
    },
    Switch: {
      colorPrimary: '#4fd6c2',
      colorPrimaryHover: '#6ce4d2',
      colorTextQuaternary: '#334955',
      colorTextTertiary: '#415b68',
    },
    Tag: {
      defaultBg: 'rgba(79, 214, 194, 0.06)',
      defaultColor: '#8fb7c2',
      borderRadiusSM: 2,
      fontSizeSM: 10,
    },
    Tooltip: {
      colorBgSpotlight: '#15242d',
      colorTextLightSolid: '#dbe7ee',
    },
    Empty: {
      colorTextDescription: '#637a89',
    },
  },
};

export default function App() {
  return (
    <ConfigProvider theme={themeConfig}>
      <AntApp message={{ maxCount: 3, top: 76 }}>
        <Workspace />
      </AntApp>
    </ConfigProvider>
  );
}
