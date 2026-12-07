import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ApiOutlined,
  CloudSyncOutlined,
  ReloadOutlined,
  ThunderboltFilled,
  WarningOutlined,
} from '@ant-design/icons';
import { Button, Empty, Input, Select, Slider, Switch, Tag, Tooltip } from 'antd';
import { API_BASE } from '../api.js';

function formatValue(value, unit) {
  if (value == null) return '—';
  let text;
  if (typeof value === 'boolean') text = value ? 'ON' : 'OFF';
  else if (typeof value === 'number') {
    text = Number.isInteger(value) ? String(value) : value.toFixed(2).replace(/0+$/, '').replace(/\.$/, '');
  } else {
    text = String(value);
  }
  return unit ? `${text} ${unit}` : text;
}

function numericRange(spec, currentValue) {
  if (Number.isFinite(spec.min) && Number.isFinite(spec.max) && spec.max > spec.min) {
    return { min: spec.min, max: spec.max, step: (spec.max - spec.min) / 100 };
  }
  const key = `${spec.tag} ${spec.label}`.toUpperCase();
  const current = Number(currentValue ?? spec.defaultValue ?? 0) || 0;
  if (key.includes('LEVEL') || key.includes('LOAD') || key.includes('液位') || key.includes('负载')) {
    return { min: 0, max: 100, step: 1 };
  }
  if (key.includes('PRESS') || key.includes('压力')) return { min: 0, max: 1.5, step: 0.01 };
  if (key.includes('SPEED') || key.includes('速度')) return { min: 0, max: 5, step: 0.05 };
  if (key.includes('RPM') || key.includes('转速')) return { min: 0, max: 3000, step: 10 };
  if (key.includes('TEMP') || key.includes('温度')) return { min: 0, max: 120, step: 0.5 };
  const max = Math.max(100, Math.abs(current) * 2);
  return { min: 0, max, step: Math.max(0.01, max / 200) };
}

function stateFor(spec, mode) {
  const states = spec.states || [];
  if (mode === 'fault') {
    return states.find((state) => /fault|alarm|warn|error/i.test(state))
      || states.find((state) => /running|on|normal/i.test(state))
      || 'warning';
  }
  if (mode === 'stop') {
    return states.find((state) => /stop|off|idle/i.test(state)) || 'stopped';
  }
  return states.find((state) => /running|on|normal/i.test(state)) || 'running';
}

function presetUpdates(points, values, mode) {
  const updates = {};
  for (const spec of points) {
    const key = `${spec.tag} ${spec.label}`.toUpperCase();
    const current = values?.[spec.tag]?.value ?? spec.defaultValue;
    if (spec.type === 'boolean') {
      if (/FAULT|ALARM|WARN|故障|告警/.test(key)) {
        updates[spec.tag] = mode === 'fault';
      } else {
        updates[spec.tag] = mode !== 'stop';
      }
      continue;
    }
    if (spec.type === 'number') {
      if (/LEVEL|液位/.test(key)) {
        updates[spec.tag] = mode === 'fault' ? 94 : mode === 'stop' ? 6 : 68;
      } else if (/LOAD|负载/.test(key)) {
        updates[spec.tag] = mode === 'fault' ? 93 : mode === 'stop' ? 4 : 62;
      } else if (/PRESS|压力/.test(key)) {
        updates[spec.tag] = mode === 'fault' ? 0.96 : mode === 'stop' ? 0 : 0.62;
      } else if (/RPM|转速/.test(key)) {
        updates[spec.tag] = mode === 'stop' ? 0 : 1480;
      } else if (/SPEED|速度/.test(key)) {
        updates[spec.tag] = mode === 'stop' ? 0 : 1.2;
      } else if (/COUNT|累计|数量/.test(key)) {
        updates[spec.tag] = mode === 'stop' ? 0 : 1041;
      } else {
        updates[spec.tag] = current;
      }
      continue;
    }
    if (spec.states?.length) {
      updates[spec.tag] = stateFor(spec, mode);
    }
  }
  return updates;
}

function PointRow({ spec, pointValue, onWrite }) {
  const [draft, setDraft] = useState(undefined);
  const currentValue = pointValue?.value ?? spec.defaultValue;
  const quality = pointValue?.quality || 'UNCERTAIN';
  const range = useMemo(() => numericRange(spec, currentValue), [spec, currentValue]);
  const display = formatValue(currentValue, spec.unit);

  const commitNumber = (value) => {
    setDraft(undefined);
    onWrite(spec.tag, value, { source: 'hmi' });
  };

  return (
    <div className={`point-row${quality === 'BAD' ? ' is-bad' : ''}`}>
      <div className="point-row-top">
        <span className="point-tag">{spec.tag}</span>
        <span className={`point-quality quality-${quality.toLowerCase()}`}>{quality}</span>
      </div>
      <div className="point-row-main">
        <div className="point-copy">
          <span className="point-label">{spec.label}</span>
          <span className="point-value">{display}</span>
        </div>
        <div className="point-control">
          {spec.type === 'boolean' && (
            <Switch
              size="small"
              checked={Boolean(currentValue)}
              onChange={(checked) => onWrite(spec.tag, checked, { source: 'hmi' })}
            />
          )}
          {spec.type === 'number' && (
            <div className="point-slider">
              <Slider
                min={range.min}
                max={range.max}
                step={range.step}
                value={Number.isFinite(draft) ? draft : Number(currentValue ?? range.min)}
                onChange={(value) => setDraft(value)}
                onChangeComplete={commitNumber}
                tooltip={{ formatter: (value) => formatValue(value, spec.unit) }}
              />
              <span className="point-range">
                {range.min} — {range.max}
              </span>
            </div>
          )}
          {spec.type !== 'boolean' && spec.type !== 'number' && spec.states?.length > 0 && (
            <Select
              size="small"
              className="point-select"
              value={String(currentValue)}
              options={spec.states.map((state) => ({ label: state, value: state }))}
              onChange={(value) => onWrite(spec.tag, value, { source: 'hmi' })}
            />
          )}
          {spec.type !== 'boolean' && spec.type !== 'number' && !spec.states?.length && (
            <Input
              key={`${spec.tag}-${String(currentValue)}`}
              size="small"
              className="point-input"
              defaultValue={String(currentValue ?? '')}
              onPressEnter={(event) => onWrite(spec.tag, event.currentTarget.value, { source: 'hmi' })}
              onBlur={(event) => {
                if (event.target.value !== String(currentValue ?? '')) {
                  onWrite(spec.tag, event.target.value, { source: 'hmi' });
                }
              }}
            />
          )}
        </div>
      </div>
      <div className="point-row-foot">
        <span>{spec.type?.toUpperCase()}</span>
        {spec.unit && <span>{spec.unit}</span>}
        <span>SRC {pointValue?.source || '—'}</span>
        <span>
          {pointValue?.timestamp
            ? new Date(pointValue.timestamp).toLocaleTimeString('zh-CN', { hour12: false })
            : 'NO DATA'}
        </span>
      </div>
    </div>
  );
}

export default function PointsDrawer({
  open,
  onClose,
  points = [],
  values = {},
  connected,
  lastEventAt,
  onWrite,
  onWriteMany,
  onRefresh,
}) {
  const [autoDemo, setAutoDemo] = useState(false);
  const valuesRef = useRef(values);

  useEffect(() => {
    valuesRef.current = values;
  }, [values]);

  useEffect(() => {
    if (!open || !autoDemo || points.length === 0) return undefined;
    let tick = 0;
    const timer = window.setInterval(() => {
      tick += 1;
      const updates = {};
      points.forEach((spec, index) => {
        if (spec.type !== 'number') return;
        const current = Number(valuesRef.current[spec.tag]?.value ?? spec.defaultValue ?? 0);
        const key = `${spec.tag} ${spec.label}`.toUpperCase();
        if (/LEVEL|LOAD|液位|负载/.test(key)) {
          updates[spec.tag] = Math.round(52 + 38 * (0.5 + 0.5 * Math.sin(tick / 3 + index)));
        } else if (/PRESS|压力/.test(key)) {
          updates[spec.tag] = Number((0.58 + 0.28 * (0.5 + 0.5 * Math.sin(tick / 2.4 + index))).toFixed(2));
        } else if (/RPM|转速/.test(key)) {
          updates[spec.tag] = Math.round(1480 + 70 * Math.sin(tick / 2 + index));
        } else if (/SPEED|速度/.test(key)) {
          updates[spec.tag] = Number((1.2 + 0.18 * Math.sin(tick / 2)).toFixed(2));
        } else {
          updates[spec.tag] = Number((current + Math.abs(current || 1) * 0.04 * Math.sin(tick / 2)).toFixed(2));
        }
      });
      if (Object.keys(updates).length > 0) {
        onWriteMany(updates, { source: 'simulator' });
      }
    }, 1600);
    return () => window.clearInterval(timer);
  }, [open, autoDemo, points, onWriteMany]);

  const handlePreset = (mode) => {
    const updates = presetUpdates(points, values, mode);
    if (Object.keys(updates).length > 0) {
      onWriteMany(updates, { source: `preset-${mode}` });
    }
  };

  return (
    <div className="points-drawer-body">
      <div className={`point-link-card${connected ? ' is-online' : ''}`}>
        <div className="point-link-head">
          <span className="point-link-title">
            <CloudSyncOutlined /> POINT BUS / {connected ? 'SSE ONLINE' : 'RECONNECTING'}
          </span>
          <Tag bordered={false} color={connected ? 'success' : 'warning'}>
            {connected ? 'LIVE' : 'RETRY'}
          </Tag>
        </div>
        <div className="point-link-meta">
          <span>GET {API_BASE}/points/stream</span>
          <span>{lastEventAt ? `LAST ${new Date(lastEventAt).toLocaleTimeString('zh-CN', { hour12: false })}` : 'WAITING FOR EVENT'}</span>
        </div>
      </div>

      <div className="point-quick-actions">
        <Button size="small" onClick={() => handlePreset('normal')}>
          <ThunderboltFilled /> 正常运行
        </Button>
        <Button size="small" danger onClick={() => handlePreset('fault')}>
          <WarningOutlined /> 故障告警
        </Button>
        <Button size="small" onClick={() => handlePreset('stop')}>
          全部停止
        </Button>
        <Tooltip title="从 /api/points/values 重新拉取">
          <Button size="small" icon={<ReloadOutlined />} onClick={onRefresh} />
        </Tooltip>
      </div>

      <div className="point-sim-row">
        <span>
          <b>自动演示</b>
          <small>每 1.6s 通过外部写入 API 更新数值点</small>
        </span>
        <Switch size="small" checked={autoDemo} onChange={setAutoDemo} />
      </div>

      <div className="point-list">
        {points.length === 0 ? (
          <Empty
            image={Empty.PRESENTED_IMAGE_SIMPLE}
            description="当前 SVG 没有绑定任何点值"
          >
            <span className="point-empty-hint">
              在 SVG 元素上添加 data-bind-* 与 data-point-* 属性即可
            </span>
          </Empty>
        ) : (
          points.map((spec) => (
            <PointRow
              key={spec.tag}
              spec={spec}
              pointValue={values[spec.tag]}
              onWrite={onWrite}
            />
          ))
        )}
      </div>

      <div className="point-api-box">
        <div className="point-api-title">
          <ApiOutlined /> 外部系统接入
        </div>
        <code>POST {API_BASE}/points/values</code>
        <code>{'{"values":{"T201_LEVEL":82},"source":"scada"}'}</code>
        <code>PUT {API_BASE}/points/P101_RUN  {`{"value":true}`}</code>
        <code>GET {API_BASE}/points/stream</code>
      </div>
    </div>
  );
}
