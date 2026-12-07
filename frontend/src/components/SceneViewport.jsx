import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Tooltip } from 'antd';
import {
  AimOutlined,
  CameraOutlined,
  CompassOutlined,
  FullscreenOutlined,
  ScanOutlined,
  ThunderboltFilled,
} from '@ant-design/icons';
import { SceneRenderer } from '../three/SceneRenderer.js';
import { BrandMark } from './BrandMark.jsx';

const VIEWS = [
  { key: 'iso', label: 'ISO', title: '等轴视图' },
  { key: 'top', label: 'TOP', title: '俯视图' },
  { key: 'front', label: 'FRONT', title: '正视图' },
  { key: 'side', label: 'SIDE', title: '侧视图' },
];

function StageStat({ label, value, accent }) {
  return (
    <div className="stage-stat" style={accent ? { '--stat-accent': accent } : undefined}>
      <span className="stage-stat-value">{value ?? '—'}</span>
      <span className="stage-stat-label">{label}</span>
    </div>
  );
}

function compactPointValue(pointValue) {
  if (!pointValue) return '—';
  const value = pointValue.value;
  let text;
  if (typeof value === 'boolean') text = value ? 'ON' : 'OFF';
  else if (typeof value === 'number') {
    text = Number.isInteger(value) ? String(value) : value.toFixed(2).replace(/0+$/, '').replace(/\.$/, '');
  } else {
    text = String(value ?? '—');
  }
  return pointValue.unit ? `${text} ${pointValue.unit}` : text;
}

export default function SceneViewport({
  scene,
  sample,
  loading,
  error,
  settings,
  selectedLayerId,
  hiddenLayers,
  metrics,
  pointValues,
  pointsConnected,
  pointsCount,
  onOpenPoints,
  onSelectLayer,
  onMetrics,
  onReady,
}) {
  const containerRef = useRef(null);
  const stageRef = useRef(null);
  const rendererRef = useRef(null);
  const settingsRef = useRef(settings);
  const hiddenLayersRef = useRef(hiddenLayers);
  const pointValuesRef = useRef(pointValues || {});
  const callbacksRef = useRef({ onSelectLayer, onMetrics });
  const [activeView, setActiveView] = useState('iso');

  useEffect(() => {
    callbacksRef.current = { onSelectLayer, onMetrics };
  }, [onSelectLayer, onMetrics]);

  useEffect(() => {
    settingsRef.current = settings;
  }, [settings]);

  useEffect(() => {
    hiddenLayersRef.current = hiddenLayers;
  }, [hiddenLayers]);

  useEffect(() => {
    pointValuesRef.current = pointValues || {};
  }, [pointValues]);

  useEffect(() => {
    if (!containerRef.current) return undefined;
    const renderer = new SceneRenderer(containerRef.current, {
      onSelectLayer: (layerId, element) => callbacksRef.current.onSelectLayer?.(layerId, element),
      onMetrics: (nextMetrics) => callbacksRef.current.onMetrics?.(nextMetrics),
    });
    rendererRef.current = renderer;
    if (import.meta.env.DEV) window.__svg2three = renderer;
    onReady?.(renderer);
    return () => {
      onReady?.(null);
      renderer.dispose();
      rendererRef.current = null;
    };
  }, [onReady]);

  useEffect(() => {
    if (!scene || !rendererRef.current) return;
    setActiveView('iso');
    rendererRef.current.loadScene(scene, {
      settings: settingsRef.current,
      hiddenLayers: [...hiddenLayersRef.current],
      pointValues: pointValuesRef.current,
    });
  }, [scene]);

  useEffect(() => {
    rendererRef.current?.applyPointValues(pointValues || {});
  }, [pointValues]);

  useEffect(() => {
    rendererRef.current?.updateSettings(settings);
  }, [settings]);

  useEffect(() => {
    rendererRef.current?.selectLayer(selectedLayerId, null, false);
  }, [selectedLayerId]);

  useEffect(() => {
    rendererRef.current?.setHiddenLayers(hiddenLayers);
  }, [hiddenLayers]);

  const changeView = useCallback((view) => {
    setActiveView(view);
    rendererRef.current?.setView(view);
  }, []);

  const handleScreenshot = useCallback(() => {
    rendererRef.current?.screenshot(`svg2three-${scene?.id || 'scene'}.png`);
  }, [scene?.id]);

  const handleFullscreen = useCallback(() => {
    if (!stageRef.current) return;
    if (document.fullscreenElement) {
      document.exitFullscreen?.();
    } else {
      stageRef.current.requestFullscreen?.();
    }
  }, []);

  const stats = scene?.stats;
  const tags = sample?.tags || ['CUSTOM SVG', 'LIVE EXTRUDE'];
  const code = sample?.code || 'CUSTOM-01';
  const boundPoints = scene?.points || [];
  const livePoints = boundPoints
    .map((spec) => ({ spec, pointValue: pointValues?.[spec.tag] }))
    .filter((item) => item.pointValue)
    .slice(0, 3);

  return (
    <section className={`viewport-stage${loading ? ' is-compiling' : ''}`} ref={stageRef}>
      <div className="three-container" ref={containerRef} />

      <div className="stage-vignette" />
      <div className="stage-grid-overlay" />

      {scene && (
        <>
          <div className="stage-head">
            <div className="stage-title">
              <div className="stage-eyebrow">
                <span className="live-dot" />
                {code} <span>/</span> LIVE EXTRUSION
              </div>
              <h1>{scene.name}</h1>
              <p>{scene.description || sample?.description}</p>
              <div className="stage-tags">
                {tags.slice(0, 4).map((tag) => (
                  <span key={tag}>{tag}</span>
                ))}
              </div>
              {livePoints.length > 0 && (
                <button type="button" className="stage-point-strip" onClick={onOpenPoints}>
                  <span className="stage-point-strip-title">
                    <i className={pointsConnected ? 'is-live' : ''} />
                    POINT BUS
                    <b>{pointsCount || boundPoints.length}</b>
                  </span>
                  {livePoints.map(({ spec, pointValue }) => (
                    <span className="stage-point-chip" key={spec.tag} title={spec.tag}>
                      <span className="stage-point-name">{spec.label || spec.tag}</span>
                      <b>{compactPointValue(pointValue)}</b>
                    </span>
                  ))}
                  <span className="stage-point-open">OPEN</span>
                </button>
              )}
            </div>

            <div className="stage-stats">
              <StageStat label="LAYERS" value={stats?.layers} accent="#5fe3cd" />
              <StageStat label="ELEMENTS" value={stats?.totalElements} />
              <StageStat label="DEVICES" value={stats?.devices} accent="#e9b44c" />
              <StageStat label="PIPES" value={stats?.pipes} accent="#7fb3ff" />
            </div>
          </div>

          <div className="stage-axis">
            <div className="axis-compass">
              <span className="axis-x">X</span>
              <span className="axis-y">Y</span>
              <span className="axis-z">Z</span>
              <i />
            </div>
            <span>GLOBAL</span>
          </div>

          <div className="stage-readout">
            <span className="readout-label">ORBIT</span>
            <span>LMB</span>
            <span className="readout-label">PAN</span>
            <span>RMB</span>
            <span className="readout-label">ZOOM</span>
            <span>WHEEL</span>
          </div>

          <div className="stage-telemetry">
            <span>
              <i className={pointsConnected ? 'is-good' : ''} /> {pointsConnected ? 'LIVE' : 'LINKING'}
            </span>
            <span>POINTS {pointsCount || boundPoints.length}</span>
            <span>TRI {metrics?.triangles?.toLocaleString('en-US') || '—'}</span>
            <span>PARSE {scene.parseTimeMs}MS</span>
          </div>

          <div className="view-toolbar">
            <div className="view-toolbar-group">
              {VIEWS.map((view) => (
                <Tooltip key={view.key} title={view.title}>
                  <button
                    type="button"
                    className={`view-button${activeView === view.key ? ' is-active' : ''}`}
                    onClick={() => changeView(view.key)}
                  >
                    {view.label}
                  </button>
                </Tooltip>
              ))}
            </div>
            <span className="toolbar-divider" />
            <Tooltip title="适配视图">
              <button type="button" className="view-icon" onClick={() => rendererRef.current?.resetView()}>
                <ScanOutlined />
              </button>
            </Tooltip>
            <Tooltip title="回到场景中心">
              <button
                type="button"
                className="view-icon"
                onClick={() => rendererRef.current?.frameScene(true)}
              >
                <AimOutlined />
              </button>
            </Tooltip>
            <Tooltip title="导出 PNG">
              <button type="button" className="view-icon" onClick={handleScreenshot}>
                <CameraOutlined />
              </button>
            </Tooltip>
            <Tooltip title="全屏">
              <button type="button" className="view-icon" onClick={handleFullscreen}>
                <FullscreenOutlined />
              </button>
            </Tooltip>
          </div>
        </>
      )}

      {!scene && !loading && (
        <div className="stage-empty">
          <BrandMark size={58} />
          <div className="stage-empty-title">SVG → 3D COMPILER</div>
          <p>{error || '从左侧选择一个工业样本，或粘贴 SVG 源码开始编译。'}</p>
          <span className="stage-empty-tip">
            <CompassOutlined /> 后端解析图层 · 前端挤出几何 · 实时灯光与阴影
          </span>
        </div>
      )}

      {loading && (
        <div className="compile-overlay" aria-live="polite">
          <div className="compile-panel">
            <span className="compile-icon">
              <ThunderboltFilled />
            </span>
            <div>
              <div className="compile-title">COMPILING SVG → 3D</div>
              <div className="compile-subtitle">
                Spring Boot 正在解析图层、路径与工控语义元数据
              </div>
            </div>
            <span className="compile-progress">
              <i />
            </span>
          </div>
          <div className="scan-beam" />
        </div>
      )}

      {error && scene && (
        <div className="scene-error">
          <span>COMPILE ERROR</span>
          {error}
        </div>
      )}
    </section>
  );
}
