import React from 'react';
import { Button, Slider, Switch, Tooltip } from 'antd';
import {
  CompressOutlined,
  InfoCircleOutlined,
  ReloadOutlined,
} from '@ant-design/icons';
import { roleColor, roleLabel } from '../constants.js';

function ValueLabel({ children }) {
  return <span className="slider-value">{children}</span>;
}

export default function ControlsPanel({ settings, metrics, scene, onChange, onReset }) {
  const warningCount = scene?.warnings?.length || 0;
  const roles = [...new Set((scene?.layers || []).map((layer) => layer.role))].slice(0, 6);

  return (
    <section className="panel control-panel">
      <div className="panel-heading">
        <div className="panel-heading-label">
          <span className="panel-index">04</span>
          <span>视图控制</span>
        </div>
        <Button type="text" size="small" icon={<ReloadOutlined />} onClick={onReset}>
          默认
        </Button>
      </div>

      <div className="control-group">
        <div className="control-label">
          <span>
            <CompressOutlined /> 分层高度
          </span>
          <ValueLabel>{settings.spacing.toFixed(2)}×</ValueLabel>
        </div>
        <Slider
          min={0.8}
          max={2.4}
          step={0.05}
          value={settings.spacing}
          onChange={(value) => onChange({ spacing: value })}
          tooltip={{ formatter: (value) => `${value.toFixed(2)}×` }}
        />
        <p className="control-hint">拉开设备、管路与标注之间的垂直间距，便于检查图层关系。</p>
      </div>

      <div className="control-group">
        <div className="control-label">
          <span>实体厚度</span>
          <ValueLabel>{settings.depth.toFixed(2)}×</ValueLabel>
        </div>
        <Slider
          min={0.45}
          max={1.9}
          step={0.05}
          value={settings.depth}
          onChange={(value) => onChange({ depth: value })}
          tooltip={{ formatter: (value) => `${value.toFixed(2)}×` }}
        />
      </div>

      <div className="switch-list">
        <div className="switch-row">
          <span>
            <b>自动环绕</b>
            <small>OrbitControls · 缓慢旋转</small>
          </span>
          <Switch
            size="small"
            checked={settings.autoRotate}
            onChange={(checked) => onChange({ autoRotate: checked })}
          />
        </div>
        <div className="switch-row">
          <span>
            <b>设备标注</b>
            <small>CSS2D 标签层</small>
          </span>
          <Switch
            size="small"
            checked={settings.labels}
            onChange={(checked) => onChange({ labels: checked })}
          />
        </div>
        <div className="switch-row">
          <span>
            <b>管路流光</b>
            <small>基于 SVG path 的粒子流</small>
          </span>
          <Switch
            size="small"
            checked={settings.flow}
            onChange={(checked) => onChange({ flow: checked })}
          />
        </div>
        <div className="switch-row">
          <span>
            <b>工程网格</b>
            <small>基准面 / 极坐标环</small>
          </span>
          <Switch
            size="small"
            checked={settings.grid}
            onChange={(checked) => onChange({ grid: checked })}
          />
        </div>
      </div>

      <div className="legend">
        {roles.map((role) => (
          <span key={role} className="legend-item">
            <i style={{ background: roleColor(role) }} />
            {roleLabel(role)}
          </span>
        ))}
      </div>

      <div className="parse-metrics">
        <span>
          <InfoCircleOutlined /> PARSE
        </span>
        <b>{scene?.parseTimeMs ?? '—'} ms</b>
        <span>TRI</span>
        <b>{metrics?.triangles?.toLocaleString('en-US') ?? '—'}</b>
        <Tooltip title={warningCount ? scene.warnings.join(' / ') : '未发现解析警告'}>
          <span className={`warning-pill${warningCount ? ' has-warning' : ''}`}>
            {warningCount ? `${warningCount} WARN` : 'NO WARN'}
          </span>
        </Tooltip>
      </div>
    </section>
  );
}
